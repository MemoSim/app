// Modified for MemoSim, a modified fork of NetLogo: Story tab model bridge. Created 2026-12-01.
// Licensed GPL-2.0-or-later as part of MemoSim.

package org.nlogo.app.storytab

import java.awt.EventQueue
import java.nio.charset.StandardCharsets
import java.nio.file.{ Files, Paths, StandardOpenOption }
import java.time.LocalTime
import java.util.concurrent.Executors

import java.util.{ LinkedHashMap => MLinkedHashMap }

import scala.collection.mutable.ListBuffer

import org.json.simple.{ JSONValue }
import org.json.simple.parser.JSONParser

import org.nlogo.api.{ Dump, SimpleJobOwner }
import org.nlogo.core.{ AgentKind, CompilerException }
import org.nlogo.app.App
import org.nlogo.nvm.EngineException

/**
 * Runs the model on behalf of the Story tab's interactive widgets.
 *
 * The page calls `window.nlStory.call(id, method, argsJson)`; the reply arrives later as
 * `window.__memosimDeliver(id, jsonString)` (see resources/story/story-runtime.js).
 *
 * Threading: every request is handed to one worker thread. NetLogo model execution must NOT run on the
 * AWT event thread, and reading the Interface tab's widgets must run ON it — this class keeps both rules
 * in one place (the same split ChatBridge uses for the chat pane).
 */
class StoryBridge(app: App, deliver: (String, String) => Unit) {


  private type Obj = MLinkedHashMap[String, AnyRef]

  /**
   * One line per request in `~/Library/Application Support/NetLogo Chat/story.log`.
   * The WebView cannot be inspected from outside, so this file is the only evidence when a widget misbehaves.
   */
  private def log(line: String): Unit =
    try {
      if (StoryBridge.disableLog) return
      val dir = Paths.get(System.getProperty("user.home"), "Library", "Application Support", "NetLogo Chat")
      Files.createDirectories(dir)
      val file = dir.resolve("story.log")
      if (Files.exists(file) && Files.size(file) > 512 * 1024) Files.move(file, dir.resolve("story.log.1"),
        java.nio.file.StandardCopyOption.REPLACE_EXISTING)
      Files.writeString(file, s"${LocalTime.now.withNano(0)}  $line\n", StandardCharsets.UTF_8,
        StandardOpenOption.CREATE, StandardOpenOption.APPEND)
    } catch { case _: Throwable => () }

  private def clip(s: String, n: Int): String = {
    val one = Option(s).getOrElse("").replace('\n', ' ').trim
    if (one.length <= n) one else one.take(n) + "…"
  }

  private val worker = Executors.newSingleThreadExecutor { r =>
    val t = new Thread(r, "memosim-story")
    t.setDaemon(true)
    t
  }

  /** Replies on the JavaFX thread via `deliver`; never throws. */
  def call(id: String, method: String, argsJson: String): Unit =
    worker.execute(() => {
      val started = System.currentTimeMillis()
      val reply =
        try JSONValue.toJSONString(dispatch(method, parseArgs(argsJson)))
        catch { case t: Throwable => JSONValue.toJSONString(failure(message(t))) }
      val outcome =
        try {
          val text = reply
          if (text.contains("\"ok\":false")) "FAILED " + clip(text, 300) else "ok"
        } catch { case _: Throwable => "?" }
      log(f"$method%-8s ${System.currentTimeMillis() - started}%5dms  $outcome")
      deliver(id, reply)
    })

  def dispose(): Unit = worker.shutdownNow()

  // ---- dispatch ----------------------------------------------------------------------------------------------

  private def dispatch(method: String, args: MLinkedHashMap[String, AnyRef]): AnyRef = method match {
    case "info"    => info()
    case "command" => runCommand(string(args, "code"))
    case "report"  => runReport(string(args, "code"))
    case "observe" => observe(args)
    case "stop"    => { app.workspace.halt(); ok() }
    case other     => failure(s"unknown story method '$other'")
  }

  // ---- model metadata ----------------------------------------------------------------------------------------

