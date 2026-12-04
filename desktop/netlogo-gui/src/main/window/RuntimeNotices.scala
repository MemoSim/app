// Modified for MemoSim, a modified fork of NetLogo: runtime errors without blocking dialogs. Created 2026-12-02.
// Licensed GPL-2.0-or-later as part of MemoSim.

package org.nlogo.window

import java.nio.charset.StandardCharsets
import java.nio.file.{ Files, Paths, StandardOpenOption }
import java.time.LocalDateTime

/**
 * Runtime errors are reported, not thrown at the user.
 *
 * A model that reads a reporter before it can work (the classic `TICKS` before `RESET-TICKS`, a monitor pointed at
 * a procedure that needs `setup`) used to stop everything with a modal "Runtime Error" dialog that had to be
 * dismissed — and every monitor refresh could open it again. MemoSim instead:
 *
 *  - appends the message to the model's output area, where the user already looks for `show`/`print`,
 *  - writes it (with the stack) to `~/Library/Application Support/NetLogo Chat/runtime-errors.log`,
 *  - collapses repeats: the same message within a few seconds is reported once with a count.
 *
 * Nothing is executed on the user's behalf and no state is changed: the error is still visible, it just does not
 * gate the interface.
 */
object RuntimeNotices {

  private val repeatWindowMillis = 8000L
  private val seen = scala.collection.mutable.Map[String, (Long, Int)]()

  /** Where a message goes besides the log file: the output area, installed by `App` once the frame exists. */
  @volatile var sink: Option[String => Unit] = None

  private def logFile =
    Paths.get(System.getProperty("user.home"), "Library", "Application Support", "NetLogo Chat", "runtime-errors.log")

  /** Reports one runtime error. Returns the text that was shown (for tests). */
  def report(message: String, detail: String): String = synchronized {
    val text = Option(message).map(_.trim).filter(_.nonEmpty).getOrElse("Runtime error")
    val now = System.currentTimeMillis
    val (line, times) = seen.get(text) match {
      case Some((at, count)) if now - at < repeatWindowMillis =>
        val updated = (at, count + 1)
        seen(text) = updated
        (s"ERROR: $text  (repeated ${updated._2} times)", updated._2)
      case _ =>
        seen(text) = (now, 1)
        (s"ERROR: $text", 1)
    }
    if (times == 1) {
      // only the first occurrence of a burst is appended, so a monitor refreshing every tick cannot flood the area
      sink.foreach(show => try show(line) catch { case _: Throwable => () })
      append(line, detail)
    }
    line
  }

  private def append(line: String, detail: String): Unit =
    try {
      Files.createDirectories(logFile.getParent)
      if (Files.exists(logFile) && Files.size(logFile) > 1024 * 1024)
        Files.move(logFile, logFile.resolveSibling("runtime-errors.log.1"),
          java.nio.file.StandardCopyOption.REPLACE_EXISTING)
      val body = s"${LocalDateTime.now().withNano(0)}  $line\n" +
        Option(detail).filter(_.nonEmpty).map(d => d.linesIterator.map("    " + _).mkString("\n") + "\n").getOrElse("")
      Files.writeString(logFile, body, StandardCharsets.UTF_8,
        StandardOpenOption.CREATE, StandardOpenOption.APPEND)
      println(s"[memosim] $line")
    } catch { case _: Throwable => () }

  /** Test hook: forget the repeat window. */
  private[nlogo] def reset(): Unit = synchronized(seen.clear())
}
