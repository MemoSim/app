import { describe, expect, it } from "vitest";
import { ModelController } from "@/client/model/controller";
import { createTools } from "@/client/agent/tools";
import { AgentSession } from "@/client/agent/session";
import { parseNlogox } from "@/client/model/parse";
import { serialize } from "@/client/model/serialize";
import type { CompileResult, ModelEngine } from "@/client/engine/types";
import { WEB_CAPABILITIES } from "@/client/engine/types";

function fakeEngine() {
  const renamed: string[] = [];
  const engine = {
    capabilities: { ...WEB_CAPABILITIES, kind: "desktop" as const, behaviorSpace: true, systemDynamics: true, fileIO: true },
    ready: async () => {},
    loadModel: async (): Promise<CompileResult> => ({ ok: true }),
    runCode: async () => ({ ok: true as const }),
    report: async () => ({ ok: true as const, value: 0 }),
    getCode: async () => "",
    getTicks: async () => 0,
    checkCompiles: async () => [],
    onNotification: () => () => {},
    dispose: () => {},
    exportModel: async () => "",
    setModelTitle: async (title: string) => {
      renamed.push(title);
      return { ok: true, title };
    },
  } satisfies ModelEngine;
  return { engine, renamed };
}

function setup() {
  const { engine, renamed } = fakeEngine();
  const mc = new ModelController(engine);
  const session = new AgentSession();
  session.beginTurn({ text: "call the model something useful", auto: false, mode: "off", spec: mc.spec });
  const tools = createTools(engine, mc, session);
  return { mc, renamed, tool: (name: string) => tools.find((t) => t.name === name)! };
}

describe("renaming a model", () => {
  it("sets the spec title and tells the app", async () => {
    const { mc, renamed, tool } = setup();
    const res = (await tool("rename_model").run({ title: "  Epidemic   onset  " })) as { ok: boolean; title?: string };
    expect(res.ok).toBe(true);
    expect(mc.spec.title).toBe("Epidemic onset");
    expect(renamed).toEqual(["Epidemic onset"]);
  });

  it("survives serialize then parse, so a chat save keeps the name", () => {
    const { mc } = setup();
    mc.spec.title = "Herding & Fire";
    const back = parseNlogox(serialize(mc.spec));
    expect(back.title).toBe("Herding & Fire");
  });

  it("writes no title attribute when the model has none", () => {
    const { mc } = setup();
    mc.spec.title = "";
    expect(serialize(mc.spec)).not.toMatch(/<model [^>]*title=/);
  });

  it("refuses a blank name", async () => {
    const { tool } = setup();
    const res = (await tool("rename_model").run({ title: "   " })) as { ok: boolean; errors: string[] };
    expect(res.ok).toBe(false);
    expect(res.errors.join(" ")).toMatch(/empty/i);
  });
});

describe("reading the title of an existing model", () => {
  it("parses the <model title> attribute", () => {
    const xml = `<?xml version="1.0"?><model version="NetLogo 7.0.0" title="Wolf Sheep"><code>to setup end</code><widgets></widgets><info></info></model>`;
    expect(parseNlogox(xml).title).toBe("Wolf Sheep");
  });
});
