// Modified for MemoSim, a modified fork of NetLogo: the Story tab. Created 2026-12-01.
// Licensed GPL-2.0-or-later as part of MemoSim.

package org.nlogo.app.storytab

import java.awt.{ BorderLayout, Component, Dimension }
import java.nio.charset.StandardCharsets
import java.nio.file.{ Files, Paths }
import javax.swing.{ AbstractAction, JPanel, ScrollPaneConstants }

import javafx.application.Platform
import javafx.concurrent.Worker
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.web.{ WebEngine, WebView }

import netscape.javascript.JSObject
import org.json.simple.JSONValue

import org.nlogo.api.FileIO
import org.nlogo.app.App
import org.nlogo.app.common.MenuTab
import org.nlogo.awt.UserCancelException
import org.nlogo.core.{ I18N, Model }
import org.nlogo.swing.{ BoxAlign, BoxRow, FileDialog, FocusRoot, OptionPane, ScrollPane, ToolBarActionButton, Utils,
                         ZoomableBorder }
import org.nlogo.theme.{ InterfaceColors, ThemeSync }
import org.nlogo.window.{ Events => WindowEvents }

/**
 * The Story tab: a browser for the model's `<story>` HTML document.
 *
 * The page is a normal HTML presentation (headings, prose, tables, images) plus live widgets — charts and
 * numbers computed by running the model through [[StoryBridge]]. When a model has no story, a starter one is
 * generated from its own widgets by [[StoryTemplate]], so the tab always shows something useful.
 */
