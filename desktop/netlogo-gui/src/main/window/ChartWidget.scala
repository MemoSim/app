// MemoSim addition: a JFreeChart-backed chart widget.
// Additive only: no existing widget type, model format or version number is changed,
// and readers that do not know the "chart" element ignore it.
// Licensed GPL-2.0-or-later as part of MemoSim.

package org.nlogo.window

import java.awt.{ Color, Dimension, Graphics, Graphics2D, Insets, Point, RenderingHints }
import java.awt.event.ActionEvent
import java.awt.image.BufferedImage
import javax.swing.AbstractAction

import org.nlogo.api.CompilerServices
import org.nlogo.core.{ Chart => CoreChart, ChartSeries => CoreChartSeries, I18N, Widget => CoreWidget }
import org.nlogo.editor.Colorizer
import org.nlogo.plot.{ Plot, PlotPen }
import org.nlogo.swing.{ MenuItem, PopupMenu }
import org.nlogo.theme.InterfaceColors
import org.nlogo.window.Events.{ AfterLoadEvent, CompiledEvent, PeriodicUpdateEvent, WidgetRemovedEvent }

object ChartWidget {
  /** Metered palette used when a series carries no color of its own. */
  val Palette: Array[Color] = Array(
    new Color(0x4C, 0x78, 0xA8), new Color(0xF5, 0x85, 0x4F), new Color(0x54, 0xA4, 0x74),
    new Color(0xE4, 0x57, 0x56), new Color(0x7B, 0x6A, 0xA7), new Color(0xED, 0xC9, 0x48),
    new Color(0x59, 0xA1, 0x4A), new Color(0xE1, 0x57, 0x59), new Color(0x76, 0xB7, 0xB2))

  val DefaultWindowPoints = 400
}

/** A chart in the Interface tab, drawn with JFreeChart.
  *
  * Data comes from the plot machinery rather than from a job: the widget owns a
  * plot that is registered with the PlotManager but has no PlotWidget, so its pens
  * carry one reporter each and are evaluated by the simulation thread exactly like
  * ordinary plot pens (`update-plots`, once per tick). Only the rendering is new.
  */
