// MemoSim addition: JFreeChart rendering for the chart widget.
// Kept separate from the widget so the chart types can be tested and exported without a GUI.
// Licensed GPL-2.0-or-later as part of MemoSim.

package org.nlogo.window

import java.awt.{ Color, Graphics2D, RenderingHints }
import java.awt.image.BufferedImage

import org.jfree.chart.{ ChartFactory, JFreeChart }
import org.jfree.chart.axis.NumberAxis
import org.jfree.chart.plot.{ CategoryPlot, PlotOrientation, XYPlot }
import org.jfree.data.category.DefaultCategoryDataset
import org.jfree.data.statistics.{ BoxAndWhiskerCalculator, DefaultBoxAndWhiskerCategoryDataset, HistogramDataset }
import org.jfree.data.xy.{ CategoryTableXYDataset, XYSeries, XYSeriesCollection }

import scala.annotation.nowarn
import scala.jdk.CollectionConverters._

object ChartRenderer {

  /** One drawn series: a label, a color and (x, y) points in plot order. */
  case class Series(name: String, color: Color, points: Vector[(Double, Double)])

  /** Everything the renderer needs; the widget fills it from its own state. */
  case class Spec(
    title:     String = "",
    chartType: String = "line",
    xLabel:    String = "ticks",
    yLabel:    String = "",
    xmin:      Double = 0, xmax: Double = 0,
    ymin:      Double = 0, ymax: Double = 0,
    autoX:     Boolean = true, autoY: Boolean = true,
    legend:    Boolean = true)

  val types: List[String] =
    List("line", "area", "stacked-area", "scatter", "bar", "stacked-bar", "histogram", "box")

  def isValidType(t: String): Boolean = types.contains(t)

  /** Build the chart object without rasterizing it (used by tests and by render). */
  @nowarn("cat=deprecation")
  def buildChart(spec: Spec, series: Seq[Series]): JFreeChart = {
    val t = if (isValidType(spec.chartType)) spec.chartType else "line"
    val orientation = PlotOrientation.VERTICAL
    t match {
      case "bar" | "stacked-bar" =>
        val dataset = new DefaultCategoryDataset
        series.foreach { s =>
          val last = s.points.lastOption.map(_._2).getOrElse(0.0)
          dataset.addValue(last, s.name, "current")
        }
        val chart =
          if (t == "stacked-bar")
            ChartFactory.createStackedBarChart(spec.title, "", spec.yLabel, dataset, orientation, spec.legend, false, false)
          else
            ChartFactory.createBarChart(spec.title, "", spec.yLabel, dataset, orientation, spec.legend, false, false)
        applyCategoryOverrides(spec, chart)
        chart

      case "histogram" =>
        val dataset = new HistogramDataset
        series.foreach { s =>
          val ys = s.points.map(_._2)
          if (ys.length >= 2) {
            val bins = math.max(5, math.min(30, math.sqrt(ys.length).toInt))
            dataset.addSeries(s.name, ys.toArray, bins)
          }
        }
        val chart =
          ChartFactory.createHistogram(spec.title, spec.yLabel, "count", dataset, orientation, spec.legend, false, false)
        applyCategoryOverrides(spec, chart)
        chart

      case "box" =>
        val dataset = new DefaultBoxAndWhiskerCategoryDataset
        series.foreach { s =>
          val ys = s.points.map(_._2)
          if (ys.length >= 2) {
            val values: java.util.List[java.lang.Double] = ys.map(v => java.lang.Double.valueOf(v)).asJava
            dataset.add(BoxAndWhiskerCalculator.calculateBoxAndWhiskerStatistics(values), s.name, "value")
          }
        }
        ChartFactory.createBoxAndWhiskerChart(spec.title, "", spec.yLabel, dataset, spec.legend)

      case "stacked-area" =>
        val dataset = new CategoryTableXYDataset
        series.foreach(s => s.points.foreach { case (x, y) => dataset.add(x, y, s.name, false) })
        val chart =
          ChartFactory.createStackedXYAreaChart(spec.title, spec.xLabel, spec.yLabel, dataset, orientation, spec.legend, false, false)
        applyXyOverrides(spec, chart)
        chart

      case other =>
        val dataset = new XYSeriesCollection
        series.foreach { s =>
          val xy = new XYSeries(s.name, false, true)
          s.points.foreach { case (x, y) => xy.add(x, y, false) }
          dataset.addSeries(xy)
        }
        val chart = other match {
          case "area" =>
            ChartFactory.createXYAreaChart(spec.title, spec.xLabel, spec.yLabel, dataset, orientation, spec.legend, false, false)
          case "scatter" =>
            ChartFactory.createScatterPlot(spec.title, spec.xLabel, spec.yLabel, dataset, orientation, spec.legend, false, false)
          case _ =>
            ChartFactory.createXYLineChart(spec.title, spec.xLabel, spec.yLabel, dataset, orientation, spec.legend, false, false)
        }
        applyXyOverrides(spec, chart)
        chart
    }
  }

  /** Rasterize at the given pixel size. */
  def render(spec: Spec, series: Seq[Series], width: Int, height: Int, background: Color): BufferedImage = {
    val chart = buildChart(spec, series)
    chart.setBackgroundPaint(background)
    chart.createBufferedImage(math.max(1, width), math.max(1, height))
  }

  /** Convenience for exports: the series colored from a fixed palette when they carry no color. */
  def paletteColor(index: Int): Color = ChartWidget.Palette(index % ChartWidget.Palette.length)

  private def applyXyOverrides(spec: Spec, chart: JFreeChart): Unit =
    chart.getPlot match {
      case xy: XYPlot =>
        if (!spec.autoX && spec.xmax > spec.xmin) {
          xy.getDomainAxis match {
            case n: NumberAxis => n.setRange(spec.xmin, spec.xmax)
            case _ =>
          }
        }
        if (!spec.autoY && spec.ymax > spec.ymin) {
          xy.getRangeAxis match {
            case n: NumberAxis => n.setRange(spec.ymin, spec.ymax)
            case _ =>
          }
        }
      case _ =>
    }

  private def applyCategoryOverrides(spec: Spec, chart: JFreeChart): Unit =
    if (!spec.autoY && spec.ymax > spec.ymin) {
      chart.getPlot match {
        case cp: CategoryPlot =>
          cp.getRangeAxis match {
            case n: NumberAxis => n.setRange(spec.ymin, spec.ymax)
            case _ =>
          }
        case _ =>
      }
    }

  /** Draw a chart straight onto a Graphics2D (used by widget exports). */
  def paintInto(g: Graphics2D, image: BufferedImage, x: Int, y: Int, w: Int, h: Int): Unit = {
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    g.drawImage(image, x, y, w, h, null)
  }
}