class StoryTab(getModelDir: () => String, app: App)
  extends JPanel
  with MenuTab
  with FocusRoot
  with ThemeSync
  with WindowEvents.LoadModelEvent.Handler
  with WindowEvents.ResourcesChangedEvent.Handler {

  /** The model's own story section ("" when the model has none) — this is what gets saved back. */
  private var modelStory: String = ""
  private var modelTitle: String = ""
  private var experiments: Seq[(String, Int)] = Seq()
  private var currentModel: Option[Model] = None
  /** what is on screen right now, so Refresh can tell whether anything changed */
  private var renderedStory: String = ""

  private val htmlPanel = new HTMLPanel
  private val scrollPane = new ScrollPane(htmlPanel, ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER,
                                          ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER)

  scrollPane.setBorder(null)

  private val refreshButton = new ToolBarActionButton(new AbstractAction(I18N.gui.get("tabs.story.refresh")) {
    override def actionPerformed(e: java.awt.event.ActionEvent): Unit = render(force = true)
  }) {
    setIcon(Utils.iconScaledWithColor(this, "/images/update.png", 15, 15, () => InterfaceColors.toolbarImage()))
  }

  private val exportButton = new ToolBarActionButton(new AbstractAction(I18N.gui.get("tabs.story.export")) {
    override def actionPerformed(e: java.awt.event.ActionEvent): Unit = exportHtml()
  }) {
    setIcon(Utils.iconScaledWithColor(this, "/images/open.png", 15, 15, () => InterfaceColors.toolbarImage()))
  }

  private val toolbar = new BoxRow(Seq(refreshButton, exportButton), 10, BoxAlign.Start) {
    setOpaque(true)
    setBorder(new ZoomableBorder(24, 10, 12, 6))
  }

  locally {
    setLayout(new BorderLayout)
    setCanFocus(false)
    add(toolbar, BorderLayout.NORTH)
    add(scrollPane, BorderLayout.CENTER)
  }

  /** Saved into the model file by ModelSaver. */
  def story: String = modelStory

  /** The rendered document (a hand-written story, or the generated starter). */
  private def currentPageStory: String =
    if (modelStory.trim.nonEmpty) modelStory
    else currentModel.map(m => StoryTemplate.defaultStory(m, experiments)).getOrElse(StoryTemplate.emptyStory)

  private def render(force: Boolean): Unit = {
    val body = currentPageStory
    if (!force && body == renderedStory) return
    renderedStory = body
    if (body.trim.isEmpty) htmlPanel.setPage(StoryTemplate.emptyStory)
    else htmlPanel.setPage(body)
  }

  override def getPreferredSize: Dimension = new Dimension(100, 100)

  override def getDefaultComponent: Option[Component] = Some(htmlPanel)

  override def requestFocus(): Unit = htmlPanel.requestFocus()

  private def exportHtml(): Unit = {
    val baseName = Option(modelTitle).map(_.trim).filter(_.nonEmpty).getOrElse("NetLogo model")
    try {
      val path = FileDialog.showFiles(this, I18N.gui.get("tabs.story.export.title"), java.awt.FileDialog.SAVE,
                                      baseName.replaceAll("[\\\\/:*?\"<>|]", "_") + " - story.html")
      val target = if (path.toLowerCase.endsWith(".html")) path else path + ".html"
      // The page turns its canvases into pictures of the runs made so far: outside MemoSim nothing can run the
      // model, so a live chart would be an empty box in the saved file.
      Files.writeString(Paths.get(target), htmlPanel.snapshot().getOrElse(htmlPanel.fullPage), StandardCharsets.UTF_8)
    } catch {
      case _: UserCancelException => // the user closed the dialog
      case e: Exception =>
        new OptionPane(this, I18N.gui.get("common.netlogo"),
                       I18N.gui.getN("tabs.story.export.failed", String.valueOf(e.getMessage)),
                       OptionPane.Options.Ok, OptionPane.Icons.error)
    }
  }

  // ---- events -----------------------------------------------------------------------------------------------

  override def handle(e: WindowEvents.LoadModelEvent): Unit = {
    currentModel = Some(e.model)
    modelTitle = e.model.title.getOrElse("")
    modelStory = e.model.story
    experiments = Seq()
    renderedStory = ""
    render(force = true)
  }

  override def handle(e: WindowEvents.ResourcesChangedEvent): Unit = render(force = true)

  override def syncTheme(): Unit = {
    toolbar.setBackground(InterfaceColors.toolbarBackground())
    refreshButton.syncTheme()
    exportButton.syncTheme()
    scrollPane.setBackground(InterfaceColors.infoBackground())
    htmlPanel.applyTheme()
  }

  // ---- the WebView ------------------------------------------------------------------------------------------

  /** Exposed to the page as `window.nlStory`; the page's helper wraps it in promises. */
  class JsApi {
    def call(id: String, method: String, argsJson: String): Unit = htmlPanel.bridge.call(id, method, argsJson)
  }

  private class HTMLPanel extends JFXPanel with FocusRoot {
    @volatile private var engine: Option[WebEngine] = None
    private var page: String = ""
    private var apiRef: JsApi = null // strong reference: JavaFX holds exposed Java objects weakly

    val bridge: StoryBridge = new StoryBridge(app, (id, json) => deliver(id, json))

    Platform.setImplicitExit(false)
    Platform.runLater(() => {
      val webView = new WebView
      webView.setContextMenuEnabled(false)
      val en = webView.getEngine
      en.setCreatePopupHandler(_ => null)

      en.getLoadWorker.stateProperty.addListener((_, _, state) => {
        state match {
          case Worker.State.SUCCEEDED =>
            attachBridge(en)
            applyTheme()
          case _ =>
        }
      })

      // A story must never navigate the tab away from the model; external links open in the real browser.
      en.locationProperty.addListener((_, _, loc) => {
        if (loc != null && (loc.startsWith("http://") || loc.startsWith("https://")))
          Platform.runLater(() => {
            org.nlogo.swing.BrowserLauncher.openURI(HTMLPanel.this, java.net.URI.create(loc))
            deliverPage()
          })
      })

      setScene(new Scene(webView))
      engine = Some(en)
      if (page.nonEmpty) en.loadContent(page, "text/html")
    })

    /**
     * Exposes the bridge to the page as `window.nlStory` and tells the runtime it may build its widgets.
     *
     * Java can only set the member once the document has loaded, which is *after* the runtime script has
     * already executed — so the page must be re-triggered here, and the repeat attempts cover the case where
     * JavaFX hands out a fresh `window` object after load.
     */
    private def attachBridge(en: WebEngine): Unit = {
      def once(): Unit =
        try {
          en.executeScript("window") match {
            case w: JSObject =>
              if (apiRef == null) apiRef = new JsApi
              w.setMember("nlStory", apiRef)
            case _ =>
          }
          en.executeScript("window.MemoStory && window.MemoStory.__bridgeReady && window.MemoStory.__bridgeReady()")
        } catch { case _: Throwable => () }

      once()
      Seq(120L, 400L, 1200L).foreach { delay =>
        val t = new javafx.animation.PauseTransition(javafx.util.Duration.millis(delay.toDouble))
        t.setOnFinished(_ => once())
        t.play()
      }
    }

    private def deliver(id: String, json: String): Unit =
      Platform.runLater(() => engine.foreach(en => try
        en.executeScript(s"window.__memosimDeliver(${JSONValue.toJSONString(id)}, ${JSONValue.toJSONString(json)})")
      catch { case _: Throwable => () }))

    def fullPage: String = page

    /**
     * Asks the page for its self-contained export: every chart as a PNG of what it draws now, no bridge, no
     * controls. Runs on the JavaFX thread and waits for it, because the caller is a Swing action handler.
     * `None` (caller falls back to the live page) if the page is not ready or has nothing to export.
     */
    def snapshot(): Option[String] = {
      val target = engine
      if (target.isEmpty) return None
      val task = new java.util.concurrent.FutureTask[String](new java.util.concurrent.Callable[String] {
        override def call(): String =
          try target.get.executeScript(
            "window.MemoStory && window.MemoStory.__exportSnapshot" +
              " ? window.MemoStory.__exportSnapshot({ when: new Date().toLocaleString() }) : ''"
          ) match {
            case text: String => text
            case _            => ""
          }
          catch { case _: Throwable => "" }
      })
      Platform.runLater(task)
      try Option(task.get(8, java.util.concurrent.TimeUnit.SECONDS)).filter(_.trim.nonEmpty)
      catch { case _: Throwable => None }
    }

    def setPage(body: String): Unit = {
      page = StoryPage.document(body)
      deliverPage()
    }

    private def deliverPage(): Unit =
      Platform.runLater(() => engine.foreach(en => try en.loadContent(page, "text/html") catch { case _: Throwable => () }))

    def applyTheme(): Unit =
      Platform.runLater(() => engine.foreach { en =>
        val theme =
          try {
            val c = InterfaceColors.interfaceBackground()
            if (c.getRed + c.getGreen + c.getBlue < 384) "dark" else "light"
          } catch { case _: Throwable => "light" }
        try en.executeScript(s"""document.documentElement.setAttribute('data-ms-theme','$theme')""")
        catch { case _: Throwable => () }
      })

    override def removeNotify(): Unit = ()
  }
}

