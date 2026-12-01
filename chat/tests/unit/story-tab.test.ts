import { describe, expect, it } from "vitest";
import { ModelController } from "@/client/model/controller";
import { createTools } from "@/client/agent/tools";
import { AgentSession } from "@/client/agent/session";
import { parseNlogox } from "@/client/model/parse";
import { serialize } from "@/client/model/serialize";
import type { CompileResult, EngineError, ModelEngine } from "@/client/engine/types";
import { WEB_CAPABILITIES } from "@/client/engine/types";

const STORY = `<article class="ms-story">
  <h1>An epidemic in three acts</h1>
  <p class="ms-lede">Why a slow start still fills the hospital.</p>
  <div class="ms-kpis">
    <div data-ms-monitor='{"label":"Sick","code":"count turtles with [ sick? ]"}'></div>
  </div>
  <div data-ms-chart='{"title":"The curve","ticks":100,"params":["infectiousness"],"series":[{"key":"Sick","code":"count turtles with [ sick? ]"}]}'></div>
</article>`;

/** Engine stub: everything compiles except the reporter passed in `badReporter`. */
function fakeEngine(badReporter?: string) {
  const engine = {
    capabilities: { ...WEB_CAPABILITIES, kind: "desktop" as const, behaviorSpace: true, systemDynamics: true, fileIO: true },
    ready: async () => {},
    loadModel: async (): Promise<CompileResult> => ({ ok: true }),
    runCode: async () => ({ ok: true as const }),
    report: async () => ({ ok: true as const, value: 0 }),
    getCode: async () => "",
    getTicks: async () => 0,
    checkCompiles: async (_kind: "reporter" | "commands", code: string): Promise<EngineError[]> =>
      badReporter && code === badReporter ? [{ message: "Nothing named FOO has been defined." } as EngineError] : [],
    onNotification: () => () => {},
    dispose: () => {},
    exportModel: async () => "",
    runExperiment: async () => ({ ok: true as const, runs: 0, columns: [], rows: [], truncated: false }),
  } satisfies ModelEngine;
  return engine;
}

function setup(opts: { badReporter?: string; code?: string } = {}) {
  const engine = fakeEngine(opts.badReporter);
  const mc = new ModelController(engine);
  const session = new AgentSession();
  session.beginTurn({ text: "write a story about this model", auto: false, mode: "off", spec: mc.spec });
  const tools = createTools(engine, mc, session);
  const tool = (name: string) => tools.find((t) => t.name === name)!;
  return { mc, session, tool };
}

describe("story tab tools", () => {
  it("writes the story into the model", async () => {
    const { mc, tool } = setup();
    const res = (await tool("set_story").run({ html: STORY })) as { ok: boolean };
    expect(res.ok).toBe(true);
    expect(mc.spec.story).toBe(STORY);
    const read = (await tool("get_story").run({})) as { ok: boolean; html: string };
    expect(read.html).toBe(STORY);
  });

  it("refuses a whole HTML document", async () => {
    const { mc, tool } = setup();
    const res = (await tool("set_story").run({ html: "<html><body>hi</body></html>" })) as { ok: boolean; errors: string[] };
    expect(res.ok).toBe(false);
    expect(res.errors.join(" ")).toMatch(/fragment/i);
    expect(mc.spec.story).toBe("");
  });

  it("refuses invalid JSON in a widget spec", async () => {
    const { tool } = setup();
    const broken = `<article class="ms-story"><div data-ms-chart='{"title": "x", }'></div></article>`;
    const res = (await tool("set_story").run({ html: broken })) as { ok: boolean; errors: string[] };
    expect(res.ok).toBe(false);
    expect(res.errors.join(" ")).toMatch(/valid JSON/i);
  });

  it("refuses a series reporter that does not compile", async () => {
    const { tool } = setup({ badReporter: "count turtles with [ foo ]" });
    const story = `<article class="ms-story"><div data-ms-chart='{"series":[{"key":"X","code":"count turtles with [ foo ]"}]}'></div></article>`;
    const res = (await tool("set_story").run({ html: story })) as { ok: boolean; errors: string[] };
    expect(res.ok).toBe(false);
    expect(res.errors.join(" ")).toMatch(/does not compile/i);
  });

  it("refuses a plot command where a reporter belongs", async () => {
    const { tool } = setup();
    const story = `<article class="ms-story"><div data-ms-chart='{"series":[{"key":"X","code":"plot count turtles"}]}'></div></article>`;
    const res = (await tool("set_story").run({ html: story })) as { ok: boolean; errors: string[] };
    expect(res.ok).toBe(false);
    expect(res.errors.join(" ")).toMatch(/reporter/i);
  });
});

describe("story in the model file", () => {
  it("survives serialize then parse", () => {
    const { mc } = setup();
    mc.spec.story = STORY;
    const xml = serialize(mc.spec);
    expect(xml).toContain("<story>");
    const back = parseNlogox(xml);
    expect(back.story.trim()).toBe(STORY.trim());
  });

  it("is omitted when empty, so ordinary models keep their previous files", () => {
    const { mc } = setup();
    expect(mc.spec.story).toBe("");
    expect(serialize(mc.spec)).not.toContain("<story>");
  });
});
