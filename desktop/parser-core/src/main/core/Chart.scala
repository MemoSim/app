// MemoSim addition: a JFreeChart-backed chart widget.
// Additive only: no existing widget type is modified, and readers that do not know
// the "chart" element ignore it (WidgetXMLLoader falls through with None).
// Licensed GPL-2.0-or-later as part of MemoSim.

package org.nlogo.core

/** One line/area/bar series of a chart.
  *
  * `source` is a NetLogo reporter, evaluated once per tick in observer context.
  * `mode` mirrors the plot pen modes: 0 line, 1 bar, 2 point, 3 area.
  */
case class ChartSeries(
  source: String = "",
  display: Option[String] = None,
  color: Int = 0,
  mode: Int = 0) {
    def convertSource(conversion: String => String): ChartSeries =
      copy(source = conversion(source))
  }

/** A chart widget rendered with JFreeChart.
  *
  * `chartType` is one of: line, area, stacked-area, scatter, bar, stacked-bar,
  * histogram, box. Unknown values fall back to line, so a newer model file still
  * loads in an older MemoSim.
  *
  * `window` is the number of most recent points drawn (0 means all of them).
  */
case class Chart(
  display: Option[String] = None,
  x: Int = 0, y: Int = 0, width: Int = 300, height: Int = 200,
  oldSize: Boolean = false,
  chartType: String = "line",
  xAxis: Option[String] = None, yAxis: Option[String] = None,
  xmin: Double = 0, xmax: Double = 0,
  ymin: Double = 0, ymax: Double = 0,
  autoX: Boolean = true, autoY: Boolean = true,
  legendOn: Boolean = true,
  window: Int = 400,
  series: List[ChartSeries] = Nil) extends Widget {
    override def convertSource(conversion: String => String): Chart =
      copy(series = series.map(_.convertSource(conversion)))
  }

object Chart {
  val types: List[String] = List(
    "line", "area", "stacked-area", "scatter", "bar", "stacked-bar", "histogram", "box")

  def isValidType(name: String): Boolean = types.contains(name)
}