  /**
   * Everything the page needs to draw controls: the Interface tab's parameters with their current values,
   * the model's plots (as ready-to-run series), the saved BehaviorSpace experiments and the GUI theme.
   */
  private def info(): AnyRef = {
    val widgets = onEdt(app.tabManager.interfaceTab.iP.getWidgetsForSaving)
    val params = new java.util.ArrayList[AnyRef]()

    widgets.foreach {
      case s: org.nlogo.core.Slider if s.varName.nonEmpty =>
        params.add(param("slider", s.varName, s.display.getOrElse(s.varName),
          Some(Double.box(s.default)), Some(number(s.min, 0)), Some(number(s.max, 100)), Some(number(s.step, 1))))

      case s: org.nlogo.core.Switch if s.variable.exists(_.nonEmpty) =>
        params.add(param("switch", s.varName, s.display.getOrElse(s.varName),
          Some(Boolean.box(s.on)), None, None, None))

      case c: org.nlogo.core.Chooser if c.varName.nonEmpty =>
        val choices = new java.util.ArrayList[AnyRef]()
        c.choices.foreach(ch => choices.add(ch.value.asInstanceOf[AnyRef]))
        val o = param("chooser", c.varName, c.display.getOrElse(c.varName),
          Some(c.default.asInstanceOf[AnyRef]), None, None, None)
        o.put("choices", choices)
        params.add(o)

      case i: org.nlogo.core.InputBox if i.varName.nonEmpty =>
        params.add(param("input", i.varName, i.varName, Some(i.default.asInstanceOf[AnyRef]), None, None, None))

      case _ =>
    }

    // current values win over widget defaults (the user may have moved a slider)
    val it = params.iterator()
    while (it.hasNext) {
      val p = it.next().asInstanceOf[MLinkedHashMap[String, AnyRef]]
      val key = p.get("key").toString
      currentValue(key).foreach(v => p.put("value", v))
    }

    val plots = new java.util.ArrayList[AnyRef]()
    widgets.foreach {
      case p: org.nlogo.core.Plot if p.pens.nonEmpty =>
        val pens = new java.util.ArrayList[AnyRef]()
        p.pens.foreach { pen =>
          reporterFromPen(pen.updateCode).foreach { code =>
            val o = new MLinkedHashMap[String, AnyRef]()
            o.put("key", if (pen.display.nonEmpty) pen.display else code)
            o.put("code", code)
            pens.add(o)
          }
        }
        if (!pens.isEmpty) {
          val o = new MLinkedHashMap[String, AnyRef]()
          o.put("title", p.display.getOrElse("Plot"))
          o.put("series", pens)
          plots.add(o)
        }
      case _ =>
    }

    val monitors = new java.util.ArrayList[AnyRef]()
    widgets.foreach {
      case m: org.nlogo.core.Monitor if m.source.exists(_.trim.nonEmpty) =>
        val o = new MLinkedHashMap[String, AnyRef]()
        o.put("label", m.display.getOrElse(m.source.get.trim))
        o.put("code", m.source.get.trim)
        monitors.add(o)
      case _ =>
    }

    val experiments = new java.util.ArrayList[AnyRef]()
    try app.labManager.getComponent.foreach { p =>
      val e = new MLinkedHashMap[String, AnyRef]()
      e.put("name", String.valueOf(p.name))
      e.put("setup", String.valueOf(p.setupCommands))
      e.put("go", String.valueOf(p.goCommands))
      e.put("ticks", Long.box(p.timeLimit.toLong))
      val params = new MLinkedHashMap[String, AnyRef]()
      try p.constants.foreach {
        case v: org.nlogo.api.RefEnumeratedValueSet =>
          params.put(v.variableName, v.values.headOption.map(x => x.asInstanceOf[AnyRef]).orNull)
        case v: org.nlogo.api.SteppedValueSet =>
          params.put(v.variableName, Double.box(v.firstValue.toDouble))
      } catch { case _: Throwable => }
      e.put("params", params)
      experiments.add(e)
    } catch { case _: Throwable => }

    val o = ok()
    o.put("title", titleText)
    o.put("theme", theme)
    o.put("tick", box(app.workspace.world.ticks))
    o.put("running", Boolean.box(app.workspace.jobManager.anyPrimaryJobs()))
    o.put("params", params)
    o.put("plots", plots)
    o.put("monitors", monitors)
    o.put("experiments", experiments)
    o.put("hasStory", Boolean.box(modelStory.nonEmpty))
    o
  }

  private def param(kind: String, key: String, display: String, value: Option[AnyRef],
                    min: Option[Double], max: Option[Double], step: Option[Double]): Obj = {
    val o = new MLinkedHashMap[String, AnyRef]()
    o.put("kind", kind)
    o.put("key", key)
    o.put("display", display)
    value.foreach(v => o.put("value", v))
    min.foreach(v => o.put("min", box(v)))
    max.foreach(v => o.put("max", box(v)))
    step.foreach(v => o.put("step", box(v)))
    o
  }

