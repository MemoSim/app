// Modified for MemoSim, a modified fork of NetLogo: Story tab default narrative. Created 2026-12-01.
// Licensed GPL-2.0-or-later as part of MemoSim.

package org.nlogo.app.storytab

import java.util.{ ArrayList => JArrayList }

import com.vladsch.flexmark.Extension
import com.vladsch.flexmark.html.HtmlRenderer
import com.vladsch.flexmark.parser.{ Parser, ParserEmulationProfile }
import com.vladsch.flexmark.util.options.MutableDataSet
import com.vladsch.flexmark.ext.autolink.AutolinkExtension
import com.vladsch.flexmark.ext.escaped.character.EscapedCharacterExtension

import org.nlogo.core.{ Model, Widget }

/**
 * Builds the starter story for a model that does not carry a hand-written `<story>` section.
 *
 * The point is that the Story tab is never an empty page: every model immediately gets a readable
 * narrative — its title, its Info tab, its own monitors as headline numbers, and a live chart built from
 * its own plots (pen update code `plot count turtles` becomes the reporter `count turtles`) with the
 * model's sliders wired up, so the reader can move a parameter and watch the curve change.
 */
object StoryTemplate {

  private def parser: Parser = {
    val options = new MutableDataSet()
    options.setFrom(ParserEmulationProfile.PEGDOWN)
    val extensions = new JArrayList[Extension]()
    extensions.add(EscapedCharacterExtension.create())
    extensions.add(AutolinkExtension.create())
    options.set(Parser.EXTENSIONS, extensions)
    options.set(Parser.MATCH_CLOSING_FENCE_CHARACTERS, Boolean.box(false))
    Parser.builder(options.toImmutable).build()
  }

  private val renderer: HtmlRenderer =
    HtmlRenderer.builder(new MutableDataSet().setFrom(ParserEmulationProfile.PEGDOWN).toImmutable).build()

  def markdownToHtml(markdown: String): String =
    if (markdown.trim.isEmpty) "" else renderer.render(parser.parse(markdown.replace("\r\n", "\n").replace('\r', '\n')))

  private def esc(s: String): String =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

  /** attribute-safe: the spec sits inside single quotes. */
  private def attr(s: String): String = esc(s).replace("'", "&#39;")

  private def jsonStr(s: String): String =
    "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""

  private def pensOf(w: Widget): Seq[(String, String)] = w match {
    case p: org.nlogo.core.Plot =>
      p.pens.flatMap { pen =>
        val code = Option(pen.updateCode).map(_.trim).getOrElse("")
        if (code.startsWith("plot ") && !code.contains('\n') && !code.contains(';'))
          Some((if (pen.display.nonEmpty) pen.display else code.stripPrefix("plot ").trim, code.stripPrefix("plot ").trim))
        else None
      }
    case _ => Nil
  }

  private def slidersOf(w: Widget): Seq[String] = w match {
    case s: org.nlogo.core.Slider if s.varName.nonEmpty => Seq(s.varName)
    case _                                              => Nil
  }

  private def monitorsOf(w: Widget): Seq[(String, String)] = w match {
    case m: org.nlogo.core.Monitor if m.source.exists(_.trim.nonEmpty) =>
      val code = m.source.map(_.trim).getOrElse("")
      Seq((m.display.map(_.trim).filter(_.nonEmpty).getOrElse(code), code))
    case _ => Nil
  }

  private def horizon(model: Model, experiments: Seq[(String, Int)]): Int =
    experiments.headOption.map(_._2).filter(_ > 0).getOrElse(200)

