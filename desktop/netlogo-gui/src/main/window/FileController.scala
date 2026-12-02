// (C) Uri Wilensky. https://github.com/NetLogo/NetLogo

package org.nlogo.window

import java.awt.{ Component, Dialog, FileDialog => AWTFileDialog }
import java.awt.event.ActionEvent
import java.nio.file.Paths
import java.net.URI
import javax.swing.{ AbstractAction, JComponent }

import org.nlogo.api.{ FileIO, ModelReader, Version }
import org.nlogo.awt.UserCancelException
import org.nlogo.core.{ I18N, Model }
import org.nlogo.fileformat.{ ConversionError, ConversionWithErrors, ErroredConversion, FailedConversionResult }
import org.nlogo.swing.{ Button, FileDialog, MessageDialog }
import org.nlogo.workspace.{ ModelTracker, OpenModel, SaveModel },
  OpenModel.{ Controller => OpenModelController },
  SaveModel.{ Controller => SaveModelController }

import scala.util.Try

class FileController(owner: Component, modelTracker: ModelTracker) extends OpenModelController with SaveModelController {
  // OpenModel.Controller methods
  def errorOpeningURI(uri: URI, exception: Exception): Unit = {
    // MemoSim: a modal box here stops a double-click open dead. Log it and let the caller show the state.
    SilencedDialogs.log("open", s"$uri: ${exception.getMessage}")
    exception.printStackTrace()
  }

  def errorAutoconvertingModel(res: FailedConversionResult): Option[Model] =
    showAutoconversionError(res, "model")

  /**
   * MemoSim answers the autoconversion dialog itself: open the best-effort conversion when there is one,
   * otherwise the untouched original, and write what happened to `model-open.log`. The user asked for
   * models to open without hunting for a Cancel button first.
   */
  def showAutoconversionError(res: FailedConversionResult, base: String): Option[Model] = {
    res.errors.foreach { error =>
      error.errors.foreach { e => e.printStackTrace() }
      SilencedDialogs.log("autoconversion",
        s"${error.conversionDescription} / ${error.componentDescription}: " +
          error.errors.map(_.getMessage).mkString("; "))
    }
    // FailedConversionResult is sealed with exactly these two shapes
    val chosen = res match {
      case ConversionWithErrors(_, bestEffort, _) =>
        SilencedDialogs.log("autoconversion", "opened the partially converted model")
        Option(bestEffort)
      case ErroredConversion(original, _) =>
        SilencedDialogs.log("autoconversion", "conversion failed; opened the unconverted model")
        Option(original)
    }
    chosen
  }

  @throws(classOf[IllegalStateException])
  def invalidModel(uri: URI): Unit = {
    notifyUserNotValidFile(uri)
  }

  def invalidModelVersion(uri: URI, version: String): Unit = {
    notifyUserNotValidFile(uri)
  }

  def shouldOpenModelOfDifferingArity(arity: Int, version: String): Boolean = {
    try {
      if (arity == 3)
        checkWithUserBeforeOpening3DModelin2D(version)
      else
        checkWithUserBeforeOpening2DModelin3D()
      true
    } catch {
      case ex: UserCancelException => false
    }
  }

  def shouldOpenModelOfUnknownVersion(version: String): Boolean = {
    try {
      checkWithUserBeforeOpeningModelFromFutureVersion(version);
      true
    } catch {
      case ex: UserCancelException => false
    }
  }

  def shouldOpenModelOfLegacyVersion(version: String): Boolean = {
    showVersionWarningAndGetResponse(version)
  }

  @throws(classOf[UserCancelException])
  def checkWithUserBeforeOpeningModelFromFutureVersion(version: String): Unit =
    SilencedDialogs.log("version", s"model was created in $version (this is ${Version.version}); opening it")

  @throws(classOf[UserCancelException])
  def checkWithUserBeforeOpening3DModelin2D(version: String): Unit =
    SilencedDialogs.log("3d", s"3D model $version opened in the 2D editor")

  @throws(classOf[UserCancelException])
  def checkWithUserBeforeOpening2DModelin3D(): Unit =
    SilencedDialogs.log("3d", "2D model opened in the 3D editor")