  private def currentValue(key: String): Option[AnyRef] =
    try Some(toJson(app.workspace.evaluateReporter(quietOwner(), key)))
    catch { case _: Throwable => None }

  /** `plot count turtles` / `plot ifelse-value …` → the reporter, so a model's own plots become story series. */
  private def reporterFromPen(code: String): Option[String] = {
    val trimmed = Option(code).map(_.trim).getOrElse("")
    if (trimmed.startsWith("plot ") && !trimmed.contains('\n') && !trimmed.contains(';'))
      Some(trimmed.stripPrefix("plot ").trim).filter(_.nonEmpty)
    else None
  }

  private def modelStory: String =
    try onEdt(app.story) catch { case _: Throwable => "" }

  private def titleText: String =
    app.workspace.modelTitle.map(_.trim).getOrElse("")

  private def theme: String =
    try onEdt {
      val c = org.nlogo.theme.InterfaceColors.interfaceBackground()
      if (c.getRed + c.getGreen + c.getBlue < 384) "dark" else "light"
    } catch { case _: Throwable => "light" }

  /**
   * Move the Interface tab's own widgets to the story's parameter values.
   *
   * Setting the global alone leaves the Interface tab showing a different number than the model holds, and a
   * slider that is later touched jumps. Going through `InterfaceGlobalWidget.valueObject` sets the widget and
   * raises `InterfaceGlobalEvent`, which is the same path as a user dragging the control — so the Interface tab,
   * the view and the story all agree on one value.
   */
  private def pushToWidgets(params: Map[String, Any]): Unit =
    try onEdt {
      import org.nlogo.app.interfacetab.WidgetWrapper
      import org.nlogo.window.InterfaceGlobalWidget
      val widgets = app.tabManager.interfaceTab.iP.getComponents.toSeq.collect {
        case w: WidgetWrapper => w.widget
      }.collect { case g: InterfaceGlobalWidget => g }
      widgets.foreach { g =>
        params.get(g.name).foreach { raw =>
          val boxed: AnyRef = raw match {
            case b: java.lang.Boolean => b
            case n: java.lang.Number  => Double.box(n.doubleValue)
            case other                => other.asInstanceOf[AnyRef]
          }
          try g.valueObject(boxed) catch { case _: Throwable => () }
        }
      }
    } catch { case _: Throwable => () }

  // ---- single commands / reporters ---------------------------------------------------------------------------

  private def runCommand(code: String): AnyRef = {
    if (code.trim.isEmpty) return failure("empty command")
    guardRunning() match {
      case Some(refusal) => refusal
      case None =>
        val owner = quietOwner()
        try {
          app.workspace.evaluateCommands(owner, code)
          flushEdt()
          if (owner.errors.isEmpty) ok() else failList(owner.errors.toList.map(m => err(m, "runtime")))
        } catch {
          case c: CompilerException => failList(List(compileErr(c)))
          case t: Throwable         => failList(List(err(message(t), "runtime")))
        }
    }
  }

  private def runReport(code: String): AnyRef = {
    if (code.trim.isEmpty) return failure("empty reporter")
    try {
      val owner = quietOwner()
      val value = app.workspace.evaluateReporter(owner, code)
      flushEdt()
      if (owner.errors.nonEmpty) failList(owner.errors.toList.map(m => err(m, "runtime")))
      else { val o = ok(); o.put("value", toJson(value)); o }
    } catch {
      case c: CompilerException => failList(List(compileErr(c)))
      case t: Throwable         => failList(List(err(message(t), "runtime")))
    }
  }

  // ---- the run loop behind every live chart ----------------------------------------------------------------

