// Modified for MemoSim, a modified fork of NetLogo: regression tests for the chat pane's clipboard scripts.

package org.nlogo.chat

import org.nlogo.util.AnyFunSuiteEx

/**
 * The paste script is assembled from a margin-stripped block plus a JSON string literal. A missing
 * `stripMargin` shipped the `|` characters to the browser, which threw `SyntaxError: Unexpected token '|'`
 * out of the JavaFX event filter — and NetLogo turns that into a fatal error dialog. These tests pin the shape.
 */
class ChatClipboardTests extends AnyFunSuiteEx {

  /** `||` is legitimate JavaScript; a line starting with `|` means the margin was never stripped. */
  private def strayMarginBars(script: String): Boolean =
    script.split("\n").exists(line => line.trim.startsWith("|"))

  test("the paste script carries no stripMargin bars") {
    val js = ChatPanel.pasteJs("hello")
    assert(!strayMarginBars(js), js)
    assert(js.startsWith("(function(text)"), js)
    assert(js.trim.endsWith(")"), js)
  }

  test("the paste script embeds the text as one JSON string literal") {
    val js = ChatPanel.pasteJs("""a "quoted" \ value""")
    assert(js.contains("""\"quoted\""""), js)
    assert(js.contains("\\\\"), js) // the backslash is escaped, not left raw
  }

  test("the select-all script carries no stripMargin bars") {
    assert(!strayMarginBars(ChatPanel.selectAllJs), ChatPanel.selectAllJs)
  }

  test("an empty clipboard still yields a valid script") {
    val js = ChatPanel.pasteJs("")
    assert(!strayMarginBars(js), js)
    assert(js.contains("\"\""), js)
  }
}
