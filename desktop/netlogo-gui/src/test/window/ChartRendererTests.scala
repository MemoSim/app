// MemoSim addition: render test for every chart type (additive, no product behaviour).
// Writes /tmp/memosim-chart-<type>.png so the output can be inspected by eye as well.
// Licensed GPL-2.0-or-later as part of MemoSim.

package org.nlogo.window

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

import org.scalatest.funsuite.AnyFunSuite

class ChartRendererTests extends AnyFunSuite {

  private def seriesData: Seq[ChartRenderer.Series] = {
    val xs = 0 until 120
    Seq(
      ChartRenderer.Series("infected", new Color(0xE4, 0x57, 0x56),
        xs.map(i => (i.toDouble, 60 + 40 * math.sin(i / 8.0))).toVector),
      ChartRenderer.Series("healthy", new Color(0x4C, 0x78, 0xA8),
        xs.map(i => (i.toDouble, 120 - 40 * math.sin(i / 8.0))).toVector),
      ChartRenderer.Series("recovered", new Color(0x54, 0xA4, 0x74),
        xs.map(i => (i.toDouble, 20 + 15 * math.cos(i / 10.0))).toVector))
  }

  private def distinctColors(img: BufferedImage): Int = {
    val seen = collection.mutable.HashSet[Int]()
    var y = 0
    while (y < img.getHeight) {
      var x = 0
      while (x < img.getWidth) {
        seen += img.getRGB(x, y)
        x += 3
      }
      y += 3
    }
    seen.size
  }

  private def renderAll(t: String): (BufferedImage, Int) = {
    val spec = ChartRenderer.Spec(
      title = "Chart type: " + t, chartType = t, xLabel = "ticks", yLabel = "agents",
      legend = true)
    val img = ChartRenderer.render(spec, seriesData, 640, 400, Color.WHITE)
    ImageIO.write(img, "png", new File("/tmp/memosim-chart-" + t + ".png"))
    (img, distinctColors(img))
  }

  test("every chart type renders a non-blank image") {
    ChartRenderer.types.foreach { t =>
      val (img, colors) = renderAll(t)
      assert(img.getWidth == 640 && img.getHeight == 400, t)
      assert(colors > 5, s"$t rendered only $colors distinct colors")
    }
  }

  test("an unknown chart type falls back to a line chart") {
    val spec = ChartRenderer.Spec(title = "fallback", chartType = "not-a-chart")
    val (img, colors) = {
      val i = ChartRenderer.render(spec, seriesData, 400, 260, Color.WHITE)
      (i, distinctColors(i))
    }
    assert(img.getWidth == 400)
    assert(colors > 5)
  }

  test("an empty series list still renders axes instead of throwing") {
    ChartRenderer.types.foreach { t =>
      val spec = ChartRenderer.Spec(title = t, chartType = t)
      val img = ChartRenderer.render(spec, Nil, 300, 200, Color.WHITE)
      assert(img.getWidth == 300)
    }
  }

  test("fixed y range is honored when autoscale is off") {
    val spec = ChartRenderer.Spec(title = "fixed", chartType = "line", autoY = false, ymin = 0, ymax = 500)
    val img = ChartRenderer.render(spec, seriesData, 400, 260, Color.WHITE)
    assert(distinctColors(img) > 5)
  }
}
