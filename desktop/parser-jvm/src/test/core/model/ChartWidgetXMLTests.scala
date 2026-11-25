// MemoSim addition: round-trip test for the chart widget XML (additive, no product behaviour).
// Licensed GPL-2.0-or-later as part of MemoSim.

package org.nlogo.core.model

import org.nlogo.core.{ Chart, ChartSeries, XMLElement }
import org.scalatest.funsuite.AnyFunSuite

class ChartWidgetXMLTests extends AnyFunSuite {

  private val sample = Chart(
    display   = Some("Live status"),
    x         = 12, y = 34, width = 320, height = 200,
    oldSize   = false,
    chartType = "histogram",
    xAxis     = Some("ticks"),
    yAxis     = Some("agents"),
    xmin      = 0.0, xmax = 0.0, ymin = 0.0, ymax = 250.0,
    autoX     = true, autoY = false,
    legendOn  = true,
    window    = 250,
    series    = List(
      ChartSeries(source = "count turtles with [infected?]", display = Some("Infected"), color = -2674135, mode = 0),
      ChartSeries(source = "count turtles with [not infected?]", display = Some("Healthy"), color = -10899396, mode = 0)))

  test("a chart widget survives writeWidget -> readWidget unchanged") {
    val el = WidgetXMLLoader.writeWidget(sample)
    assert(el.name == "chart")
    assert(el.attributes("chartType") == "histogram")
    assert(el.attributes("window") == "250")
    assert(el.attributes("autoPlotY") == "false")
    assert(el.get("display").contains("Live status"))
    assert(el.getChildren("series").size == 2)
    assert(el.getChildren("series").head.text == "count turtles with [infected?]")

    val back = WidgetXMLLoader.readWidget(el, null).get.asInstanceOf[Chart]
    assert(back == sample)
  }

  test("a minimal chart element fills in defaults instead of failing") {
    val el = XMLElement(
      "chart",
      Map("x" -> "0", "y" -> "0", "width" -> "200", "height" -> "150",
          "autoPlotX" -> "true", "autoPlotY" -> "true", "legend" -> "true"),
      "",
      Seq(XMLElement("series", Map("color" -> "0", "mode" -> "0"), "count turtles", Seq())))
    val w = WidgetXMLLoader.readWidget(el, null).get.asInstanceOf[Chart]
    assert(w.chartType == "line")
    assert(w.window == 400)
    assert(w.series.map(_.source) == List("count turtles"))
  }

  test("a model file without a chart element is unaffected") {
    val el = XMLElement("output", Map("x" -> "0", "y" -> "0", "width" -> "10", "height" -> "10", "fontSize" -> "12"), "", Seq())
    assert(WidgetXMLLoader.readWidget(el, null).exists(_.isInstanceOf[org.nlogo.core.Output]))
  }
}