  @throws(classOf[UserCancelException])
  def notifyUserNotValidFile(uri: URI): Unit = {
    val warningText = Try(Paths.get(uri))
      .toOption
      .map(path => I18N.gui.getN("file.open.error.invalidmodel.withPath", path.toString))
      .getOrElse(I18N.gui.get("file.open.error.invalidmodel"))
    SilencedDialogs.log("invalid-model", warningText)
    throw new UserCancelException()
  }

  /** MemoSim: no "older model" dialog, no detour to a browser — open it and record why it was converted. */
  def showVersionWarningAndGetResponse(version: String): Boolean = {
    SilencedDialogs.log("version", s"older model from $version opened in ${Version.version}")
    true
  }

  def chooseFilePath(modelType: org.nlogo.api.ModelType): Option[java.net.URI] = {
    val userPath = FileDialog.showFiles(
      owner, I18N.gui.get("menu.file.saveAs"), AWTFileDialog.SAVE,
      guessFileName, List[String](ModelReader.modelSuffix))
    val extensionPath = FileIO.ensureExtension(userPath, ModelReader.modelSuffix)
    val path = Paths.get(extensionPath)
    if (!path.toFile.exists || userPath == extensionPath) {
      Some(path.toUri)
    } else {
      FileDialog.confirmFileOverwrite(owner, extensionPath).map((_) => path.toUri)
    }
  }

  /**
   * makes a guess as to what the user would like to save this model as.
   * This is the model name if there is one, "Untitled.nlogox(3d)" otherwise.
   */
  private def guessFileName: String =
    FileIO.ensureExtension(modelTracker.modelNameForDisplay, ModelReader.modelSuffix)

  def shouldSaveModelOfDifferingVersion(version: String): Boolean = {
    val save = Version.compatibleVersion(version) || {
      SilencedDialogs.log("save", s"overwriting a $version model with ${Version.version} text")
      true
    }
    save
  }

  def warnInvalidFileFormat(format: String): Unit =
    SilencedDialogs.log("save", s"the selected format ($format) cannot hold every part of this model")
}

class AutoConversionErrorDialog(owner: Component, keyContext: String) extends MessageDialog(owner, I18N.gui.get("common.buttons.cancel")) {
  setModalityType(Dialog.ModalityType.DOCUMENT_MODAL)

  var modelToOpen = Option.empty[Model]

  class ConversionAction(name: String) extends AbstractAction(name) {
    val ModelKey = "ConversionModel"
    def putModel(model: Model): Unit = putValue(ModelKey, model)
    def actionPerformed(e: ActionEvent): Unit = {
      AutoConversionErrorDialog.this.modelToOpen =
        Option(getValue(ModelKey).asInstanceOf[Model])
      setVisible(false)
    }
  }

  lazy val bestEffortAction = new ConversionAction(I18N.gui.get(s"file.open.warn.autoconversion.$keyContext.bestEffort"))
  lazy val originalAction = new ConversionAction(I18N.gui.get(s"file.open.warn.autoconversion.$keyContext.original"))

  override def makeButtons(): Seq[JComponent] = {
    super.makeButtons() ++ Seq(new Button(bestEffortAction), new Button(originalAction))
  }

  def errorMessage(failure: FailedConversionResult): String =
    I18N.gui.get(s"file.open.warn.autoconversion.$keyContext.error") +
      failure.errors.map(decorateError(_)).mkString("\n\n", "\n", "")

  private def decorateError(error: ConversionError): String = {
    val errorMessages = error.errors.map(e => s"- ${e.getMessage}").mkString("\n", "\n", "")
    I18N.gui.getN(s"file.open.warn.autoconversion.$keyContext.detail",
      error.conversionDescription, error.componentDescription, errorMessages)
  }

  def doShow(failure: FailedConversionResult): Unit = {
    modelToOpen = None
    failure match {
      case ErroredConversion(original, _) =>
        bestEffortAction.setEnabled(false)
        originalAction.putModel(original)
      case ConversionWithErrors(original, bestEffort, _) =>
        bestEffortAction.setEnabled(true)
        originalAction.putModel(original)
        bestEffortAction.putModel(bestEffort)
    }
    doShow(I18N.gui.get(s"file.open.warn.autoconversion.$keyContext.title"), errorMessage(failure), 5, 50)
  }
}