  def defaultStory(model: Model, experiments: Seq[(String, Int)]): String = {
    val title = model.title.map(_.trim).filter(_.nonEmpty).getOrElse("This model")
    val widgets = model.widgets
    val pens = widgets.flatMap(pensOf)
    val monitors = widgets.flatMap(monitorsOf).take(4)
    val params = widgets.flatMap(slidersOf).take(3)
    val ticks = horizon(model, experiments)

    // Series for the opening chart: the model's own plots, else its monitors, else the turtle count.
    val series =
      if (pens.nonEmpty) pens
      else if (monitors.nonEmpty) monitors
      else Seq(("Population", "count turtles"))

    val chartSpec =
      s"""{"title":"${attr(title)} over time","setup":"setup","go":"go","ticks":$ticks,"""" +
      s""""params":[${params.map(p => jsonStr(p)).mkString(",")}],""" +
      s""""series":[${series.map { case (k, c) =>
            s"""{"key":${jsonStr(k)},"code":${jsonStr(c)}}"""
          }.mkString(",")}]}"""

    val kpis =
      if (monitors.isEmpty) ""
      else
        s"""<div class="ms-kpis">
           |${monitors.map { case (label, code) =>
               s"""  <div class="ms-kpi" data-ms-monitor='{"label":"${attr(label)}","code":"${attr(code)}","note":"live value"}'>
                  |    <div class="ms-kpi-label">${esc(label)}</div><div class="ms-kpi-value">—</div>
                  |  </div>""".stripMargin
             }.mkString("\n")}
           |</div>""".stripMargin

    val info = markdownToHtml(model.info)

    val scenarioList =
      if (experiments.isEmpty) ""
      else
        s"""<h2>Saved scenarios</h2>
           |<p>The model defines ${experiments.size} BehaviorSpace experiment${if (experiments.size == 1) "" else "s"}.
           |Each one sweeps parameters and records the results; the numbers below are the tick limits it runs to.</p>
           |<table><tr><th>Experiment</th><th>Ticks</th></tr>
           |${experiments.map { case (name, limit) => s"<tr><td>${esc(name)}</td><td>${if (limit > 0) limit.toString else "—"}</td></tr>" }.mkString("\n")}
           |</table>
           |<p class="ms-note">Open Tools &rarr; BehaviorSpace to edit or run them.</p>""".stripMargin

    s"""<article class="ms-story">
       |  <h1>${esc(title)}</h1>
       |  <p class="ms-lede">An interactive story of this model. Move a control, press Run, and the chart is
       |  produced by running the model itself — not by a saved picture.</p>
       |  $kpis
       |
       |  <h2>Watch it run</h2>
       |  <p>This is the model's own plot, replayed inside the page: the same reporters, the same ticks.
       |  ${if (params.nonEmpty) "The controls below set the model's parameters before each run."
         else "Add sliders to the Interface tab to get controls here."}</p>
       |  <div data-ms-chart='${attr(chartSpec)}'></div>
       |
       |  ${if (info.nonEmpty) s"<h2>What this model does</h2>\n  <div class=\"ms-info\">$info</div>" else ""}
       |
       |  $scenarioList
       |
       |  <hr>
       |  <p class="ms-note">This starter story is generated from the model's widgets and Info tab.
       |  A richer story can be written into the model file as its <code>&lt;story&gt;</code> section.</p>
       |</article>""".stripMargin
  }

  /** Shown when a model has no story and nothing to generate from. */
  val emptyStory: String =
    """<article class="ms-story">
      |  <h1>No story yet</h1>
      |  <p class="ms-lede">This model has no <code>&lt;story&gt;</code> section, and it has no plots,
      |  monitors or parameters to build a starter story from.</p>
      |  <p>Open the Interface tab and add a plot or a monitor, or ask the MemoSim assistant to write a story
      |  for this model. A story is plain HTML saved in the model file, and it can embed live widgets:</p>
      |  <pre><code>&lt;div data-ms-chart='{"title":"…","ticks":200,
      |  "series":[{"key":"Population","code":"count turtles"}]}'&gt;&lt;/div&gt;</code></pre>
      |  <p class="ms-note">The Story tab is a browser for this document: charts, controls and numbers on this
      |  page are produced by running the model.</p>
      |</article>""".stripMargin
}