  /**
   * Sets the requested parameters, runs `setup` once, then `go` for N ticks, sampling each series per tick.
   * Compiled once per request so a 200-tick chart costs one compile instead of hundreds.
   */
  private def observe(args: MLinkedHashMap[String, AnyRef]): AnyRef = guardRunning() match {
    case Some(refusal) => refusal
    case None =>
      val ticks = clamp(number(args, "ticks", 200).toInt, 1, 5000)
      val setup = string(args, "setup")
      val go = { val g = string(args, "go"); if (g.trim.isEmpty) "go" else g }
      val budgetMs = math.max(1000L, number(args, "timeBudgetMs", 25000).toLong)
      val series = seriesFrom(args)
      val params = mapFrom(args, "params")
      val owner = quietOwner()
      val evaluator = app.workspace.evaluator
      val started = System.currentTimeMillis()

      def applyParams(): Unit = params.foreach { case (k, v) =>
        if (k.matches("[A-Za-z0-9_\\-?*!]+")) {
          app.workspace.evaluateCommands(owner, s"set $k ${literal(v)}")
          log(s"  set $k ${literal(v)}")
        }
      }

      try {
        // before setup: many models read their parameters while creating the world
        applyParams()
        if (setup.trim.nonEmpty) app.workspace.evaluateCommands(owner, setup)
        // after setup: `clear-all` in a setup can restore the Interface tab's own values, so the story's
        // parameters have to be applied once more or the controls would look inert
        pushToWidgets(params)
        applyParams()
        flushEdt()
        if (owner.errors.nonEmpty) return failList(owner.errors.toList.map(m => err(m, "runtime")))
        log(s"  run ticks=$ticks setup=${clip(setup, 40)} go=${clip(go, 40)} params=${params.keys.mkString(",")}")

        val goProc   = evaluator.compileCommands(go, AgentKind.Observer)
        val tickProc = evaluator.compileReporter("ticks")
        val procs    = series.map { case (key, code) => (key, evaluator.compileReporter(code)) }

        val tickValues = ListBuffer[Double]()
        val buffers = series.map { case (key, _) => key -> ListBuffer[AnyRef]() }.toMap

        var i = 0
        var timedOut = false
        while (i < ticks && !timedOut) {
          evaluator.runCompiledCommands(owner, goProc)
          tickValues += Double.box(numberValue(evaluator.runCompiledReporter(owner, tickProc)))
          procs.foreach { case (key, proc) =>
            buffers(key) += toJson(evaluator.runCompiledReporter(owner, proc))
          }
          i += 1
          if (i % 10 == 0 && System.currentTimeMillis() - started > budgetMs) timedOut = true
        }
        flushEdt()

        if (owner.errors.nonEmpty) return failList(owner.errors.toList.map(m => err(m, "runtime")))

        val ticksArr = new java.util.ArrayList[AnyRef]()
        tickValues.foreach(v => ticksArr.add(java.lang.Double.valueOf(v)))
        val seriesMap = new MLinkedHashMap[String, AnyRef]()
        buffers.foreach { case (key, buf) =>
          val arr = new java.util.ArrayList[AnyRef]()
          buf.foreach(v => arr.add(v))
          seriesMap.put(key, arr)
        }
        val values = new MLinkedHashMap[String, AnyRef]()
        params.keys.foreach { k =>
          try values.put(k, toJson(evaluator.runCompiledReporter(owner, evaluator.compileReporter(k))))
          catch { case _: Throwable => }
        }

        val o = ok()
        o.put("ticks", ticksArr)
        o.put("series", seriesMap)
        o.put("values", values)
        o.put("elapsedMs", Long.box(System.currentTimeMillis() - started))
        if (timedOut && i < ticks)
          o.put("warning", s"stopped at tick $i of $ticks (time limit ${budgetMs / 1000}s)")
        o
      } catch {
        case c: CompilerException => failList(List(compileErr(c)))
        case t: Throwable         => failList(List(err(message(t), "runtime")))
      }
  }

  private def seriesFrom(args: MLinkedHashMap[String, AnyRef]): List[(String, String)] =
    args.get("series") match {
      case list: java.util.List[?] =>
        import scala.jdk.CollectionConverters.*
        list.asScala.toList.flatMap {
          case m: java.util.Map[?, ?] =>
            val key = Option(m.get("key")).map(_.toString).getOrElse("")
            val code = Option(m.get("code")).map(_.toString).getOrElse("")
            if (code.trim.isEmpty) None else Some((if (key.isEmpty) code else key, code))
          case _ => None
        }
      case _ => Nil
    }

  private def mapFrom(args: MLinkedHashMap[String, AnyRef], key: String): Map[String, Any] =
    args.get(key) match {
      case m: java.util.Map[?, ?] =>
        import scala.jdk.CollectionConverters.*
        m.asScala.map { case (k, v) => k.toString -> v }.toMap
      case _ => Map.empty
    }

  // ---- guards / helpers -------------------------------------------------------------------------------------

