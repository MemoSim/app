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

// ---- the tool itself: local answer once, web on the retry -------------------------------------------------------
import { afterEach, vi } from "vitest";
import { createTools } from "../../src/client/agent/tools";
import { ModelController } from "../../src/client/model/controller";
import { AgentSession } from "../../src/client/agent/session";
import { WEB_CAPABILITIES, type ModelEngine } from "../../src/client/engine/types";

afterEach(() => vi.unstubAllGlobals());

const fakeEngine = {
  capabilities: { ...WEB_CAPABILITIES },
  ready: async () => {},
  loadModel: async () => ({ ok: true as const }),
  runCode: async () => ({ ok: true as const }),
  report: async () => ({ ok: true as const, value: 0 }),
  getCode: async () => "",
  getTicks: async () => 0,
  checkCompiles: async () => [],
  onNotification: () => () => {},
  dispose: () => {},
  exportModel: async () => "",
} satisfies ModelEngine;

describe("web_search and the bundled reference", () => {
  it("answers a NetLogo question locally once, then lets the retry reach the web", async () => {
    const ops: string[] = [];
    vi.stubGlobal("fetch", async (_url: string, init?: { body?: string }) => {
      const body = JSON.parse(init?.body ?? "{}") as { op: string };
      ops.push(body.op);
      if (body.op === "search") return new Response(JSON.stringify({ text: "[1] gis:load-dataset — Syntax ...", count: 1 }), { status: 200 });
      return new Response(JSON.stringify({ results: [{ title: "Web hit", url: "https://docs.netlogo.org/gis", snippet: "s" }], errors: [] }), { status: 200 });
    });

    const mc = new ModelController(fakeEngine);
    const tools = createTools(fakeEngine, mc, new AgentSession());
    const webSearch = tools.find((t) => t.name === "web_search")!;

    const first = (await webSearch.run({ query: "gis:load-dataset projection" })) as { ok: boolean; text: string; hint?: string };
    expect(ops).toEqual(["search"]);
    expect(first.text).toContain("gis:load-dataset");
    expect(first.hint).toMatch(/no web request/i);

    const second = (await webSearch.run({ query: "gis:load-dataset projection" })) as { ok: boolean; results: string[] };
    expect(ops).toEqual(["search", "web"]); // the same question again is a signal the local answer was not enough
    expect(second.results.join(" ")).toContain("docs.netlogo.org");
  }, 20_000);
});
