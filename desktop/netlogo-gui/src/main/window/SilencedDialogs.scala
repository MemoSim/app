// Modified for MemoSim, a modified fork of NetLogo: non-blocking model-open notices. Created 2026-12-01.
// Licensed GPL-2.0-or-later as part of MemoSim.

package org.nlogo.window

import java.nio.charset.StandardCharsets
import java.nio.file.{ Files, Paths, StandardOpenOption }
import java.time.LocalDateTime

/**
 * MemoSim opens models without stopping at a dialog.
 *
 * NetLogo asks the user to confirm every older-version model, every failed autoconversion and every 2D/3D
 * mismatch. Inside MemoSim those dialogs block a double-click open (and the chat's own model loads), so the
 * answer is decided here — the safe choice — and written to a log the user can read afterwards:
 *
 *  `~/Library/Application Support/NetLogo Chat/model-open.log`
 */
object SilencedDialogs {

  private def logFile =
    Paths.get(System.getProperty("user.home"), "Library", "Application Support", "NetLogo Chat", "model-open.log")

  /** Appends one line; never throws, because a notice must not be able to break opening a model. */
  def log(topic: String, message: String): Unit =
    try {
      Files.createDirectories(logFile.getParent)
      val line = s"${LocalDateTime.now().withNano(0)}  [$topic]  ${message.replace('\n', ' ')}\n"
      Files.writeString(logFile, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)
      println(s"[memosim] $topic: $message")
    } catch { case _: Throwable => () }

  /** The last `n` lines, for a "what was skipped" report in the chat or the story. */
  def tail(n: Int): Seq[String] =
    try {
      val lines = Files.readAllLines(logFile, StandardCharsets.UTF_8)
      import scala.jdk.CollectionConverters.*
      lines.asScala.toSeq.takeRight(n)
    } catch { case _: Throwable => Nil }
}
