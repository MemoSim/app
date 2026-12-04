// Modified for MemoSim, a modified fork of NetLogo: tests for non-blocking runtime notices.

package org.nlogo.window

import org.nlogo.util.AnyFunSuiteEx

class RuntimeNoticesTests extends AnyFunSuiteEx {

  test("a message reaches the output sink") {
    RuntimeNotices.reset()
    val shown = scala.collection.mutable.ListBuffer[String]()
    RuntimeNotices.sink = Some(text => shown += text)
    try {
      RuntimeNotices.report("The tick counter has not been started yet. Use RESET-TICKS.", "stack")
      assert(shown.size == 1, shown.toList)
      assert(shown.head.contains("ERROR: The tick counter has not been started yet"), shown.head)
    } finally {
      RuntimeNotices.sink = None
      RuntimeNotices.reset()
    }
  }

  test("a burst of the same error is shown once") {
    RuntimeNotices.reset()
    val shown = scala.collection.mutable.ListBuffer[String]()
    RuntimeNotices.sink = Some(text => shown += text)
    try {
      (1 to 5).foreach(_ => RuntimeNotices.report("boom", "stack"))
      assert(shown.size == 1, shown.toList)
      // the repeat is still counted, so a later report says so
      assert(RuntimeNotices.report("boom", "stack").contains("repeated"), "repeat count not reported")
    } finally {
      RuntimeNotices.sink = None
      RuntimeNotices.reset()
    }
  }

  test("different errors are not collapsed") {
    RuntimeNotices.reset()
    val shown = scala.collection.mutable.ListBuffer[String]()
    RuntimeNotices.sink = Some(text => shown += text)
    try {
      RuntimeNotices.report("first", "")
      RuntimeNotices.report("second", "")
      assert(shown.toList == Seq("ERROR: first", "ERROR: second"), shown.toList)
    } finally {
      RuntimeNotices.sink = None
      RuntimeNotices.reset()
    }
  }

  test("an empty message still produces a usable line") {
    RuntimeNotices.reset()
    assert(RuntimeNotices.report("", "").startsWith("ERROR: Runtime error"))
    RuntimeNotices.reset()
  }

  test("a failing sink cannot break reporting") {
    RuntimeNotices.reset()
    RuntimeNotices.sink = Some(_ => throw new RuntimeException("the output area is gone"))
    try assert(RuntimeNotices.report("still fine", "").contains("still fine"))
    finally { RuntimeNotices.sink = None; RuntimeNotices.reset() }
  }
}
