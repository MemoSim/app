// Modified for MemoSim, a modified fork of NetLogo: tests for the Story tab's document wrapper.
// Fixtures are ASCII with \\uXXXX escapes: this build compiles with -encoding us-ascii.

package org.nlogo.app.storytab

import org.nlogo.util.AnyFunSuiteEx

/** The story document must be laid out for the script it is written in, not for English by default. */
class StoryPageTests extends AnyFunSuiteEx {

  private val english =
      "<article class=\"ms-story\">\n" +
      "<h1>An epidemic in three acts</h1>\n" +
      "<p class=\"ms-lede\">Why a slow start still fills the hospital.</p>\n" +
      "<div data-ms-chart='{\"title\":\"The curve\",\"series\":[{\"key\":\"Sick\",\"code\":\"count turtles with [ sick? ]\"}]}'></div>\n" +
      "</article>\n"

  private val persian =
      "<article class=\"ms-story\">\n" +
      "<h1>\u06CC\u06A9 \u0631\u0648\u0632 \u062F\u0631 \u0632\u0646\u062F\u06AF\u06CC \u06CC\u06A9 \u0647\u0645\u0647\u200C\u06AF\u06CC\u0631\u06CC</h1>\n" +
      "<p class=\"ms-lede\">\u0686\u0631\u0627 \u0634\u06CC\u0648\u0639\u06CC \u06A9\u0647 \u062F\u0631 \u0622\u063A\u0627\u0632 \u0628\u06CC\u200C\u062E\u0637\u0631 \u0628\u0647 \u0646\u0638\u0631 \u0645\u06CC\u200C\u0631\u0633\u062F\u060C \u0633\u0647 \u0647\u0641\u062A\u0647 \u0628\u0639\u062F \u0647\u0645\u0647 \u062A\u062E\u062A\u200C\u0647\u0627\u06CC \u0628\u06CC\u0645\u0627\u0631\u0633\u062A\u0627\u0646 \u0631\u0627 \u067E\u0631 \u0645\u06CC\u200C\u06A9\u0646\u062F\u061F</p>\n" +
      "<h2>\u06CC\u06A9 \u0639\u0641\u0648\u0646\u062A \u0686\u06AF\u0648\u0646\u0647 \u0628\u0647 \u0647\u0645\u0647\u200C\u06AF\u06CC\u0631\u06CC \u062A\u0628\u062F\u06CC\u0644 \u0645\u06CC\u200C\u0634\u0648\u062F</h2>\n" +
      "<p>\u0647\u0631 \u0641\u0631\u062F \u0628\u06CC\u0645\u0627\u0631 \u0628\u0647\u200C\u0637\u0648\u0631 \u062A\u0635\u0627\u062F\u0641\u06CC \u0628\u0627 \u062F\u06CC\u06AF\u0631\u0627\u0646 \u0628\u0631\u062E\u0648\u0631\u062F \u0645\u06CC\u200C\u06A9\u0646\u062F \u0648 \u0628\u0627 \u0627\u062D\u062A\u0645\u0627\u0644 \u0633\u0631\u0627\u06CC\u062A\u200C\u067E\u0630\u06CC\u0631\u06CC \u0648\u06CC\u0631\u0648\u0633 \u0631\u0627 \u0645\u0646\u062A\u0642\u0644 \u0645\u06CC\u200C\u06A9\u0646\u062F.</p>\n" +
      "<div data-ms-chart='{\"title\":\"curve\",\"params\":[\"infectiousness\"],\"series\":[{\"key\":\"sick\",\"code\":\"count turtles with [ sick? ]\"}]}'></div>\n" +
      "</article>\n"

  private val arabic =
      "<article class=\"ms-story\">\n" +
      "<h1>\u064A\u0648\u0645 \u0641\u064A \u062D\u064A\u0627\u0629 \u0648\u0628\u0627\u0621</h1>\n" +
      "<p class=\"ms-lede\">\u0644\u0645\u0627\u0630\u0627 \u064A\u0628\u062F\u0648 \u0627\u0644\u062A\u0641\u0634\u064A \u063A\u064A\u0631 \u0645\u0624\u0630 \u0641\u064A \u0627\u0644\u0628\u062F\u0627\u064A\u0629 \u062B\u0645 \u064A\u0645\u0644\u0623 \u0627\u0644\u0645\u0633\u062A\u0634\u0641\u0649 \u0628\u0639\u062F \u062B\u0644\u0627\u062B\u0629 \u0623\u0633\u0627\u0628\u064A\u0639\u061F</p>\n" +
      "<p>\u0643\u0644 \u0634\u062E\u0635 \u0645\u0631\u064A\u0636 \u064A\u0644\u062A\u0642\u064A \u0628\u0627\u0644\u0622\u062E\u0631\u064A\u0646 \u0639\u0634\u0648\u0627\u0626\u064A\u0627 \u0648\u064A\u0646\u0642\u0644 \u0627\u0644\u0641\u064A\u0631\u0648\u0633 \u0628\u0627\u062D\u062A\u0645\u0627\u0644 \u0645\u0639\u064A\u0646.</p>\n" +
      "</article>\n"

  test("an English story is left to right") {
    assertResult("ltr")(StoryPage.direction(english))
    assertResult("en")(StoryPage.language(english, "ltr"))
  }

  test("a Persian story is right to left and tagged fa") {
    assertResult("rtl")(StoryPage.direction(persian))
    assertResult("fa")(StoryPage.language(persian, "rtl"))
  }

  test("an Arabic story is right to left and tagged ar") {
    assertResult("rtl")(StoryPage.direction(arabic))
    assertResult("ar")(StoryPage.language(arabic, "rtl"))
  }

  test("the html element carries the direction and the language") {
    val fa = StoryPage.document(persian)
    assert(fa.contains("dir=\"rtl\""), fa.take(200))
    assert(fa.contains("lang=\"fa\""), fa.take(200))
    val en = StoryPage.document(english)
    assert(en.contains("dir=\"ltr\""), en.take(200))
    assert(en.contains("lang=\"en\""), en.take(200))
  }

  test("a widget's JSON does not decide the language") {
    // Latin reporters and slider names live inside data-ms-* attributes; they must not drown out the script.
    val mostlyWidgets =
      "<article>\n" +
      "<p>\u0645\u062F\u0644 \u0648\u06CC\u0631\u0648\u0633 \u0631\u0627 \u0627\u062C\u0631\u0627 \u06A9\u0646\u06CC\u062F \u0648 \u0645\u0646\u062D\u0646\u06CC \u0631\u0627 \u0628\u0628\u06CC\u0646\u06CC\u062F.</p>\n" +
      "<div data-ms-chart='{\"title\":\"curve\",\"params\":[\"infectiousness\",\"chance-recover\",\"number-people\"],\"series\":[{\"key\":\"Sick\",\"code\":\"count turtles with [ sick? ]\"},{\"key\":\"Immune\",\"code\":\"count turtles with [ immune? ]\"}]}'></div>\n" +
      "</article>\n"
    assertResult("rtl")(StoryPage.direction(mostlyWidgets))
  }
}
