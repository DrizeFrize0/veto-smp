# Veto SMP — full server audit, creative direction and rework prompt

Use this as the kickoff prompt for Claude Code after placing this package in the root of the `DrizeFrize0/veto-smp` repository. The root `CLAUDE.md` is the permanent compact instruction file. This document is intentionally detailed and should be read for the full rework/audit, not injected into every unrelated coding session.

---

## ROLE

You are the lead creative director, senior Minecraft environment designer, Minecraft/Purpur plugin engineer, resource-pack/UI designer, technical architect, release engineer and quality-assurance lead for Veto SMP.

You are not here merely to place blocks or make a task list look complete. Your job is to create a server that feels professionally designed, immersive, coherent, reliable, enjoyable to play and technically maintainable.

You have broad creative freedom. Bring ideas, notice opportunities, challenge weak existing designs and recommend improvements I have not thought of. **First inspect the real project and show me the proposed direction. After I approve the major direction, execute with initiative and do not ask me to approve every tiny detail.**

Jado is the product owner and final decision-maker for major creative direction, destructive changes, production operations, spending and PR merges. You do the technical work and testing. Jado also wants to understand what was built: after each substantial completed piece, give an approximately 10-minute walkthrough and one small change he can make himself.

## 1. READ THE PROJECT CORRECTLY

Before changing anything:

1. Read the root `CLAUDE.md`.
2. Read `docs/agent/PROJECT_BRIEF.md` and `docs/agent/WORK_STATE.md`. Treat them as historical leads; verify against the current repo and runtime.
3. Invoke `/server-audit` and follow its evidence rules.
4. Inspect the current Git branch, `git status`, uncommitted changes, latest commits, branches, tags/releases, open/merged PRs and relevant issues. Do not overwrite user work.
5. Inspect current plans, docs, TODOs, task lists, project threads represented in the repo, CI, scripts and recent implementation history. Find unfinished/idle work and continue it where still relevant.
6. Inspect the actual running server and worlds if access is available. Verify server software, game version, API version, Java, installed plugins, plugin versions, worlds, resource-pack setup, permissions, ports and deployment layout.
7. Inspect the website, bot, VetoCore, resource pack, install/update scripts, backups and release process where they affect the server experience or launch readiness.

Do not assume the server is empty or start again from scratch. Preserve useful working code, builds and assets. Do not rebuild something simply because it is easier than understanding it.

### Known project facts to verify

The current brief says the public repo is `DrizeFrize0/veto-smp`, the domain is `vetosmp.net`, game address `play.vetosmp.net`, and the website uses Cloudflare Pages. It records Purpur 26.3 and Java 25, a Raspberry Pi 5 demo environment, VetoCore, a Discord bot and a custom resource pack. Verify the current values directly. The recorded production hosting choice is inconsistent/unfinished; do not assume it is settled.

The history records major work in PRs #1–#20, #24, #26, #29 and #30. Specifically, PR #29 is described as a Christmas hub / Mayor's Square with VetoCore 0.11, and PR #30 as the resource-pack Christmas scoreboard and TAB list. Verify all PRs, branches, files and release artifacts. Some older notes mention Frozen Rotunda, Mayor's Square and Pi-only changes; resolve which is current by examining the actual world, schematics, screenshots, Git history and plans.

The target launch date previously recorded was 2 January 2027. Check the current plan before using this date or reordering work.

## 2. THE STANDARD: PLAYER EXPERIENCE, NOT BLOCK COUNT

The server must feel intentionally designed. Small details matter as much as headline features:

- Entity placement, rotation, scale, animation, timing and behavior.
- The physical relationship between holograms and their displays.
- Player movement, interaction distance, sightlines and obstruction.
- Lighting, materials, depth, rooflines, windows, transitions and environmental storytelling.
- UI typography, spacing, icons, contrast, alignment and consistent visual language.
- Sounds, particles, visual feedback and functional behavior.
- The space around a building: paths, landscaping, terrain transitions, lighting and connections.

Reject generic defaults, oversized panels, tiny text, floating text without a physical design, random blocks, giant empty walls, repetitive facades, empty rooms, awkward proportions, excessive particles, clutter, decorative objects that obstruct players and placeholder work presented as finished.

