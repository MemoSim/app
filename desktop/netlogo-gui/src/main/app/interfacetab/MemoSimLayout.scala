// MemoSim native presentation. GPL-2.0, same as NetLogo.
package org.nlogo.app.interfacetab

import java.awt.{ Dimension, Rectangle }

private[interfacetab] object MemoSimLayout {
  val Gap = 12
  val MinSimulation = 220
  val MinControls = 180
  val MinAnalytics = 200

  /** Column shares of the usable width, until the user drags a divider. */
  val DefaultSimulationFraction = 0.40
  val DefaultControlsFraction = 0.34

  /** `dividers` holds the x of the two drag lines (simulation|controls, controls|analytics); empty when stacked. */
  case class Dashboard(size: Dimension, simulation: Rectangle, controls: Rectangle, analytics: Rectangle,
                       controlCells: Seq[Rectangle], analyticsCells: Seq[Rectangle], compact: Boolean,
                       dividers: Seq[Int])

  private def clamp(value: Int, low: Int, high: Int): Int =
    math.max(low, math.min(math.max(low, high), value))

  private def contentHeight(heights: Seq[Int]): Int =
    70 + heights.sum + math.max(0, heights.size - 1) * 10

  def dashboard(extent: Dimension, simulationFraction: Double, controlsFraction: Double,
                controlMinWidth: Int, analyticsMinWidth: Int,
                controlHeights: Seq[Int], analyticsHeights: Seq[Int]): Dashboard = {
    val gap = Gap
    val minSimulation = MinSimulation
    val minControls = math.max(MinControls, controlMinWidth)
    val minAnalytics = math.max(MinAnalytics, analyticsMinWidth)
    val compact = extent.width < minSimulation + minControls + minAnalytics + gap * 4
    val viewportHeight = extent.height.max(340)

    if (compact) {
      val width = extent.width.max(minControls + minAnalytics + gap * 3)
      val spare = width - (minControls + minAnalytics + gap * 3)
      val simulationWidth = width - gap * 2
      val controlsWidth = minControls + spare / 2
      val plotsWidth = width - controlsWidth - gap * 3
      val bodyTop = math.max(gap * 2 + (viewportHeight * 0.45).toInt, 240)
      val bodyHeight = math.max(viewportHeight - bodyTop - gap,
        math.max(contentHeight(controlHeights), contentHeight(analyticsHeights)))
      val controls = new Rectangle(gap, bodyTop, controlsWidth, bodyHeight)
      val analytics = new Rectangle(gap + controlsWidth + gap, bodyTop, plotsWidth, bodyHeight)
      Dashboard(new Dimension(width, bodyTop + bodyHeight + gap),
        new Rectangle(gap, gap, simulationWidth, bodyTop - gap * 2),
        controls, analytics,
        gridCells(controls, controlHeights, 1), gridCells(analytics, analyticsHeights, 1),
        compact = true, dividers = Nil)
    } else {
      val usable = extent.width - gap * 4
      val simulationWidth = clamp((usable * simulationFraction).toInt, minSimulation,
        usable - minControls - minAnalytics)
      val controlsWidth = clamp((usable * controlsFraction).toInt, minControls,
        usable - simulationWidth - minAnalytics)
      val plotsWidth = usable - simulationWidth - controlsWidth
      val bodyHeight = math.max(viewportHeight - gap * 2,
        math.max(contentHeight(controlHeights), contentHeight(analyticsHeights)))
      val simulation = new Rectangle(gap, gap, simulationWidth, bodyHeight)
      val controls = new Rectangle(gap * 2 + simulationWidth, gap, controlsWidth, bodyHeight)
      val analytics = new Rectangle(controls.x + controlsWidth + gap, gap, plotsWidth, bodyHeight)
      Dashboard(new Dimension(extent.width, bodyHeight + gap * 2), simulation, controls, analytics,
        gridCells(controls, controlHeights, 1), gridCells(analytics, analyticsHeights, 1),
        compact = false,
        dividers = Seq(gap + simulationWidth + gap / 2, controls.x + controlsWidth + gap / 2))
    }
  }

  /** The share a divider drag implies, in the same terms the panel stores (width out of the usable width). */
  def fractionAt(divider: Int, x: Int, extentWidth: Int, simulationWidth: Int): Double = {
    val usable = math.max(1, extentWidth - Gap * 4).toDouble
    if (divider == 0) (x - Gap - Gap / 2).toDouble / usable
    else (x - (Gap * 2 + simulationWidth) - Gap / 2).toDouble / usable
  }

  private def gridCells(area: Rectangle, heights: Seq[Int], columns: Int): Seq[Rectangle] = {
    val gap = 10
    val available = area.width - 24 - gap * (columns - 1)
    val cellWidth = available / columns
    var y = area.y + 58
    heights.grouped(columns).flatMap { row =>
      val cells = row.zipWithIndex.map { case (height, column) =>
        new Rectangle(area.x + 12 + column * (cellWidth + gap), y,
          if (column == columns - 1) available - cellWidth * (columns - 1) else cellWidth, height)
      }
      y += row.max + gap
      cells
    }.toSeq
  }

  def fitView(area: Rectangle, worldWidth: Int, worldHeight: Int, inset: Dimension): Rectangle = {
    val scale = math.min((area.width - inset.width).max(0).toDouble / worldWidth.max(1),
                         (area.height - inset.height).max(0).toDouble / worldHeight.max(1))
    val width = (scale * worldWidth).toInt + inset.width
    val height = (scale * worldHeight).toInt + inset.height
    new Rectangle(area.x + (area.width - width) / 2, area.y + (area.height - height) / 2, width, height)
  }

  def pages(heights: Seq[Int], available: Int): Seq[Seq[Int]] = {
    val result = scala.collection.mutable.ArrayBuffer[Seq[Int]]()
    var page = Vector[Int]()
    var used = 0
    heights.zipWithIndex.foreach { (height, index) =>
      if (page.nonEmpty && used + height + 8 > available) {
        result += page
        page = Vector()
        used = 0
      }
      page :+= index
      used += height + 8
    }
    if (page.nonEmpty) result += page
    result.toSeq
  }
}