  /** A story run and the Interface tab's Go must never interleave. */
  private def guardRunning(): Option[AnyRef] =
    if (app.workspace.jobManager.anyPrimaryJobs())
      Some(failure("The model is running in the Interface tab. Press the model's stop button (or run the story again after it finishes) — a story run would interleave with it."))
    else None

  private class QuietOwner extends SimpleJobOwner("Story", app.workspace.world.mainRNG, AgentKind.Observer) {
    val errors = ListBuffer[String]()
  }

  private def quietOwner(): QuietOwner = {
    val owner = new QuietOwner
    owner
  }

  private def onEdt[T](f: => T): T =
    if (EventQueue.isDispatchThread) f
    else {
      var result: Option[T] = None
      var failure: Option[Throwable] = None
      EventQueue.invokeAndWait(() => try result = Some(f) catch { case t: Throwable => failure = Some(t) })
      failure.foreach(throw _)
      result.get
    }

  private def flushEdt(): Unit = if (!EventQueue.isDispatchThread) EventQueue.invokeAndWait(() => ())

  private def parseArgs(json: String): MLinkedHashMap[String, AnyRef] = {
    val out = new MLinkedHashMap[String, AnyRef]()
    if (json == null || json.trim.isEmpty) return out
    try {
      (new JSONParser).parse(json) match {
        case m: java.util.Map[?, ?] =>
          import scala.jdk.CollectionConverters.*
          m.asScala.foreach { case (k, v) => out.put(k.toString, v.asInstanceOf[AnyRef]) }
        case _ =>
      }
    } catch { case _: Throwable => }
    out
  }

  private def string(args: MLinkedHashMap[String, AnyRef], key: String): String =
    Option(args.get(key)).map(_.toString).getOrElse("")

  private def number(args: MLinkedHashMap[String, AnyRef], key: String, default: Double): Double =
    args.get(key) match {
      case n: java.lang.Number => n.doubleValue
      case _                   => default
    }

  private def number(s: String, default: Double): Double =
    scala.util.Try(s.trim.toDouble).getOrElse(default)

  private def numberValue(v: AnyRef): Double = v match {
    case n: java.lang.Number => n.doubleValue
    case _                   => 0.0
  }

  private def clamp(v: Int, lo: Int, hi: Int): Int = math.max(lo, math.min(hi, v))

  /** A NetLogo literal for a value coming from JSON. */
  private def literal(v: Any): String = v match {
    case b: java.lang.Boolean => b.toString
    case n: java.lang.Number  => n.toString
    case s: String            => "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    case null                 => "\"\""
    case other                => "\"" + other.toString.replace("\"", "\\\"") + "\""
  }

  private def box(d: Double): AnyRef = Double.box(d)

  // ---- JSON replies -----------------------------------------------------------------------------------------

  private def ok(): Obj = { val o = new Obj; o.put("ok", Boolean.box(true)); o }

  private def failure(msg: String): Obj = failList(List(err(msg, "runtime")))

  private def err(msg: String, kind: String): AnyRef = {
    val o = new MLinkedHashMap[String, AnyRef]()
    o.put("message", msg); o.put("kind", kind); o
  }

  private def compileErr(c: CompilerException): AnyRef = {
    val o = new MLinkedHashMap[String, AnyRef]()
    o.put("message", String.valueOf(c.getMessage)); o.put("kind", "compile")
    o.put("start", Long.box(c.start.toLong)); o.put("end", Long.box(c.end.toLong))
    o
  }

  private def failList(errors: List[AnyRef]): Obj = {
    val arr = new java.util.ArrayList[AnyRef]()
    errors.foreach(arr.add)
    val o = new Obj
    o.put("ok", Boolean.box(false)); o.put("errors", arr)
    o
  }

  private def toJson(v: AnyRef): AnyRef = v match {
    case null                 => null
    case d: java.lang.Double  => if (d.isNaN || d.isInfinite) String.valueOf(Dump.logoObject(d)) else d
    case n: java.lang.Number  => n
    case b: java.lang.Boolean => b
    case s: String            => s
    case other                => Dump.logoObject(other, true, false)
  }

  private def message(e: Throwable): String = e match {
    case ee: EngineException => ee.runtimeErrorMessage
    case c: CompilerException => String.valueOf(c.getMessage)
    case other => Option(other.getMessage).getOrElse(other.toString)
  }
}

object StoryBridge {
  /** `-Dmemosim.story.log=false` silences the per-request log in story.log. */
  def disableLog: Boolean =
    Option(System.getProperty("memosim.story.log")).exists(v => v == "false" || v == "off")
}
