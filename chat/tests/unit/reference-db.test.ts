import { describe, it, expect } from "vitest";
import { search, lookup, diagnoseReference, referenceDb } from "../../src/lib/reference";

// Skipped when the index has not been built (node scripts/build-reference.mjs): the app says
// "reference is not available" in that case and falls back to the web.
const hasDb = Boolean(referenceDb());

describe.skipIf(!hasDb)("reference db", () => {
  it("has extension docs for gis", () => {
    expect(referenceDb()).toBeTruthy();
    for (const q of ["gis load-dataset", "gis:set-world-envelope", "gis raster"]) {
      const hits = search(q, "extensions", 3);
      console.log(`\nQ: ${q} -> ${hits.length} hits`);
      hits.slice(0, 2).forEach((h) => console.log("   ", h.title?.slice(0, 70), "|", h.kind));
      expect(hits.length).toBeGreaterThan(0);
    }
  }, 30_000);

  it("looks up extension primitives", () => {
    const r = lookup(["gis:load-dataset", "gis:set-world-envelope", "nw:weighted-path-to"]);
    r.forEach((x) => console.log(`  ${x.name}: found=${x.found} ${x.text.slice(0, 80).replace(/\n/g, " ")}`));
    expect(r.filter((x) => x.found).length).toBeGreaterThanOrEqual(2);
  }, 20_000);

  it("diagnoses a gis error from the local docs", () => {
    const t = diagnoseReference("Extension exception: no raster dataset was loaded for GIS:APPLY-RAS",
                                 "gis:apply-raster dataset news");
    console.log("  diagnose:", t.slice(0, 160).replace(/\n/g, " "));
    expect(t.length).toBeGreaterThan(20);
  }, 20_000);
});
