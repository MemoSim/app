// (C) Uri Wilensky. https://github.com/NetLogo/NetLogo

package org.nlogo.api

import
  org.nlogo.core.{ ExternalResource, Model, Shape, Widget },
    Shape.{ LinkShape, VectorShape }

import
  ModelSections._

private[nlogo] trait ModelSections {
  def title:              Option[String]
  def procedureSource:    String
  def widgets:            Seq[Widget]
  def info:               String
  // MemoSim fork addition: the Story tab HTML document, saved as the model's <story> section.
  def story:              String
  def turtleShapes:       Seq[VectorShape]
  def linkShapes:         Seq[LinkShape]
  def additionalSections: Seq[ModelSaveable]
  def resources:          Seq[ExternalResource]
}

private[nlogo] object ModelSections {
  trait ModelSaveable {
    def updateModel(m: Model): Model
  }
}
