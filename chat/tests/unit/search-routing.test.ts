import { describe, it, expect } from "vitest";
import { isNetlogoSyntaxQuestion } from "../../src/client/agent/tools";

describe("web_search routing", () => {
  it("sends NetLogo syntax, primitive and extension questions to the local reference", () => {
    for (const q of [
      "gis:load-dataset syntax",
      "how do I use the gis extension",
      "nw:weighted-path-to parameters",
      "netlogo matrix extension example",
      "what does the reporter ticks return",
      "csv:to-row command",
      "error: this primitive expects 2 inputs",
    ]) {
      expect(isNetlogoSyntaxQuestion(q), q).toBe(true);
    }
  });

  it("leaves real web questions alone", () => {
    for (const q of [
      "weather in Tehran tomorrow",
      "python pandas merge two frames",
      "how many dialysis patients in Iran",
      "apple silicon jpackage notarization",
    ]) {
      expect(isNetlogoSyntaxQuestion(q), q).toBe(false);
    }
  });
});
