import { describe, it, expect } from "vitest";
import { looksUnfinished } from "../../src/client/agent/loop";

describe("a reply without tool calls", () => {
  it("never ends the turn when nothing was said", () => {
    expect(looksUnfinished("", "")).toBe(true);
    expect(looksUnfinished("   ", "I will add a plot next")).toBe(true);
  });

  it("continues when the reasoning announces work", () => {
    expect(looksUnfinished("Here is what I will do.", "Now I will add the gis:load-dataset call")).toBe(true);
    expect(looksUnfinished("Let me create the sliders.", "")).toBe(true);
    expect(looksUnfinished("سپس نمودار را اضافه می‌کنم.", "")).toBe(true);
  });

  it("lets the outer verification handle a changed-but-untested model", () => {
    // verify()/repair in runTurn covers this case; the reply itself is not treated as unfinished
    expect(looksUnfinished("The model is updated.", "")).toBe(false);
  });

  it("accepts a finished answer", () => {
    expect(looksUnfinished("The model compiles and runs; all set.", "")).toBe(false);
    expect(looksUnfinished("Done. The plot shows infected over time.", "")).toBe(false);
  });
});