/** The HTML document wrapper: direction/language detection, the story runtime, then the story body. */
object StoryPage {
  lazy val runtime: String =
    try FileIO.getResourceAsString("/story/story-runtime.js")
    catch { case _: Throwable => "" }

  private def isRtlChar(c: Char): Boolean =
    (c >= 0x0590 && c <= 0x08FF) || (c >= 0xFB1D && c <= 0xFDFF) || (c >= 0xFE70 && c <= 0xFEFF)

  private def isLatinLetter(c: Char): Boolean =
    (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')

  /** Letters that only Persian uses; their presence picks `fa` over `ar`. */
  private val PersianOnly = Set('\u067E', '\u0686', '\u0698', '\u06AF', '\u06CC', '\u06A9', '\u06C0')

  /** Plain text of the fragment, so tags and attribute JSON do not vote on the language. */
  private def plainText(html: String): String =
    html.replaceAll("(?s)<script.*?</script>", " ")
        .replaceAll("(?is)data-ms-[a-z]+='[^']*'", " ")
        .replaceAll("<[^>]+>", " ")

  /**
   * "rtl" when the document is actually written in a right-to-left script.
   * A story that merely mentions a Persian model name stays LTR — the ratio does the deciding.
   */
  def direction(html: String): String = {
    val text = plainText(html)
    var rtl = 0
    var latin = 0
    text.foreach { c =>
      if (isRtlChar(c)) rtl += 1 else if (isLatinLetter(c)) latin += 1
    }
    if (rtl >= 12 && rtl.toDouble / math.max(1, rtl + latin) >= 0.30) "rtl" else "ltr"
  }

  /** "fa" for Persian, "ar" for other Arabic-script text, "en" otherwise. */
  def language(html: String, dir: String): String =
    if (dir != "rtl") "en"
    else if (plainText(html).exists(PersianOnly.contains)) "fa"
    else "ar"

  def document(body: String): String = {
    val dir = direction(body)
    val lang = language(body, dir)
    s"""<!DOCTYPE html>
       |<html lang="$lang" dir="$dir">
       |<head>
       |<meta charset="utf-8">
       |<meta name="viewport" content="width=device-width, initial-scale=1">
       |<title>Story</title>
       |<style>html,body{margin:0;padding:0;}</style>
       |<script>$runtime</script>
       |</head>
       |<body>
       |$body
       |</body>
       |</html>""".stripMargin
  }
}