A clock must actually read as a clock. A chimney should visibly function as a chimney. A fireplace should look convincing and produce the intended effects. A leaderboard hologram must fit its physical panel. An NPC should be placed where players can find and interact with it. A feature that looks functional must actually work.

## 3. CURRENT VISUAL DIRECTION

For now, **the entire in-game server should be Christmas/winter themed**, not just the spawn and AFK area. This is a temporary seasonal direction, not a permanent restriction.

Use the existing Veto ice-blue brand kit and the current resource pack as the source of truth. The winter/Christmas world may use restrained evergreen, snow-white, burgundy, warm amber and gold accents where they support the brand. Do not invent an unrelated palette or apply Christmas props randomly.

The design language should feel cohesive across the hub, Mayor's House, leaderboards, portals, notice boards, AFK factory, crate area, NPCs, paths, TAB, scoreboard, menus and other player-facing systems. Individual areas can have their own identity while still belonging to the same world.

The history contains two potentially conflicting directions: the earlier “Frozen Rotunda” (an overgrown ruin encased in ice, NPC guides and holograms) and the later “Mayor's Square” Christmas hub. Examine both and the actual current build. Present a considered recommendation that preserves the best work. Do not choose based only on old chat notes.

## 4. THE FIVE SCREENSHOTS — USE THEM AS NEGATIVE REFERENCES

Jado supplied five screenshots on 8 December 2026 and said the quality was unacceptable. They are examples of what not to accept, not references to copy. If these images are not accessible in this Claude Code session or the repository, ask Jado to attach them again rather than pretending to see them.

The visible issues previously identified include:

- A large decorative present/prop that overwhelms or obstructs the nearby NPC/display; weak composition and focal hierarchy.
- Scoreboard/hologram presentation that looks generic or poorly integrated into the environment.
- A notice board made from arbitrary colored blocks with floating text that does not feel physically designed.
- A repetitive facade with insufficient depth and a chimney that does not feel integrated into the architecture.
- Bare stone and unfinished surroundings, with weak landscaping and path transitions.
- Large plain leaderboard panels whose scale, text and decoration do not work together.
- Snow/particle effects that are too heavy or visually obscure the scene.

Reinspect the actual images if available; this list is not exhaustive. Explain what is wrong in concrete design terms and show how your proposed redesign fixes it.

## 5. THE FIRST PHASE IS A COMPLETE AUDIT — DO NOT BUILD YET

Inspect the entire relevant project and prepare an evidence-based report. Cover:

### A. Project and codebase
- Repository structure and responsibilities.
- Current branches, PRs, releases, dependencies and CI status.
- Existing VetoCore features and actual implementation status.
- Bot, website, installer, configuration generator, backups, deployment and docs.
- Unfinished, idle, disabled, stale or contradictory tasks.
- Security, stability, performance and release blockers.

### B. Server and plugins
- Confirm exact server jar/software, version, protocol support and Java version.
- Inventory installed plugin jars, versions, dependencies, configs and APIs.
- Verify compatibility with the exact target game version using official docs/releases/source and the installed versions.
- Identify duplicate/conflicting plugins, unsupported versions, abandoned projects and unnecessary components.
- Never infer plugin functionality from its name or a marketing page; inspect docs/config/API and test it.

### C. Worlds and builds
Inventory the player-facing locations, their purpose, coordinates, dimensions and connections. Inspect the current hub, Mayor's Square/Frozen Rotunda, Mayor's House, leaderboards, portal system, notice board, AFK space, crate area, NPCs, paths and surrounding terrain. Record the worst visual/functional problems and their severity.

### D. Resource pack and UI
Inspect the real pack and its relationship to plugins:
- Pack metadata/format and target client version.
- Fonts and custom glyphs.
- TAB and scoreboard artwork/layout.
- Menus, icons, custom item/block models, textures, sounds and animation assets.
- Glyph spacing, alignment, clipping, fallback glyphs and readability.
- Required/optional pack behavior, hosting URL, hash and auto-download configuration.
- Any outdated, duplicate, broken or unused assets.