class ChartWidget(workspace: GUIWorkspace, compiler: CompilerServices, colorizer: Colorizer)
  extends SingleErrorWidget
  with Editable
  with PeriodicUpdateEvent.Handler
  with AfterLoadEvent.Handler
  with CompiledEvent.Handler
  with WidgetRemovedEvent.Handler {

  private var _chartType  = "line"
  private var _xAxis      = ""
  private var _yAxis      = ""
  private var _xmin       = 0.0
  private var _xmax       = 0.0
  private var _ymin       = 0.0
  private var _ymax       = 0.0
  private var _autoX      = true
  private var _autoY      = true
  private var _legend     = true
  private var _window     = ChartWidget.DefaultWindowPoints
  private var _series: List[CoreChartSeries] = Nil

  private var dataPlot: Plot = null

  private var image: BufferedImage = null
  private var imageSignature = ""
  private var imageWidth = 0
  private var imageHeight = 0

  displayName(I18N.gui.get("tabs.run.widgets.chart"))

  setOpaque(false)

  // ---- model / geometry -------------------------------------------------

  override def getMinimumSize: Dimension = new Dimension(zoom(160), zoom(120))

  override def getPreferredSize: Dimension = new Dimension(zoom(280), zoom(180))

  override def getEditable: Option[Editable] = Some(this)

  override def classDisplayName: String = I18N.gui.get("tabs.run.widgets.chart")

  override def editPanel: EditPanel = new ChartEditPanel(this, compiler, colorizer)

  override def hasContextMenu = true

  override def exportable = true

  override def getDefaultExportName = "chart.csv"

  override def model: CoreWidget = {
    val b = unzoomedBounds
    CoreChart(
      display   = Option(displayName).filter(_.trim.nonEmpty),
      x         = b.x, y = b.y, width = b.width, height = b.height,
      oldSize   = _oldSize,
      chartType = _chartType,
      xAxis     = Option(_xAxis).filter(_.trim.nonEmpty),
      yAxis     = Option(_yAxis).filter(_.trim.nonEmpty),
      xmin      = _xmin, xmax = _xmax, ymin = _ymin, ymax = _ymax,
      autoX     = _autoX, autoY = _autoY, legendOn = _legend,
      window    = _window,
      series    = _series)
  }

  override def load(model: CoreWidget): Unit = {
    model match {
      case c: CoreChart =>
        setSize(c.width, c.height)
        displayName(c.display.getOrElse(I18N.gui.get("tabs.run.widgets.chart")))
        _chartType = if (CoreChart.isValidType(c.chartType)) c.chartType else "line"
        _xAxis  = c.xAxis.getOrElse("")
        _yAxis  = c.yAxis.getOrElse("")
        _xmin   = c.xmin; _xmax = c.xmax; _ymin = c.ymin; _ymax = c.ymax
        _autoX  = c.autoX; _autoY = c.autoY; _legend = c.legendOn
        _window = if (c.window <= 0) 0 else c.window
        _series = c.series
        oldSize(c.oldSize)
        rebuildPlot()
      case _ =>
    }
  }

  // ---- properties used by the edit panel --------------------------------

  def chartType: String = _chartType

  def setChartType(t: String): Unit = {
    val next = if (CoreChart.isValidType(t)) t else "line"
    if (next != _chartType) {
      _chartType = next
      invalidateImage()
    }
  }

  def xAxisLabel: String = _xAxis

  def setXAxisLabel(s: String): Unit = { _xAxis = Option(s).getOrElse(""); invalidateImage() }

  def yAxisLabel: String = _yAxis

  def setYAxisLabel(s: String): Unit = { _yAxis = Option(s).getOrElse(""); invalidateImage() }

  def xMin: Double = _xmin
  def setXMin(v: Double): Unit = { _xmin = v; invalidateImage() }

  def xMax: Double = _xmax
  def setXMax(v: Double): Unit = { _xmax = v; invalidateImage() }

  def yMin: Double = _ymin
  def setYMin(v: Double): Unit = { _ymin = v; invalidateImage() }

  def yMax: Double = _ymax
  def setYMax(v: Double): Unit = { _ymax = v; invalidateImage() }

  def autoX: Boolean = _autoX
  def setAutoX(b: Boolean): Unit = { _autoX = b; invalidateImage() }

  def autoY: Boolean = _autoY
  def setAutoY(b: Boolean): Unit = { _autoY = b; invalidateImage() }

  def legendOn: Boolean = _legend
  def setLegendOn(b: Boolean): Unit = { _legend = b; invalidateImage() }

  def windowPoints: Int = _window

  def setWindowPoints(n: Int): Unit = { _window = if (n < 0) 0 else n; invalidateImage() }

  def seriesText: String = _series.map(_.source).mkString("\n")

  def setSeriesText(text: String): Unit = {
    val old = _series
    _series =
      Option(text).getOrElse("").split("\n").toList
        .map(_.trim).filter(_.nonEmpty)
        .zipWithIndex
        .map { case (src, i) =>
          val previous = old.lift(i)
          CoreChartSeries(
            source  = src,
            display = previous.flatMap(_.display).orElse(Option(seriesLabelFor(src))),
            color   = previous.map(_.color).getOrElse(0),
            mode    = previous.map(_.mode).getOrElse(0))
        }
    rebuildPlot()
  }

  private def seriesLabelFor(source: String): String = {
    val s = source.replaceAll("\\s+", " ").trim
    if (s.length <= 24) s else s.take(23) + "..."
  }

  // ---- the data plot ----------------------------------------------------

  private def seriesColor(s: CoreChartSeries, index: Int): Color =
    if (s.color == 0) ChartWidget.Palette(index % ChartWidget.Palette.length)
    else new Color(s.color & 0xFFFFFF)

  private def seriesName(s: CoreChartSeries, index: Int): String =
    s.display.map(_.trim).filter(_.nonEmpty).getOrElse {
      val fallback = seriesLabelFor(s.source)
      if (fallback.nonEmpty) fallback else "series " + (index + 1)
    }

  private def nextPlotName(): String = {
    val base = "chart: " + Option(displayName).map(_.trim).filter(_.nonEmpty).getOrElse("chart")
    var candidate = base
    var n = 2
    while (workspace.plotManager.hasPlot(candidate)) {
      candidate = base + " " + n
      n += 1
    }
    candidate
  }

  private def discardPlot(): Unit = {
    if (dataPlot != null) {
      workspace.plotManager.forgetPlot(dataPlot)
      dataPlot = null
    }
  }

  /** (Re)create the hidden plot whose pens evaluate the series reporters. */
  def rebuildPlot(): Unit = {
    discardPlot()
    val p = workspace.plotManager.newPlot(nextPlotName())
    p.defaultAutoPlotX = true
    p.defaultAutoPlotY = true
    p.clear()
    _series.zipWithIndex.foreach { case (s, i) =>
      val src = s.source.trim
      if (src.nonEmpty) {
        val pen = p.createPlotPen(seriesName(s, i), false, "", "plot ( " + src + " )")
        pen.interval = 1.0
        pen.color = seriesColor(s, i).getRGB
        pen.mode = 0
      }
    }
    dataPlot = p
    invalidateImage()
    compilePlot()
  }

  private def compilePlot(): Unit = {
    if (dataPlot != null) {
      workspace.plotManager.compilePlot(dataPlot)
      refreshError()
    }
  }

  private def refreshError(): Unit = {
    if (dataPlot == null) {
      error("chart", null.asInstanceOf[Exception])
      return
    }
    val plotError =
      workspace.plotManager.getPlotSetupError(dataPlot)
        .orElse(workspace.plotManager.getPlotUpdateError(dataPlot))
    val penError =
      dataPlot.pens.iterator
        .flatMap(pen => workspace.plotManager.getPenSetupError(pen).orElse(workspace.plotManager.getPenUpdateError(pen)))
        .nextOption()
    val first = plotError.orElse(penError)
    error("chart", first.orNull)
  }

  override def errorString: Option[String] =
    Option(error("chart": Object).orNull).map(_.getMessage).filter(_ != null)

  // ---- data access ------------------------------------------------------

  private def windowed(pen: PlotPen): Vector[org.nlogo.plot.PlotPoint] = {
    val pts = pen.points
    if (_window > 0 && pts.length > _window) pts.takeRight(_window) else pts
  }

  private def currentSignature: String = {
    val sb = new StringBuilder
    sb.append(_chartType).append('|').append(_window).append('|').append(_legend)
    sb.append('|').append(_xmin).append(',').append(_xmax).append(',').append(_ymin).append(',').append(_ymax)
    sb.append('|').append(_autoX).append(_autoY)
    sb.append('|').append(Option(displayName).getOrElse("")).append('|').append(_xAxis).append('|').append(_yAxis)
    sb.append('|').append(InterfaceColors.widgetText().getRGB)
    if (dataPlot != null) {
      dataPlot.pens.foreach { pen =>
        val pts = pen.points
        sb.append('#').append(pen.name).append(':').append(pts.length)
        if (pts.nonEmpty) sb.append(':').append(java.lang.Double.doubleToLongBits(pts.last.y))
      }
    }
    sb.toString
  }

  private def invalidateImage(): Unit = {
    image = null
    repaint()
  }

  // ---- rendering --------------------------------------------------------

  private def chartTitle: String =
    Option(displayName).map(_.trim).filter(_.nonEmpty).getOrElse("")

  private def axisXLabel: String = if (_xAxis.trim.isEmpty) "ticks" else _xAxis.trim

  private def chartBackground: Color =
    Option(getBackgroundColor).getOrElse(InterfaceColors.plotBackground())

  private def pens(): List[PlotPen] =
    if (dataPlot == null) Nil else dataPlot.pens

  private def chartSpec: ChartRenderer.Spec =
    ChartRenderer.Spec(
      title     = chartTitle,
      chartType = _chartType,
      xLabel    = axisXLabel,
      yLabel    = _yAxis.trim,
      xmin      = _xmin, xmax = _xmax, ymin = _ymin, ymax = _ymax,
      autoX     = _autoX, autoY = _autoY,
      legend    = _legend)

  private def renderSeries: Seq[ChartRenderer.Series] =
    pens().zipWithIndex.map { case (pen, i) =>
      val color = if (pen.color == 0) ChartRenderer.paletteColor(i) else new Color(pen.color & 0xFFFFFF)
      ChartRenderer.Series(pen.name, color, windowed(pen).map(pt => (pt.x, pt.y)))
    }

  private def renderImage(w: Int, h: Int): BufferedImage =
    ChartRenderer.render(chartSpec, renderSeries, w * 2, h * 2, chartBackground)

  // ---- painting ---------------------------------------------------------

  override def paintComponent(g: Graphics): Unit = {
    val g2 = g.asInstanceOf[Graphics2D]
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

    g2.setColor(chartBackground)
    g2.fillRect(0, 0, getWidth, getHeight)

    if (_series.isEmpty) {
      g2.setColor(InterfaceColors.widgetText())
      g2.drawString(I18N.gui.get("tabs.run.widgets.chart.empty"), 8, getHeight / 2)
    } else {
      val img = ensureImage()
      if (img != null) {
        val insets = new Insets(2, 2, 2, 2)
        g2.drawImage(img, insets.left, insets.top,
          math.max(1, getWidth - insets.left - insets.right),
          math.max(1, getHeight - insets.top - insets.bottom), null)
      }
      if (anyErrors) {
        g2.setColor(InterfaceColors.widgetTextError())
        g2.drawString(I18N.gui.get("tabs.run.widgets.chart.error"), 6, getHeight - 6)
      }
    }
  }

  private def ensureImage(): BufferedImage = {
    val w = math.max(1, getWidth)
    val h = math.max(1, getHeight)
    val sig = currentSignature
    if (image == null || sig != imageSignature || w != imageWidth || h != imageHeight) {
      image =
        try renderImage(w, h)
        catch { case e: Exception => error(e); null }
      imageSignature = sig
      imageWidth = w
      imageHeight = h
    }
    image
  }

  override def syncTheme(): Unit = {
    setBackgroundColor(InterfaceColors.plotBackground())
    setBorderColor(InterfaceColors.plotBorder())
    invalidateImage()
  }

  // ---- events -----------------------------------------------------------

  def handle(e: PeriodicUpdateEvent): Unit = {
    if (currentSignature != imageSignature) repaint()
  }

  def handle(e: AfterLoadEvent): Unit = {
    compilePlot()
    invalidateImage()
  }

  def handle(e: CompiledEvent): Unit = {
    if (e.sourceOwner.isInstanceOf[ProceduresInterface]) {
      compilePlot()
      invalidateImage()
    }
  }

  def handle(e: WidgetRemovedEvent): Unit = {
    if (e.widget == this) discardPlot()
  }

  override def removeNotify: Unit = {
    discardPlot()
    super.removeNotify()
  }

  // ---- context menu -----------------------------------------------------

  override def populateContextMenu(menu: PopupMenu, p: Point): Unit = {
    menu.add(new MenuItem(new AbstractAction(I18N.gui.get("edit.chart.copyimage")) {
      def actionPerformed(e: ActionEvent): Unit = {
        val img = if (getWidth > 0 && getHeight > 0) renderImage(getWidth * 2, getHeight * 2) else null
        if (img != null) {
          val transferable = new org.nlogo.awt.ImageSelection(img)
          java.awt.Toolkit.getDefaultToolkit.getSystemClipboard.setContents(transferable, null)
        }
      }
    }))
    menu.add(new MenuItem(new AbstractAction(I18N.gui.get("edit.chart.clear")) {
      def actionPerformed(e: ActionEvent): Unit = {
        if (dataPlot != null) {
          dataPlot.clear()
          invalidateImage()
          repaint()
        }
      }
    }))
  }
}
