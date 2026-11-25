// MemoSim addition: edit panel for the chart widget.
// Additive only; follows the MonitorEditPanel property-editor pattern.
// Licensed GPL-2.0-or-later as part of MemoSim.

package org.nlogo.window

import org.nlogo.api.{ CompilerServices, Options }
import org.nlogo.core.{ Chart => CoreChart, I18N }
import org.nlogo.editor.Colorizer
import org.nlogo.swing.{ AutomationUtils, BoxAlign, BoxRow, MaximumHeight }

class ChartEditPanel(target: ChartWidget, compiler: CompilerServices, colorizer: Colorizer)
  extends WidgetEditPanel(target) {

  private def typeOptions: Options[String] = {
    val opts = new Options[String]
    CoreChart.types.foreach(t => opts.addOption(t, t))
    opts.selectValue(if (CoreChart.isValidType(target.chartType)) target.chartType else "line")
    opts
  }

  private val chartType =
    new OptionsEditor[String](
      new PropertyAccessor(
        target,
        I18N.gui.get("edit.chart.type"),
        () => typeOptions,
        _.foreach(opts => target.setChartType(opts.chosenValue)),
        () => apply()))

  private val title =
    new StringEditor(
      new PropertyAccessor(
        target,
        I18N.gui.get("edit.chart.title"),
        () => target.displayName,
        _.foreach(target.displayName),
        () => apply()))

  private val xAxis =
    new StringEditor(
      new PropertyAccessor(
        target,
        I18N.gui.get("edit.chart.xaxis"),
        () => target.xAxisLabel,
        _.foreach(target.setXAxisLabel),
        () => apply()))

  private val yAxis =
    new StringEditor(
      new PropertyAccessor(
        target,
        I18N.gui.get("edit.chart.yaxis"),
        () => target.yAxisLabel,
        _.foreach(target.setYAxisLabel),
        () => apply()))

  private val windowPoints =
    new IntegerEditor(
      new PropertyAccessor(
        target,
        I18N.gui.get("edit.chart.window"),
        () => target.windowPoints,
        _.foreach(target.setWindowPoints),
        () => apply()))

  private val yMin =
    new DoubleEditor(
      new PropertyAccessor(
        target,
        I18N.gui.get("edit.chart.ymin"),
        () => target.yMin,
        _.foreach(target.setYMin),
        () => apply()))

  private val yMax =
    new DoubleEditor(
      new PropertyAccessor(
        target,
        I18N.gui.get("edit.chart.ymax"),
        () => target.yMax,
        _.foreach(target.setYMax),
        () => apply()))

  private val autoY =
    new BooleanEditor(
      new PropertyAccessor(
        target,
        I18N.gui.get("edit.chart.autoy"),
        () => target.autoY,
        _.foreach(target.setAutoY),
        () => apply()))

  private val legend =
    new BooleanEditor(
      new PropertyAccessor(
        target,
        I18N.gui.get("edit.chart.legend"),
        () => target.legendOn,
        _.foreach(target.setLegendOn),
        () => apply()))

  private val series =
    new BigStringEditor(
      new PropertyAccessor(
        target,
        I18N.gui.get("edit.chart.series"),
        () => target.seriesText,
        _.foreach(target.setSeriesText),
        () => apply()))

  add(chartType)
  add(title)
  add(new BoxRow(Seq(xAxis, yAxis), 6) with MaximumHeight)
  add(series)
  add(new BoxRow(Seq(
    new LabeledEditor(windowPoints, I18N.gui.get("edit.chart.points")),
    new LabeledEditor(yMin, I18N.gui.get("edit.chart.low")),
    new LabeledEditor(yMax, I18N.gui.get("edit.chart.high"))), 6) with MaximumHeight)
  add(new BoxRow(autoY, BoxAlign.Start))
  add(new BoxRow(legend, BoxAlign.Start))

  override def propertyEditors: Seq[PropertyEditor[?]] =
    Seq(chartType, title, xAxis, yAxis, series, windowPoints, yMin, yMax, autoY, legend)

  override def isResizable: Boolean = true

  override def requestFocus(): Unit = {
    series.requestFocus()
  }

  override def autoFill(): Boolean = {
    AutomationUtils.sendChars(series, "count turtles")
    true
  }
}