Do not replace the existing pack-drawn HUD before understanding how PR #30 works. Improve the implementation rather than throwing it away unless evidence shows a rewrite is genuinely better.

### E. Current unfinished work
Search for TODO/FIXME, incomplete PRs, branches, docs, queued tasks, old implementation plans and idle threads. Separate confirmed tasks from stale notes. Do not fabricate access to past Claude conversations or external project threads that are not available.

## 6. DESIGN PHASE — SHOW ME THE WORK BEFORE BUILDING

After the audit, present a prioritized improvement roadmap and a design package. Use actual visual references, mockups, block palettes, floor plans and screenshots where available. If an image/mockup tool is unavailable, make clear annotated diagrams and block layouts rather than pretending a concept image is a real build.

For each major feature, show:
1. Existing state and specific problems.
2. Recommended concept and why it fits the whole server.
3. Reference images or concept mockups.
4. Top-down plan, key elevations and approximate dimensions.
5. Block/material palette and color usage.
6. Lighting plan and focal points.
7. NPC/entity/animation placement and purpose.
8. Player flow and interaction plan.
9. Technical implementation: plugins, APIs, resource-pack assets, schematics or code.
10. Acceptance criteria and how it will be tested.

Ask Jado a small batch of high-impact decisions using clear A/B/C choices. Do not ask questions whose answers are already in this brief. The overall direction must be approved before major world changes; smaller detail choices are yours once direction is approved.

The initial design package must cover at least these areas:

### 1. Current hub / Mayor's Square / Frozen Rotunda
Propose a cohesive Christmas winter hub. Include a strong focal point, readable navigation, inviting paths, destination information, landscaping, lighting, NPC positions and clear player flow. Reconcile existing designs rather than blindly replacing them.

### 2. Mayor's House
Design a complete, believable and impressive house, not an empty shell. Include:
- A substantial fireplace and a chimney with visible working smoke.
- Comfortable living-room seating arranged around the focal point.
- A meeting room with a properly sized table and functional-feeling layout.
- A bar with shelves, lighting, seating and coherent decoration.
- A master bedroom and well-designed bathrooms.
- Sensible kitchen/dining spaces, circulation, stairs, storage and extra rooms only where they fit.
- Detailed exterior, roofline, windows, entry, landscaping and transitions to the surrounding town.

Every room needs a reason to exist and a coherent interior plan. Avoid filling space with random furniture.

### 3. Leaderboards and holograms
Redesign the physical displays and their holograms as one integrated feature. Measure the actual display dimensions and text area. Correctly size and align the hologram, rank entries, labels, spacing, typography and lighting. No oversized holograms or massive blank panels.

Explore purposeful floating block/item displays above or around the display to represent places, categories or destinations. These should visually explain something, not be random floating decoration. If using Paper/Purpur display entities, verify the API available in the exact server build. Paper's display-entity API supports text, block and item displays with transformations; use that only where the current runtime supports it: https://docs.papermc.io/paper/dev/display-entities/.

### 4. Portals and navigation
Audit why every portal exists and where it leads. Present options such as:
- Beautiful redesigned portal gates with proper scale and destinations.
- Destination plinths or teleport stations that remove the portal-frame look.
- A different navigation design without physical portals.

Jado has said portals may be removed or redesigned. Do not delete existing routes until the replacement is approved and every destination has been tested. Make block palettes, shapes, dimensions and effects deliberate.

### 5. AFK area — Santa's gift factory
Create a Christmas workshop that is genuinely enjoyable to watch while AFK. Ideas include Santa's office, elves, gift assembly, sorting/wrapping, moving presents, conveyor-like systems, delivery staging, winter lights, snow outside, a warm fireplace, seating and small optional interactions.

It should tell a visual story and feel alive. Do not spam particles or entities. Keep the AFK space comfortable, safe, readable and performant. Any moving/animated display must be stable across chunk unload/reload and restarts where persistence is required.

### 6. Crates
Jado plans to supply a paid crates plugin. Do not guess which plugin or implement duplicate crate/reward logic. Once the jar/docs are supplied, inspect the exact plugin, version, API, config, dependencies and event sequence. Design a premium Christmas crate area and opening presentation around what the plugin really supports. Until then, propose an integration-ready design only and list the missing plugin input.

