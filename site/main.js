(() => {
  const cfg = window.VETO || {};
  const $ = (sel, root = document) => root.querySelector(sel);
  const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];
  const fmt = (n) => (typeof n === "number" ? n.toLocaleString("en-GB") : "–");

  /** Makes an element. Text is always set with textContent, so nothing from the server can inject HTML. */
  function el(tag, props = {}, ...kids) {
    const node = document.createElement(tag);
    for (const [k, v] of Object.entries(props)) {
      if (v === undefined || v === null || v === false) continue;
      if (k === "class") node.className = v;
      else if (k === "text") node.textContent = v;
      else if (k === "style") node.style.cssText = v;
      else node.setAttribute(k, v);
    }
    for (const kid of kids.flat()) if (kid !== null && kid !== undefined && kid !== false) node.append(kid);
    return node;
  }

  /** replaceChildren that skips empty slots (null would otherwise show up as the text "null"). */
  const fill = (node, ...kids) => node.replaceChildren(...kids.flat().filter((k) => k !== null && k !== undefined && k !== false));

  // ---- Links and address (from config.js) ----------------------------------

  $$("[data-discord]").forEach((a) => {
    a.href = cfg.discordUrl;
    a.target = "_blank";
    a.rel = "noopener";
  });
  $$("[data-ip]").forEach((node) => (node.textContent = cfg.serverAddress));

  const ipButton = $("[data-copy-ip]");
  const hint = $("[data-ip-hint]");
  ipButton?.addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText(cfg.serverAddress);
      ipButton.textContent = "Copied!";
      hint.textContent = "Paste it in Multiplayer → Add Server";
    } catch {
      hint.textContent = "Select the address and copy it";
    }
    setTimeout(() => {
      ipButton.textContent = "Copy IP";
      hint.innerHTML = "&nbsp;";
    }, 2500);
  });

  // ---- Countdowns: launch, and anything with data-ends="<ms>" ---------------

  const launch = new Date(cfg.launchAt).getTime();
  const box = $("[data-countdown]");
  const note = $("[data-launch-note]");
  const pad = (n) => String(n).padStart(2, "0");
  function left(ms) {
    const s = Math.max(0, Math.floor(ms / 1000));
    return { d: Math.floor(s / 86400), h: Math.floor((s % 86400) / 3600), m: Math.floor((s % 3600) / 60), s: s % 60 };
  }
  function tick() {
    const now = Date.now();
    if (box && !Number.isNaN(launch)) {
      if (launch - now <= 0) {
        box.hidden = true;
        if (note) note.textContent = "Season 1 is live. Hop on!";
      } else {
        const t = left(launch - now);
        $("[data-d]", box).textContent = t.d;
        $("[data-h]", box).textContent = pad(t.h);
        $("[data-m]", box).textContent = pad(t.m);
        $("[data-s]", box).textContent = pad(t.s);
      }
    }
    $$("[data-ends]").forEach((node) => {
      const t = left(Number(node.dataset.ends) - now);
      node.textContent = t.d > 0 ? `${t.d}d ${t.h}h left` : t.h > 0 ? `${t.h}h ${t.m}m left` : `${t.m}m ${pad(t.s)}s left`;
    });
  }
  tick();
  setInterval(tick, 1000);

  // ---- Christmas --------------------------------------------------------------

  const today = new Date();
  const festive = cfg.christmas === true
    || (cfg.christmas === "auto" && (today.getMonth() === 11 || (today.getMonth() === 0 && today.getDate() <= 6)));
  if (festive) {
    document.documentElement.classList.add("xmas");
    const calm = matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (!calm) startSnow();
  }

  function startSnow() {
    const canvas = el("canvas", { class: "snow", "aria-hidden": "true" });
    document.body.append(canvas);
    const ctx = canvas.getContext("2d");
    let w = 0, h = 0, flakes = [];
    const resize = () => {
      const dpr = Math.min(devicePixelRatio || 1, 2);
      w = innerWidth; h = innerHeight;
      canvas.width = w * dpr; canvas.height = h * dpr;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      const count = Math.round(Math.min(90, (w * h) / 16000));
      flakes = Array.from({ length: count }, () => ({
        x: Math.random() * w, y: Math.random() * h,
        r: 1 + Math.random() * 2.6, v: 0.3 + Math.random() * 0.9, drift: Math.random() * Math.PI * 2,
        square: Math.random() < 0.35, // a few blocky, Minecraft-style flakes
      }));
    };
    resize();
    addEventListener("resize", resize);
    let running = true;
    document.addEventListener("visibilitychange", () => {
      running = !document.hidden;
      if (running) requestAnimationFrame(frame);
    });
    function frame() {
      if (!running) return;
      ctx.clearRect(0, 0, w, h);
      ctx.fillStyle = "rgba(255,255,255,.95)";
      ctx.strokeStyle = "rgba(79,163,217,.45)";
      for (const f of flakes) {
        f.y += f.v; f.drift += 0.01; f.x += Math.sin(f.drift) * 0.4;
        if (f.y > h + 5) { f.y = -5; f.x = Math.random() * w; }
        if (f.square) { ctx.fillRect(f.x, f.y, f.r * 1.6, f.r * 1.6); ctx.strokeRect(f.x, f.y, f.r * 1.6, f.r * 1.6); }
        else { ctx.beginPath(); ctx.arc(f.x, f.y, f.r, 0, Math.PI * 2); ctx.fill(); ctx.stroke(); }
      }
      requestAnimationFrame(frame);
    }
    requestAnimationFrame(frame);
  }

  // ---- Live data ------------------------------------------------------------------
  // 1. /api/live (Cloudflare function): what the bot last sent + Discord member count.
  // 2. If the bot's server info is old or missing, ask mcsrvstat.us (public ping) instead.

  const FRESH_MS = 20 * 60_000;

  async function getLive() {
    if (!cfg.liveUrl || location.protocol === "file:") return null;
    try {
      const res = await fetch(cfg.liveUrl, { cache: "no-store" });
      return res.ok ? await res.json() : null;
    } catch {
      return null;
    }
  }

  async function pingServer() {
    if (!cfg.serverAddress) return null;
    try {
      const res = await fetch(`https://api.mcsrvstat.us/3/${encodeURIComponent(cfg.serverAddress)}`);
      const data = await res.json();
      return { online: !!data.online, players: data.players?.online ?? 0, max: data.players?.max };
    } catch {
      return null;
    }
  }

  async function refresh() {
    const live = (await getLive()) || {};
    const fresh = live.updatedAt && Date.now() - live.updatedAt < FRESH_MS;
    const server = fresh && live.server ? live.server : await pingServer();
    showServer(server);
    showDiscord(live.discord);
    showMayorTile(fresh ? live.town : undefined);
    showRulesPreview(fresh ? live.town : undefined);
    showTop(fresh ? live.top : undefined);
    if ($("[data-town]")) renderTownHall(fresh ? live : {});
  }
  refresh();
  setInterval(refresh, 60_000);

  function showServer(s) {
    $$("[data-status]").forEach((node) => {
      if (!s) { node.hidden = true; return; }
      node.hidden = false;
      node.classList.toggle("up", !!s.online);
      node.classList.toggle("down", !s.online);
      node.lastChild.textContent = s.online
        ? ` Online · ${fmt(s.players ?? 0)}${s.max ? `/${fmt(s.max)}` : ""} playing`
        : " Offline right now";
    });
    $$("[data-players]").forEach((node) => (node.textContent = s?.online ? fmt(s.players ?? 0) : s ? "Offline" : "–"));
  }

  function showDiscord(d) {
    $$("[data-discord-members]").forEach((node) => (node.textContent = d?.members ? fmt(d.members) : "Join"));
    $$("[data-discord-online]").forEach((node) => (node.textContent = d?.online ? `${fmt(d.online)} online now` : "Chat, events, votes"));
    $$("[data-discord-count]").forEach((node) => {
      node.hidden = !d?.members;
      if (d?.members) node.textContent = fmt(d.members);
    });
  }

  function showMayorTile(town) {
    const name = town?.mayor?.name;
    $$("[data-mayor-name]").forEach((node) => (node.textContent = name || "Up for grabs"));
    $$("[data-mayor-sub]").forEach((node) => {
      const phase = town?.election?.phase;
      node.textContent = phase && phase !== "none" ? `Election: ${PHASES[phase] ?? phase}` : name ? `${vetoText(town.mayor)}` : "First election at launch";
    });
  }

  const PHASES = { signatures: "signatures + campaigning", campaign: "signatures + campaigning", voting: "voting open" };
  const vetoText = (m) => (typeof m?.vetoesLeft === "number" ? `${m.vetoesLeft} of ${m.vetoesMax ?? 2} vetoes left` : "Mayor this month");

  function ruleItem(r) {
    const status = { active: "In force", vetoed: "Vetoed", upcoming: "Coming up", voting: "On the ballot" }[r.status] ?? "";
    return el("li", { class: `rule ${r.status} ${r.kind ?? ""}` },
      el("span", { class: "rule-tag", text: status }),
      el("b", { text: r.name }),
      r.description ? el("span", { class: "rule-desc", text: r.description }) : null,
      typeof r.votes === "number" && r.status === "voting" ? el("span", { class: "rule-votes", text: `${fmt(r.votes)} votes` }) : null,
    );
  }

  function showRulesPreview(town) {
    const list = $("[data-rules-preview]");
    if (!list || !town?.rules?.length) return;
    fill(list, ...town.rules.filter((r) => r.status !== "upcoming").slice(0, 4).map(ruleItem));
    $("[data-rules-example]")?.setAttribute("hidden", "");
  }

  const STAT_LABEL = { playtime: "Most hours played", kills: "Most mob kills", money: "Richest" };
  const statValue = (stat, v) => (stat === "playtime" ? `${fmt(Math.round(v / 3600))}h` : fmt(v));
  function showTop(top) {
    const wrap = $("[data-top]");
    if (!wrap) return;
    const boards = Object.entries(top || {}).filter(([, rows]) => rows?.length);
    wrap.closest("section").hidden = boards.length === 0;
    fill(wrap, ...boards.map(([stat, rows]) =>
      el("article", { class: "card board" },
        el("h3", { text: STAT_LABEL[stat] ?? stat }),
        el("ol", {}, rows.map((r) => el("li", {},
          el("img", { src: `https://mc-heads.net/avatar/${encodeURIComponent(r.name)}/32`, alt: "", width: 24, height: 24, loading: "lazy" }),
          el("span", { text: r.name }),
          el("b", { text: statValue(stat, r.value) }),
        ))),
      )));
  }

  // ---- Town Hall page (town.html) -------------------------------------------------------

  function renderTownHall(live) {
    const town = live.town;
    const root = $("[data-town]");
    root.classList.toggle("has-data", !!town);
    $("[data-town-empty]").hidden = !!town;
    if (!town) return;

    // Mayor
    const m = town.mayor;
    const mayorBox = $("[data-town-mayor]");
    mayorBox.hidden = false;
    if (m) {
      const max = m.vetoesMax ?? 2;
      const leftV = m.vetoesLeft ?? max;
      fill(mayorBox, 
        el("img", { class: "mayor-head", src: `https://mc-heads.net/avatar/${encodeURIComponent(m.name)}/96`, alt: "", width: 72, height: 72 }),
        el("div", {},
          el("p", { class: "eyebrow", text: town.month ? `Mayor · ${monthName(town.month)}` : "Mayor" }),
          el("h2", { class: "mayor-name", text: m.name }),
          el("div", { class: "vetoes", "aria-label": `${leftV} of ${max} vetoes left` },
            Array.from({ length: max }, (_, i) => el("span", { class: i < leftV ? "veto left" : "veto used", title: i < leftV ? "Veto ready" : "Veto used" })),
            el("span", { class: "veto-text", text: `${leftV} of ${max} vetoes left` }),
          ),
        ),
      );
    } else {
      fill(mayorBox, el("div", {},
        el("p", { class: "eyebrow", text: "Mayor" }),
        el("h2", { class: "mayor-name", text: "No mayor yet" }),
        el("p", { class: "muted", text: "Anyone can run. Get 5 signatures in game to get on the ballot." })));
    }

    // Election
    const e = town.election;
    const elBox = $("[data-town-election]");
    const order = ["signatures", "voting"];
    const phase = e?.phase === "campaign" ? "signatures" : e?.phase ?? "none";
    const needed = e?.signaturesNeeded ?? 5;
    elBox.hidden = false;
    const cands = [...(e?.candidates ?? [])].sort((a, b) => (b.votes ?? 0) - (a.votes ?? 0) || (b.signatures ?? 0) - (a.signatures ?? 0));
    const total = cands.reduce((n, c) => n + (c.votes ?? 0), 0);
    fill(elBox, 
      el("h2", { text: "Election" }),
      el("ol", { class: "phases" }, order.map((p, i) => el("li", {
        class: p === phase ? "now" : order.indexOf(phase) > i ? "done" : "",
        text: { signatures: "1. Signatures + campaign", voting: "2. Vote" }[p],
      }))),
      phase === "none"
        ? el("p", { class: "muted", text: "No election running. The next one opens at the end of the month." })
        : el("p", { class: "muted" }, el("b", { text: `Now: ${PHASES[phase]}. ` }), e.endsAt ? el("span", { "data-ends": e.endsAt }) : null),
      cands.length
        ? el("ul", { class: "candidates" }, cands.map((c) => el("li", {},
            el("img", { src: `https://mc-heads.net/avatar/${encodeURIComponent(c.name)}/40`, alt: "", width: 32, height: 32, loading: "lazy" }),
            el("div", {},
              el("b", { text: c.name }),
              c.slogan ? el("span", { class: "slogan", text: `“${c.slogan}”` }) : null,
              phase === "voting"
                ? el("span", { class: "bar" }, el("i", { style: `width:${total ? Math.round(((c.votes ?? 0) / total) * 100) : 0}%` }))
                : null,
            ),
            el("span", { class: "count", text: phase === "voting" ? `${fmt(c.votes ?? 0)} votes` : `${fmt(c.signatures ?? 0)}/${fmt(needed)} signatures` }),
          )))
        : phase !== "none" ? el("p", { class: "muted", text: "No candidates yet. Be the first." }) : null,
    );
    tick();

    // Recall
    const r = town.recall;
    const recallBox = $("[data-town-recall]");
    recallBox.hidden = !r?.active;
    if (r?.active) {
      const pct = r.needed ? Math.min(100, Math.round(((r.signatures ?? 0) / r.needed) * 100)) : 0;
      fill(recallBox, 
        el("h2", { text: "⚠ Recall in progress" }),
        el("p", { text: r.phase === "voting"
          ? `Enough players signed. The server is voting on removing the mayor.${typeof r.yes === "number" ? ` Remove: ${fmt(r.yes)} · Keep: ${fmt(r.no ?? 0)}.` : ""}`
          : `Players are signing a petition to remove the mayor: ${fmt(r.signatures ?? 0)} of ${fmt(r.needed ?? 0)} signatures.` }),
        r.phase !== "voting" ? el("span", { class: "bar" }, el("i", { style: `width:${pct}%` })) : null,
        r.endsAt ? el("p", { class: "muted" }, el("span", { "data-ends": r.endsAt })) : null,
      );
    }

    // Rules
    const groups = [
      ["active", "In force this month"],
      ["voting", "On the ballot"],
      ["vetoed", "Vetoed by the mayor"],
      ["upcoming", "Coming up"],
    ];
    const rulesBox = $("[data-town-rules]");
    rulesBox.hidden = false;
    const rules = town.rules ?? [];
    fill(rulesBox, 
      el("h2", { text: "This month's rules" }),
      rules.length ? null : el("p", { class: "muted", text: "No rules drawn yet." }),
      ...groups.map(([status, title]) => {
        const items = rules.filter((x) => x.status === status);
        return items.length ? el("div", { class: "rule-group" }, el("h3", { text: title }), el("ul", { class: "rules" }, items.map(ruleItem))) : null;
      }),
    );

    // Suggestions
    const sugBox = $("[data-town-suggestions]");
    const sug = town.suggestions ?? [];
    sugBox.hidden = sug.length === 0;
    fill(sugBox, 
      el("h2", { text: "Player suggestions" }),
      el("ul", { class: "suggestions" }, sug.map((s) => el("li", {},
        el("b", { text: s.name }),
        s.by ? el("span", { class: "muted", text: ` by ${s.by}` }) : null,
        el("span", { class: "count", text: `▲ ${fmt(s.votes ?? 0)}` }),
      ))),
    );

    // Weekly Veto Vote, if one is open
    const v = live.vote;
    const voteBox = $("[data-town-vote]");
    voteBox.hidden = !v?.open;
    if (v?.open) {
      const sum = (v.tally ?? []).reduce((a, b) => a + b, 0);
      fill(voteBox, 
        el("h2", { text: "Open vote" }),
        el("ul", { class: "candidates" }, v.options.map((o, i) => el("li", {},
          el("div", {}, el("b", { text: o }), el("span", { class: "bar" }, el("i", { style: `width:${sum ? Math.round(((v.tally[i] ?? 0) / sum) * 100) : 0}%` }))),
          el("span", { class: "count", text: `${fmt(v.tally[i] ?? 0)} votes` }),
        ))),
        el("p", { class: "muted", text: "Vote in game with /veto, or with the buttons in our Discord." }),
      );
    }

    const upd = $("[data-town-updated]");
    if (upd && live.updatedAt) upd.textContent = `Live from the server · updated ${new Date(live.updatedAt).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}`;
  }

  function monthName(ym) {
    const [y, mo] = ym.split("-").map(Number);
    return y && mo ? new Date(y, mo - 1, 1).toLocaleDateString("en-GB", { month: "long", year: "numeric" }) : ym;
  }
})();
