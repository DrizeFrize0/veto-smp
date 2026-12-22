import { describe, expect, it } from "vitest";
import { rankBlock, rankChange, rankProblems } from "../src/features/staffranks.js";
import type { RoleKey } from "../src/setup/layout.js";

const has = (...k: RoleKey[]) => new Set<RoleKey>(k);
const owner = { isOwner: true, isAdmin: true, isSelf: false };
const admin = { isOwner: false, isAdmin: true, isSelf: false };

describe("rankChange", () => {
  it("a new Helper gets Staff too, and keeps their other roles", () => {
    expect(rankChange(has("member", "linked"), "helper")).toEqual({ add: ["helper", "staff"], remove: [] });
  });
  it("promotion swaps the old rank out", () => {
    expect(rankChange(has("helper", "staff"), "trialMod")).toEqual({ add: ["trialMod"], remove: ["helper"] });
  });
  it("demotion works the same way", () => {
    expect(rankChange(has("srMod", "staff"), "helper")).toEqual({ add: ["helper"], remove: ["srMod"] });
  });
  it("Builder and Developer sit next to a ladder rank", () => {
    expect(rankChange(has("mod", "staff"), "builder")).toEqual({ add: ["builder"], remove: [] });
    expect(rankChange(has("mod", "dev", "staff"), "srMod")).toEqual({ add: ["srMod"], remove: ["mod"] });
  });
  it("a Builder doesn't get Staff, and loses a leftover one", () => {
    expect(rankChange(has(), "builder")).toEqual({ add: ["builder"], remove: [] });
    expect(rankChange(has("staff"), "builder")).toEqual({ add: ["builder"], remove: ["staff"] });
  });
  it("media ranks swap with each other, sit next to a staff rank, and don't get Staff", () => {
    expect(rankChange(has("member"), "jrMedia")).toEqual({ add: ["jrMedia"], remove: [] });
    expect(rankChange(has("jrMedia"), "media")).toEqual({ add: ["media"], remove: ["jrMedia"] });
    expect(rankChange(has("helper", "staff"), "srMedia")).toEqual({ add: ["srMedia"], remove: [] });
    expect(rankChange(has("media", "helper", "staff"), "mod")).toEqual({ add: ["mod"], remove: ["helper"] });
  });
  it("Head Manager is the top of the staff ladder", () => {
    expect(rankChange(has("admin", "staff"), "headManager")).toEqual({ add: ["headManager"], remove: ["admin"] });
  });
  it("remove clears every staff role but nothing else", () => {
    expect(rankChange(has("mod", "builder", "staff", "founder", "member"), null)).toEqual({ add: [], remove: ["mod", "builder", "staff"] });
  });
  it("setting the same rank again repairs a missing Staff role", () => {
    expect(rankChange(has("mod"), "mod")).toEqual({ add: ["staff"], remove: [] });
  });
});

describe("rankBlock", () => {
  it("admins manage up to Sr. Moderator", () => {
    expect(rankBlock(admin, false, has("mod"), "srMod")).toBeNull();
    expect(rankBlock(admin, false, has(), "admin")).toMatch(/Only the owner/);
    expect(rankBlock(admin, false, has(), "dev")).toMatch(/Only the owner/);
    expect(rankBlock(admin, false, has("admin"), null)).toMatch(/Only the owner/);
  });
  it("admins manage the media team, only the owner picks the Head Manager", () => {
    expect(rankBlock(admin, false, has("jrMedia"), "srMedia")).toBeNull();
    expect(rankBlock(admin, false, has(), "headManager")).toMatch(/Only the owner/);
    expect(rankBlock(admin, false, has("headManager"), null)).toMatch(/Only the owner/);
    expect(rankBlock(owner, false, has("admin"), "headManager")).toBeNull();
  });
  it("nobody but the owner changes their own rank", () => {
    expect(rankBlock({ ...admin, isSelf: true }, false, has("mod"), "srMod")).toMatch(/your own/);
  });
  it("the owner can't be demoted, moderators can't use it", () => {
    expect(rankBlock(admin, true, has("owner"), null)).toMatch(/owner/);
    expect(rankBlock({ isOwner: false, isAdmin: false, isSelf: false }, false, has(), "helper")).toBe("Admins only.");
  });
  it("the owner can do the rest", () => {
    expect(rankBlock(owner, false, has("admin"), "mod")).toBeNull();
  });
});

describe("rankProblems", () => {
  it("finds the usual mistakes", () => {
    expect(rankProblems(has("mod", "staff"))).toEqual([]);
    expect(rankProblems(has("builder"))).toEqual([]);
    expect(rankProblems(has("owner", "staff"))).toEqual([]);
    expect(rankProblems(has("mod"))).toEqual(["has a rank but not the Staff role"]);
    expect(rankProblems(has("staff"))).toEqual(["has the Staff role but no rank that needs it"]);
    expect(rankProblems(has("mod", "helper", "staff"))[0]).toMatch(/2 ladder ranks/);
    expect(rankProblems(has("media"))).toEqual([]);
    expect(rankProblems(has("media", "jrMedia"))[0]).toMatch(/2 media ranks/);
  });
});