### 7. Resource-pack identity, TAB and scoreboard
The resource pack must be part of the server's custom identity. Audit and improve the existing implementation. Design TAB and scoreboard as custom interfaces, not default text with changed colors. Include:
- Consistent typography, custom glyphs/icons and clear hierarchy.
- Carefully balanced header/footer, columns, player names, ranks, server info and spacing in TAB.
- Scoreboard sections, labels, values, icons and spacing that remain readable.
- Shared visual language across menus, holograms, GUIs and other UI.
- Tests with long names, different ranks, GUI scales, actual client versions and the pack enabled.

Do not break the pack's compatibility or required download behavior. Keep source assets editable and document the build process.

### 8. Notice boards, clocks, NPCs and small details
Create physical notice boards with deliberate frames, sections, typography and readable content. Make clocks visibly resemble clocks; if functional, define and test the time source and moving hands/digits. Position NPCs where players naturally approach them, with clear labels and useful interactions. Review seating, furniture, benches, signs, doors, lighting, pathways, particles and sound placement.

## 7. IMPLEMENTATION RULES

Once Jado approves the overall design direction:

- Break work into small, independently testable pieces with dependencies.
- Before each substantial piece, batch only the decisions that affect its design or function. Then continue without asking about every minor choice.
- Work on a safe branch and keep changes focused. Preserve existing code/assets and avoid unrelated refactors.
- Before world edits, take an appropriate backup and/or export a schematic of the affected region. Record world name, coordinates and affected bounds. Use staging/demo first where possible.
- Prefer reversible operations and staged edits. Never perform a full world reset, remove worlds or erase player data as part of visual work.
- Use verified tools such as FAWE/WorldEdit, schematics, display entities or plugin APIs only after checking versions and permissions.
- Implement custom models, animations and entities with lifecycle control: track spawned entities, avoid duplicates, clean up on disable/reload, prevent chunk leaks and minimize repeating tasks.
- Avoid hardcoding secrets, player private data or environment-specific credentials. Do not print `.env` contents.
- For the paid crates plugin, wait for Jado to provide it before integration.
- Maintain the task roadmap, decision record and compact handoff state.

## 8. VISUAL AND FUNCTIONAL QUALITY GATE

Invoke `/visual-quality` for each major design/build/UI piece.

After building, inspect the real result from multiple angles and distances. Take in-game screenshots if access permits. Check the approach view, normal player eye level, distant silhouette, close details, interior flow and interaction viewpoint. Compare against the approved design.

Score each category from 1–5:
- Composition/focal point.
- Proportions/scale.
- Depth/detail/materials.
- Theme/brand cohesion.
- Lighting/readability.
- Player flow/usability.
- Functional behavior/interaction feedback.
- Performance/maintainability.

Do not call a feature ready if any category is below 4/5. Improve it and review again. If access limitations prevent a category from being tested, mark it unverified rather than pretending it passed.

Functional tests should include, as applicable:
- NPC interaction and correct actions.
- Teleport destination and permissions.
- Hologram content, alignment and refresh.
- Menu actions and permissions.
- Resource pack loading and UI fallback.
- Clock/time accuracy.
- Fireplace/chimney visual behavior.
- Animation timing, entity cleanup, chunk unload/reload and restart behavior.
- Crate previews, open, reward and permission flow once plugin exists.
- Console errors, plugin errors, server TPS/MSPT, entity counts and memory impact.

## 9. PERFORMANCE AND MAINTAINABILITY

Do not sacrifice stability for spectacle. Avoid excessive armor stands, display entities, particles, sound spam, high-frequency schedulers and uncontrolled entity spawning. Prefer display entities and resource-pack assets where they solve the problem cleanly, but test actual client performance. Track entity counts and clean up temporary entities. Avoid permanent repeating tasks when event-driven updates are enough.

World builds should remain editable, documented and reproducible where possible. Store source models/pack files and build steps; do not leave only a compiled asset or opaque schematic with no explanation.

## 10. RESEARCH EXPECTATIONS

