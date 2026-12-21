// site/_headers only lets the browser run scripts it lists. This catches a page change that would be blocked live.
import { test } from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { readFileSync, readdirSync } from "node:fs";

const site = new URL("../../site/", import.meta.url);
const read = (f) => readFileSync(new URL(f, site), "utf8");
const line = read("_headers").split("\n").find((l) => l.includes("Content-Security-Policy:"));
const policy = Object.fromEntries(line.split("Content-Security-Policy:")[1].split(";").map((d) => {
  const [name, ...values] = d.trim().split(/\s+/);
  return [name, values];
}));
const pages = readdirSync(site).filter((f) => f.endsWith(".html"));

test("every inline script is allowed by its hash", () => {
  for (const page of pages) {
    for (const [, attrs, code] of read(page).matchAll(/<script\b([^>]*)>([\s\S]*?)<\/script>/g)) {
      if (/\bsrc=/.test(attrs)) continue;
      const hash = `'sha256-${createHash("sha256").update(code).digest("base64")}'`;
      assert.ok(policy["script-src"].includes(hash), `${page}: add ${hash} to script-src in site/_headers (and drop the old one)`);
    }
  }
});

test("no onclick= style handlers: the policy blocks them", () => {
  for (const page of pages) assert.doesNotMatch(read(page), /<[^>]+\son[a-z]+=/i, page);
});

test("scripts, styles and images come from allowed hosts", () => {
  const rules = [[/<script\b[^>]*\bsrc="(https?:\/\/[^/"]+)/g, "script-src"], [/<link\b(?=[^>]*stylesheet)[^>]*href="(https?:\/\/[^/"]+)/g, "style-src"], [/<img\b[^>]*\bsrc="(https?:\/\/[^/"]+)/g, "img-src"]];
  for (const page of pages) {
    for (const [re, name] of rules) {
      for (const [, host] of read(page).matchAll(re)) assert.ok(policy[name].includes(host), `${page}: ${host} is not in ${name}`);
    }
  }
});

test("hosts main.js talks to are allowed", () => {
  const js = read("main.js");
  for (const [, host] of js.matchAll(/fetch\([`"](https:\/\/[^/`"]+)/g)) assert.ok(policy["connect-src"].includes(host), host);
  assert.ok(policy["img-src"].includes("https://mc-heads.net"));
});

test("the page can't be framed and has no wildcard scripts", () => {
  assert.deepEqual(policy["frame-ancestors"], ["'none'"]);
  assert.ok(!policy["script-src"].some((v) => ["*", "https:", "'unsafe-inline'", "'unsafe-eval'"].includes(v)));
});
