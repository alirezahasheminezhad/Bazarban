// نرخ نهایی سایت (index.html) باید دقیقاً با ربات (fx_rate.py) برابر باشد
import { readFileSync } from "node:fs";
import { execFileSync } from "node:child_process";
import assert from "node:assert/strict";

const html = readFileSync("index.html", "utf8");
const code = html.slice(html.indexOf("/*FXCALC"), html.indexOf("/*/FXCALC*/"));
const { computeRate, fxSettings } = new Function(code + "; return {computeRate, fxSettings};")();
const rows = (...p) => p.map(([s, v]) => ({ s, v }));
const fx = {
  items: [{ id: "usd", sources: rows(["a", 290001], ["a", 1], ["b", 292000]) }, { id: "usdt", sources: rows(["c", 294000], ["d", 296003]) }, { id: "aed", sources: rows(["e", 81500], ["f", 81733]) }],
  btc: { toman: rows(["x", 29400000000], ["y", 29500000001]), usd: rows(["g", 100000], ["h", 100100], ["bad", 120000]) },
};
const cases = [{}, { fx: { aed: false } }, { fx: { btc_in_usd: false, aed_factor: 3.7 } }, { fx: { usd: false } }, { fx: { aed_factor: "x" } },
  { off: ["fx|usd|a", "fx|btc_usd|g", "fx|aed|e"] }, { off: ["fx|usdt|c", "fx|usdt|d"], fx: { aed: false, btc: false } }];
for (const c of cases) {
  const py = JSON.parse(execFileSync("python3", ["-c", "import json,sys,fx_rate; a=json.loads(sys.argv[1]); print(json.dumps(fx_rate.compute(a[0],a[1])))", JSON.stringify([fx, c])], { encoding: "utf8" }));
  const js = computeRate(fx, new Set(c.off || []), fxSettings(c.fx));
  const near = (a, b, path) => {
    if (typeof a === "number") return assert.ok(Math.abs(a - b) < 1e-6, `${JSON.stringify(c)} ${path}: ${a} != ${b}`);
    if (a && typeof a === "object") { assert.deepEqual(Object.keys(a).sort(), Object.keys(b).sort(), path); return Object.keys(a).forEach((k) => near(a[k], b[k], path + "." + k)); }
    assert.equal(a, b, path);
  };
  near(py, js, "result");
}
console.log("ok");
