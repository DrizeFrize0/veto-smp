# Work state (short handoff)

Updated: 8 Dec 2026, phase 1 done; **direction approved** (plinths, clear weather + light snow, new mansion front + reworked interior, Nice List points, VetoCore display entities). Phase 0 running on the Pi.

**Goal**: rework Veto SMP's in-game experience (Christmas/winter) and make it launch-ready for Fri 1 Jan 2027, 6 PM Amman. Prompt: `FULL_SERVER_REWORK_PROMPT.md` (jado's upload, not in the repo).

**Verified facts**
- main `8b0de49`: VetoCore 0.12.0, bot 0.8.0, pack with PR #30 HUD. PR #31 open, conflicts.
- Pi (`jados-pi`, `/home/jado/vetosmp`, `vetosmp.service`): Purpur 26.3-2661, Java 25, VetoCore **0.11.0**, bot **0.7.2**, old pack, pack server down, pack not required, whitelist off, offline mode, RCON on all interfaces, **no scheduled backups**, RAM full.
- Hub = Mayor's Square at 44,94,919 (world `world`). Region `spawn` -53,84,792 → 141,171,986. All 10 warps saved at spawn (bug).
- 24 NPCs (FancyNpcs), 27 holograms (DecentHolograms), 11 presents, 3 VetoCore hub portals at x130.

**Changed so far**: nothing on the server or world. This branch only adds `docs/agent/`.

**Blockers / needs jado**: MineSkin key; crates plugin jar; RCON read access for Claude on the Pi (runtime TPS/entities/papi checks were refused).

**Next action**: finish P0 (deploy main to the Pi, pack, warps, backups, security), then P0b, P1. See DESIGN.md roadmap.