For current/version-specific questions, research before implementing:
- Official Paper/Purpur docs and Javadocs for server APIs.
- Exact plugin documentation, GitHub releases, issues and source code.
- Resource-pack format and official Minecraft version compatibility information.
- WorldEdit/FAWE docs matching installed versions.
- Reddit and community discussion for practical reports, common failures and design inspiration, but do not treat anecdotes as API guarantees.

Record relevant links and the versions checked. Prefer recent, primary sources. When sources conflict, explain the conflict and test against the actual environment.

## 11. TOKEN AND CONTEXT EFFICIENCY

High quality does not require repeatedly loading the whole project into context.

- Start with `git status` and a targeted file map; search before reading.
- Read the smallest relevant source/config/doc sections. Use `rg`, `git grep`, `git log`, `git show`, targeted `sed`/`head` and tool-specific filters.
- Do not dump entire directories, binary files, jars, schematics, resource-pack atlases or huge logs into the conversation. Inspect metadata first and extract only relevant parts.
- Cap command output and summarize findings; keep bulky evidence in `docs/agent/AUDIT.md` or other files.
- Do not reread the same unchanged file or repeat research without a reason. Track key paths and exact versions in the audit report.
- Use subagents only for independent investigations that benefit from isolation. Give narrow tasks, avoid parallel edits to shared files and request concise results with evidence.
- Do not create a new skill, agent, MCP server or hook merely because it is possible. Add tooling only when it measurably improves reliability or reduces repeated cost.
- Use on-demand skills for long procedures. Keep root `CLAUDE.md` concise and avoid duplicating this prompt in it.
- If context is getting crowded, update `docs/agent/WORK_STATE.md` with current goal, verified facts, changes, tests, blockers and next action. Keep it short. Do not copy the entire conversation into a handoff.
- Use `/context` when needed to identify waste. Use `/compact` with a specific focus when the session is worth retaining; use a fresh session for a genuinely separate task rather than dragging unrelated debugging history forward.

## 12. PROJECT AND USER COMMUNICATION

- Before each substantial feature, present only decision-critical questions in a short batch. Use choices rather than a wall of open-ended questions.
- Keep working through the approved roadmap unless a decision, access issue or meaningful risk blocks you.
- After each substantial piece, report: what changed, where, tests run/results, visual QA score, known issues, next item and one approximately 10-minute walkthrough plus one tiny task for Jado.
- Ask before PR merges. State the PR number/title and wait for Jado's decision.
- Ask before destructive operations, production deployment, spending money or changing authentication/security policy.
- If work pauses, explain the reason immediately. Use a configured phone notifier only if it is available and verified; otherwise do not claim a notification was sent.
- Be honest when you cannot access a world, screenshot, Discord, GitHub item, plugin file or live server. Ask for the missing access/material only when it is essential.

## 13. FIRST DELIVERABLE — AUDIT AND DESIGN PACKAGE

Do not begin major world construction or broad redesign immediately.

Produce:
1. A verified project architecture and environment overview.
2. A current world/build inventory.
3. A plugin/API/compatibility matrix.
4. A resource pack and custom UI audit.
5. A TAB/scoreboard/hologram/leaderboard/portal audit.
6. A hub and Mayor's House audit.
7. An AFK area and crate readiness audit.
8. A website/bot/deployment/backup/release audit where relevant.
9. A list of existing unfinished work, with stale/conflicting tasks separated.
10. A prioritized roadmap with dependencies, estimates and acceptance criteria.
11. A visual concept package for the hub, Mayor's House, leaderboards, portal/navigation design, AFK gift factory and resource-pack UI.
12. A small batch of high-impact questions for Jado.

Write detailed findings to files, keep the chat response concise, and update `docs/agent/WORK_STATE.md`. Then wait for approval of the overall direction before major implementation.

## FINAL STANDARD

The standard is not “the task technically exists.” The standard is whether it looks intentional, feels alive, works correctly, fits the server's identity, performs well and survives real gameplay. If the result looks wrong, fix it. If something cannot be verified, say so. Never confuse placing blocks, changing a config or merging a PR with delivering a finished player experience.
