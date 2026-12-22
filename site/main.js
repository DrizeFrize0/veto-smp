/* Veto SMP website. Plain JS, no build step.
   config.js = links and launch time (edit by hand). data.js = laws, events, ranks, town timings (generated
   from the server's config by build_guide.py). /api/live = what the bot last sent (players, mayor, feed...). */
(() => {
  const cfg = window.VETO || {};
  const D = window.VETO_DATA || { town: {}, rules: [], events: { rotation: [] }, ranks: [], votes: { sites: [] }, season: {} };
  const T = D.town || {};
  const $ = (sel, root = document) => root.querySelector(sel);
  const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];
  const fmt = (n) => (typeof n === "number" ? n.toLocaleString("en-GB") : "–");
  const pad = (n) => String(n).padStart(2, "0");
  const calm = matchMedia("(prefers-reduced-motion: reduce)").matches;
  const head = (name, size = 64) => `https://mc-heads.net/avatar/${encodeURIComponent(name)}/${size}`;
  document.documentElement.classList.add("js");

  /** Makes an element. Text always goes in with textContent, so nothing from the server can inject HTML. */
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
  const fill = (node, ...kids) => node.replaceChildren(...kids.flat().filter((k) => k !== null && k !== undefined && k !== false));

  // ---- Amman time (UTC+3 all year) ---------------------------------------------------------
  const AMMAN = 3 * 3600e3;
  const ammanParts = (ms = Date.now()) => { const d = new Date(ms + AMMAN); return { y: d.getUTCFullYear(), mo: d.getUTCMonth(), d: d.getUTCDate(), wd: d.getUTCDay() }; };
  const ammanAt = (y, mo, d, hhmm = "00:00") => { const [h, m] = String(hhmm).split(":").map(Number); return Date.UTC(y, mo, d, h || 0, m || 0) - AMMAN; };
  const daysIn = (y, mo) => new Date(Date.UTC(y, mo + 1, 0)).getUTCDate();
  const ord = (n) => n + (n % 10 === 1 && n !== 11 ? "st" : n % 10 === 2 && n !== 12 ? "nd" : n % 10 === 3 && n !== 13 ? "rd" : "th");
  const localTime = (ms, opts = {}) => new Date(ms).toLocaleString("en-GB", { weekday: "short", day: "numeric", month: "short", hour: "2-digit", minute: "2-digit", ...opts });

  function nextLawDrop(now = Date.now()) {
    const days = T.ruleDays || [1, 8, 15, 22];
    const p = ammanParts(now);
    for (let i = 0; i < 2; i++) {
      const y = p.y + (p.mo + i > 11 ? 1 : 0), mo = (p.mo + i) % 12;
      for (const d of days) { const t = ammanAt(y, mo, d, T.ruleTime || "12:00"); if (t > now) return t; }
    }
    return null;
  }

  // ---- Christmas, page flags --------------------------------------------------------------------
  const today = new Date();
  const festive = cfg.christmas === true || (cfg.christmas === "auto" && (today.getMonth() === 11 || (today.getMonth() === 0 && today.getDate() <= 6)));
  if (festive) document.documentElement.classList.add("xmas");
  if (document.body.classList.contains("home")) document.documentElement.classList.add("home-root");

  // ---- Theme: light / dark / system --------------------------------------------------------------
  // The inline script in <head> already set html[data-theme] before the first paint (no flash).
  // Here: the header switch, saving the choice, and following the OS live while on "system".
  const root = document.documentElement;
  const osDark = matchMedia("(prefers-color-scheme: dark)");
  const themeMeta = $('meta[name="theme-color"]');
  const day = () => root.dataset.theme === "light";
  function setTheme(mode, save) {
    const theme = mode === "system" ? (osDark.matches ? "dark" : "light") : mode;
    const swap = () => {
      root.dataset.mode = mode;
      root.dataset.theme = theme;
      if (themeMeta) themeMeta.content = theme === "dark" ? "#071a33" : "#EAF6FF";
      $$("[data-theme-set]").forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.themeSet === mode)));
      dispatchEvent(new Event("veto:theme"));
    };
    if (save) { try { localStorage.setItem("veto-theme", mode); } catch {} }
    if (save && !calm && document.startViewTransition && theme !== root.dataset.theme) document.startViewTransition(swap);
    else swap();
  }
  setTheme(root.dataset.mode || "system", false);
  $$("[data-theme-set]").forEach((b) => b.addEventListener("click", () => setTheme(b.dataset.themeSet, true)));
  osDark.addEventListener("change", () => { if (root.dataset.mode === "system") setTheme("system", false); });
  // Another tab changed it
  addEventListener("storage", (e) => { if (e.key === "veto-theme") setTheme(e.newValue || "system", false); });

  // ---- Links, address, copy -----------------------------------------------------------------------
  // Discord: config.js has a fallback invite; /api/live swaps in the bot's current one (it makes a new one if it dies).
  const setDiscord = (url) => {
    cfg.discordUrl = url;
    $$("[data-discord]").forEach((a) => { a.href = url; a.target = "_blank"; a.rel = "noopener"; });
    $$("[data-discord-text]").forEach((node) => (node.textContent = url.replace("https://", "")));
  };
  setDiscord(cfg.discordUrl);
  $$("[data-ip]").forEach((node) => (node.textContent = cfg.serverAddress));

  const toastEl = el("div", { class: "toast", role: "status", "aria-live": "polite" });
  document.body.append(toastEl);
  let toastTimer;
  function toast(text) { toastEl.textContent = text; toastEl.classList.add("show"); clearTimeout(toastTimer); toastTimer = setTimeout(() => toastEl.classList.remove("show"), 2400); }

  async function copyIp(button) {
    try {
      await navigator.clipboard.writeText(cfg.serverAddress);
      toast("Copied! Paste it in Multiplayer → Add Server");
      if (button?.classList.contains("btn")) { const old = button.textContent; button.textContent = "Copied!"; setTimeout(() => (button.textContent = old), 1800); }
      burst(button);
    } catch {
      toast(`Copy this: ${cfg.serverAddress}`);
    }
  }
  $$("[data-copy-ip]").forEach((b) => b.addEventListener("click", () => copyIp(b)));

  // ---- Nav --------------------------------------------------------------------------------------------
  const nav = $("[data-nav]");
  const toggle = $("[data-nav-toggle]");
  const links = $("#nav-links");
  toggle?.addEventListener("click", () => { const open = toggle.getAttribute("aria-expanded") !== "true"; toggle.setAttribute("aria-expanded", String(open)); links.classList.toggle("open", open); });
  const here = location.pathname.split("/").pop() || "index.html";
  $$("#nav-links a").forEach((a) => { if (a.getAttribute("href")?.split("/").pop() === here) a.setAttribute("aria-current", "page"); });
  if (document.body.classList.contains("home") && nav) {
    const solid = () => nav.classList.toggle("solid", scrollY > 40);
    solid();
    addEventListener("scroll", solid, { passive: true });
  }

  // ---- The night scene: mountains, stars, snow, parallax ---------------------------------------------
  let seed = 11;
  const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
  const scenes = [];
  // Wind: scrolling and moving the mouse push the snow around, then it settles.
  const wind = { x: 0, y: 0 };
  if (!calm) {
    let lastY = scrollY, lastX = null;
    addEventListener("scroll", () => { wind.y = Math.max(-7, Math.min(7, wind.y - (scrollY - lastY) * 0.03)); lastY = scrollY; }, { passive: true });
    addEventListener("pointermove", (e) => { if (e.pointerType === "touch") return; if (lastX !== null) wind.x = Math.max(-4, Math.min(4, wind.x + (e.clientX - lastX) * 0.01)); lastX = e.clientX; }, { passive: true });
  }
  let snowOn = true;
  $$("[data-scene]").forEach((scene) => {
    const box = $("[data-mountains]", scene);
    const layers = [[190, 110, 40, 3, 36], [250, 80, 30, 11, 20], [315, 56, 24, 29, 9]];
    if (box) {
      box.innerHTML = layers.map(([base, amp, step, s]) => {
        seed = s;
        let y = base, d = `M0 400 L0 ${y}`;
        for (let x = 0; x <= 1200; x += step) {
          y = Math.max(40, Math.min(380, y + (rnd() - 0.5) * amp));
          d += ` L${x} ${y} L${x + step} ${y}`;
        }
        return `<svg viewBox="0 0 1200 400" preserveAspectRatio="none"><path d="${d} L1200 400 Z"/></svg>`;
      }).join("");
    }
    const svgs = box ? $$("svg", box) : [];
    const lights = $("[data-lights]", scene);
    if (lights && festive) {
      const cols = ["#FFD54F", "#D62839", "#4FC3F7", "#7EE2A8"];
      lights.innerHTML = Array.from({ length: 40 }, (_, i) => `<i style="left:${(i + 0.5) * 2.5}%;color:${cols[i % 4]};background:${cols[i % 4]};animation-delay:${(i % 5) * 0.3}s"></i>`).join("");
    }
    // Pointer and scroll only set targets; the sky's loop eases towards them, so nothing jumps.
    const cam = { x: 0, y: 0, tx: 0, ty: 0 };
    const content = $(".scene-in", scene);
    const roomy = matchMedia("(min-width: 861px)");
    const place = () => {
      if (calm) return;
      cam.x += (cam.tx - cam.x) * 0.07; cam.y += (cam.ty - cam.y) * 0.07;
      const drop = scene.dataset.scene === "end" ? 0 : scrollY;
      svgs.forEach((s, i) => { const depth = layers[i][4]; s.style.transform = `translate3d(${(-cam.x * depth).toFixed(2)}px, ${(-cam.y * depth * 0.4 + drop * depth * 0.012).toFixed(2)}px, 0)`; });
      // On the home hero the text drifts slower than the page and fades as it leaves (not on phones: it fills the screen there)
      if (content && !scene.classList.contains("mini")) {
        const gone = roomy.matches ? Math.min(1, scrollY / Math.max(1, scene.offsetHeight)) : 0;
        content.style.transform = gone ? `translate3d(0, ${(gone * 90).toFixed(1)}px, 0)` : "";
        content.style.opacity = gone > 0.35 ? String(Math.max(0, 1 - (gone - 0.35) * 2).toFixed(2)) : "";
      }
    };
    if (!calm) scene.addEventListener("pointermove", (e) => { if (e.pointerType === "touch") return; const r = scene.getBoundingClientRect(); cam.tx = (e.clientX - r.left) / r.width - 0.5; cam.ty = (e.clientY - r.top) / r.height - 0.5; }, { passive: true });
    const canvas = $("canvas.sky", scene);
    if (canvas) scenes.push(makeSky(scene, canvas, place));
  });

  /** Northern lights in big pixels: a tiny canvas (one pixel = one block of light) that CSS stretches over the sky. */
  function makeAurora(scene) {
    const box = $(".aurora", scene);
    if (!box) return null;
    const cv = el("canvas", { "aria-hidden": "true" });
    const W = Math.max(44, Math.min(170, Math.round(box.clientWidth / 11))), H = 44; // about 11px blocks on any screen
    cv.width = W; cv.height = H;
    box.append(cv);
    box.classList.add("live");
    const ctx = cv.getContext("2d");
    // One pre-drawn ray per colour: bright at the foot, fading upwards
    const ray = (rgb) => { const c = el("canvas"); c.width = 1; c.height = 32; const g = c.getContext("2d"), grad = g.createLinearGradient(0, 0, 0, 32); grad.addColorStop(0, `rgba(${rgb},0)`); grad.addColorStop(0.72, `rgba(${rgb},.55)`); grad.addColorStop(0.92, `rgba(${rgb},1)`); grad.addColorStop(1, `rgba(${rgb},0)`); g.fillStyle = grad; g.fillRect(0, 0, 1, 32); return c; };
    const curtains = [
      { ray: ray("79,195,247"), y: 24, amp: 5, f: 0.045, v: 0.16, tall: 22, a: 0.5 },
      { ray: ray("126,226,168"), y: 31, amp: 6, f: 0.034, v: -0.12, tall: 27, a: 0.62 },
      { ray: ray("150,140,255"), y: 19, amp: 4, f: 0.06, v: 0.1, tall: 16, a: 0.32 },
    ];
    return (t) => {
      ctx.clearRect(0, 0, W, H);
      ctx.globalCompositeOperation = "lighter";
      for (const [n, k] of curtains.entries()) {
        for (let x = 0; x < W; x++) {
          const foot = k.y + Math.sin(x * k.f + t * k.v * 2 + n * 2) * k.amp + Math.sin(x * k.f * 2.7 - t * k.v) * k.amp * 0.4;
          const shimmer = 0.55 + 0.45 * Math.sin(x * 0.55 + n + Math.sin(t * 0.7 + x * 0.08) * 2.2);
          const patch = Math.max(0, 0.5 + 0.5 * Math.sin(x * 0.05 - t * k.v * 1.6 + n * 1.9));
          const tall = k.tall * (0.65 + 0.35 * shimmer);
          ctx.globalAlpha = k.a * patch * (0.45 + 0.55 * shimmer);
          ctx.drawImage(k.ray, x, Math.round(foot - tall), 1, Math.round(tall));
        }
      }
    };
  }

  function makeSky(scene, canvas, place) {
    const ctx = canvas.getContext("2d");
    const end = scene.dataset.scene === "end";
    const day = () => !end && root.dataset.theme === "light"; // the closing scene is night in both themes
    const aurora = makeAurora(scene);
    let sun0 = day(), w = 0, h = 0, stars = [], flakes = [], shots = [], visible = true, t = 20, nextShot = 24, lights = 0;
    let low = false, slow = 0, frames = 0; // low = this device can't keep up: less snow, still aurora
    const size = () => {
      const r = canvas.getBoundingClientRect(), dpr = Math.min(devicePixelRatio || 1, matchMedia("(pointer: coarse)").matches ? 1.5 : 2);
      w = r.width; h = r.height; canvas.width = Math.max(1, w * dpr); canvas.height = Math.max(1, h * dpr); ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      seed = 5;
      stars = Array.from({ length: Math.round((w * h) / 9000) }, () => ({ x: rnd() * w, y: rnd() * h * 0.6, r: rnd() * 1.4 + 0.3, p: rnd() * 6 }));
      // z = how close a flake is: close ones are bigger, faster and catch more wind
      flakes = Array.from({ length: Math.round(Math.min(140, (w * h) / 9000) * (low ? 0.4 : 1)) }, () => { const z = rnd(); return { x: rnd() * w, y: rnd() * h, z, r: 0.8 + z * z * 2.8, v: 0.3 + z * 1.1, d: rnd() * 6, sq: rnd() < 0.35 }; });
      if (calm) draw(0);
    };
    const draw = (k) => {
      ctx.clearRect(0, 0, w, h);
      const sun = day();
      if (!sun) for (const s of stars) { ctx.globalAlpha = 0.35 + 0.65 * Math.abs(Math.sin(t + s.p)); ctx.fillStyle = "#fff"; ctx.fillRect(s.x, s.y, s.r, s.r); }
      ctx.globalAlpha = 1;
      if (!calm && !sun && t > nextShot) { shots.push(shot()); nextShot = t + 6 + Math.random() * 10; }
      shots = shots.filter((s) => s.life > 0);
      for (const s of shots) {
        s.x += s.vx * k; s.y += s.vy * k; s.life -= k;
        const g = ctx.createLinearGradient(s.x, s.y, s.x - s.vx * 9, s.y - s.vy * 9);
        g.addColorStop(0, `rgba(255,255,255,${Math.max(0, Math.min(1, s.life / 20))})`); g.addColorStop(1, "rgba(191,233,255,0)");
        ctx.strokeStyle = g; ctx.lineWidth = 2; ctx.beginPath(); ctx.moveTo(s.x, s.y); ctx.lineTo(s.x - s.vx * 9, s.y - s.vy * 9); ctx.stroke();
      }
      ctx.fillStyle = sun ? "#fff" : "rgba(255,255,255,.92)";
      flakes = flakes.filter((f) => !(f.burst && f.y > h + 10));
      for (const f of flakes) {
        if (f.burst) { f.vy += 0.12 * k; f.x += f.vx * k; f.y += f.vy * k; }
        else {
          f.d += 0.01 * k;
          f.y += (f.v + wind.y * f.z) * k; f.x += (Math.sin(f.d) * 0.4 + wind.x * f.z) * k;
          if (f.y > h + 5) { f.y = -5; f.x = rnd() * w; } else if (f.y < -6) f.y = h + 4;
          if (f.x > w + 5) f.x = -5; else if (f.x < -6) f.x = w + 4;
        }
        if (f.sq) ctx.fillRect(f.x, f.y, f.r * 1.6, f.r * 1.6); else { ctx.beginPath(); ctx.arc(f.x, f.y, f.r, 0, 7); ctx.fill(); }
      }
    };
    const shot = () => ({ x: w * (0.2 + Math.random() * 0.7), y: h * Math.random() * 0.3, vx: -(6 + Math.random() * 5), vy: 2.5 + Math.random() * 2, life: 40 + Math.random() * 20 });
    size();
    new ResizeObserver(size).observe(canvas);
    let last = 0;
    const loop = (now) => {
      requestAnimationFrame(loop);
      if (!visible || document.hidden) { last = 0; return; }
      const dt = last ? now - last : 16.7;
      last = now;
      const k = Math.min(3, dt / 16.7); // same speed on 60 Hz and 144 Hz screens
      place();
      if (!snowOn) return;
      // Too slow for about two seconds: drop to the light version for good
      if (!low && dt < 250) { frames++; if (dt > 30) slow++; if (frames >= 90) { if (slow > 50) { low = true; size(); } frames = slow = 0; } }
      t += 0.016 * k;
      draw(k);
      if (aurora && !day() && !low && now - lights > 50) { lights = now; aurora(t); }
    };
    aurora?.(t);
    if (calm) draw(0);
    else {
      new IntersectionObserver(([e]) => { visible = e.isIntersecting; }).observe(scene);
      requestAnimationFrame(loop);
    }
    addEventListener("veto:theme", () => { if (sun0 !== day()) { sun0 = day(); shots = []; draw(0); } });
    return {
      scene,
      burst(x, y) { for (let i = 0; i < 30; i++) flakes.push({ x, y, r: 2 + rnd() * 2.5, vx: (rnd() - 0.5) * 6, vy: -2 - rnd() * 5, sq: true, burst: true }); },
      clear() { ctx.clearRect(0, 0, w, h); },
      shower() {
        if (calm) return;
        if (day()) { this.burst(w * 0.85, h * 0.2); return; } // no shooting stars by day: the sun throws snow
        for (let i = 0; i < 9; i++) setTimeout(() => shots.push(shot()), i * 160);
      },
    };
  }
  function burst(button) {
    if (!button || calm) return;
    const sky = scenes.find((s) => s.scene.contains(button));
    if (!sky) { shards(button, ["#fff", "#BFE9FF", "#4FC3F7"]); return; }
    const r = button.getBoundingClientRect(), sr = sky.scene.getBoundingClientRect();
    sky.burst(r.left - sr.left + r.width / 2, r.top - sr.top);
  }

  /** A few square bits fly off an element (a veto stamp landing, Copy IP outside the snow). */
  function shards(node, colors, count = 14) {
    if (calm || !node.animate) return;
    const r = node.getBoundingClientRect();
    for (let i = 0; i < count; i++) {
      const size = 4 + Math.random() * 6, a = Math.random() * Math.PI * 2, far = 40 + Math.random() * 70;
      const bit = el("i", { class: "shard", "aria-hidden": "true", style: `left:${r.left + r.width / 2}px;top:${r.top + r.height / 2}px;width:${size}px;height:${size}px;background:${colors[i % colors.length]}` });
      document.body.append(bit);
      const x = Math.cos(a) * far, y = Math.sin(a) * far * 0.7;
      bit.animate([{ transform: "none", opacity: 1 }, { transform: `translate(${x}px, ${y - 20}px) rotate(120deg)`, opacity: 1, offset: 0.55 }, { transform: `translate(${x * 1.15}px, ${y + 50}px) rotate(220deg)`, opacity: 0 }], { duration: 650 + Math.random() * 250, easing: "cubic-bezier(.15,.7,.4,1)" }).onfinish = () => bit.remove();
    }
  }

  // Headline words rise one by one
  $$("[data-words]").forEach((h1) => {
    const words = h1.textContent.trim().split(/\s+/);
    fill(h1, words.flatMap((w, i) => [el("span", { class: `w${/veto|rules/i.test(w) ? " gold" : ""}`, text: w, style: `animation-delay:${0.15 + i * 0.11}s` }), i < words.length - 1 ? " " : null]));
  });

  // ---- Reveal on scroll, card tilt ---------------------------------------------------------------------
  let pending = $$(".reveal");
  let queued = false;
  const reveal = () => {
    queued = false;
    const edge = innerHeight * 0.94;
    const now = pending.filter((n) => n.getBoundingClientRect().top < edge);
    pending = pending.filter((n) => !now.includes(n));
    // Neighbours that come in together follow each other instead of popping in as one block
    const order = new Map();
    for (const n of now) {
      const i = order.get(n.parentNode) ?? 0;
      order.set(n.parentNode, i + 1);
      n.style.setProperty("--wait", `${Math.min(i, 5) * 80}ms`);
      n.classList.add("in");
      n.dispatchEvent(new Event("veto:seen"));
      setTimeout(() => n.classList.add("done"), 1200); // hover effects take over from here
    }
    if (!pending.length) removeEventListener("scroll", onScroll);
  };
  const onScroll = () => { if (!queued) { queued = true; requestAnimationFrame(reveal); } };
  addEventListener("scroll", onScroll, { passive: true });
  addEventListener("resize", onScroll);
  /** Runs fn when the reveal block around this node is on screen. */
  const whenSeen = (node, fn) => { const r = node.closest(".reveal"); if (!r || calm || r.classList.contains("in")) fn(); else r.addEventListener("veto:seen", fn, { once: true }); };
  requestAnimationFrame(reveal); // after the rest of this file has filled the lists
  addEventListener("beforeprint", () => $$(".reveal").forEach((n) => n.classList.add("in")));
  if (!calm && matchMedia("(hover: hover)").matches) {
    $$(".feature").forEach((card) => {
      card.addEventListener("pointermove", (e) => { const r = card.getBoundingClientRect(); const x = (e.clientX - r.left) / r.width - 0.5, y = (e.clientY - r.top) / r.height - 0.5; card.style.transform = `translateY(-4px) rotateX(${-y * 6}deg) rotateY(${x * 8}deg)`; });
      card.addEventListener("pointerleave", () => (card.style.transform = ""));
    });
  }

  // ---- Text from data.js -------------------------------------------------------------------------------
  const seasonEnd = D.season?.end ? new Date(`${D.season.end}T23:59:00+03:00`) : null;
  const texts = {
    ...Object.fromEntries(Object.entries(T).map(([k, v]) => [k, String(v)])),
    ruleDaysText: (T.ruleDays || [1, 8, 15, 22]).map(ord).join(", ").replace(/, ([^,]*)$/, " and $1"),
    nominationsDay: ord(T.nominationsDay || 22).replace(/\D+$/, ""),
    votingDay: ord(T.votingDay || 26).replace(/\D+$/, ""),
    mayorPay: fmt(T.mayorPay ?? 1000),
    seasonEnd: seasonEnd ? seasonEnd.toLocaleDateString("en-GB", { day: "numeric", month: "long", year: "numeric" }) : "",
  };
  $$("[data-t]").forEach((n) => { const v = texts[n.dataset.t]; if (v) n.textContent = v; });

  // ---- Countdowns ------------------------------------------------------------------------------------------
  const launch = new Date(cfg.launchAt).getTime();
  const box = $("[data-countdown]");
  const note = $("[data-launch-note]");
  const left = (ms) => { const s = Math.max(0, Math.floor(ms / 1000)); return { d: Math.floor(s / 86400), h: Math.floor((s % 86400) / 3600), m: Math.floor((s % 3600) / 60), s: s % 60 }; };
  const span = (ms) => { const t = left(ms); return t.d > 0 ? `${t.d}d ${t.h}h` : t.h > 0 ? `${t.h}h ${pad(t.m)}m` : `${t.m}m ${pad(t.s)}s`; };
  if (!Number.isNaN(launch)) {
    const opts = { weekday: "long", day: "numeric", month: "long", year: "numeric" };
    if (note) note.textContent = `${new Date(launch + AMMAN).toLocaleDateString("en-GB", { ...opts, timeZone: "UTC" })}, ${new Date(launch + AMMAN).toLocaleTimeString("en-GB", { hour: "numeric", hour12: true, timeZone: "UTC" }).toUpperCase()} Amman · ${localTime(launch, { weekday: undefined })} your time`;
    $$("[data-launch-short]").forEach((n) => (n.textContent = new Date(launch + AMMAN).toLocaleDateString("en-GB", { weekday: "short", day: "numeric", month: "short", year: "numeric", timeZone: "UTC" })));
  }
  /** Numbers count up to their value the first time you see them, and roll to the new one when it changes. */
  const rolling = new WeakMap();
  function count(node, to) {
    const old = rolling.get(node);
    if (old?.to === to) return;
    const job = { to, from: old?.to ?? 0 };
    rolling.set(node, job);
    if (calm || document.hidden) { node.textContent = fmt(to); return; }
    whenSeen(node, () => {
      const t0 = performance.now();
      const step = (now) => {
        if (rolling.get(node) !== job) return;
        const p = Math.max(0, Math.min(1, (now - t0) / 1100));
        node.textContent = fmt(Math.round(job.from + (to - job.from) * (1 - (1 - p) ** 4)));
        if (p < 1) requestAnimationFrame(step);
      };
      requestAnimationFrame(step);
    });
  }
  const plain = (node, text) => { rolling.delete(node); node.textContent = text; };
  function setFlip(node, value) { if (node.textContent === value) return; node.textContent = value; if (!calm) { node.classList.remove("flip"); void node.offsetWidth; node.classList.add("flip"); } }
  let waiting = Date.now() < launch;
  function tick() {
    const now = Date.now();
    if (box && !Number.isNaN(launch)) {
      if (launch - now <= 0) { if (waiting) { waiting = false; stamp("OPEN!"); confetti(); } box.hidden = true; if (note) note.textContent = "Season 1 is live. Hop on!"; $$("[data-launch-short]").forEach((n) => (n.textContent = "live now")); }
      else { const t = left(launch - now); setFlip($("[data-d]", box), String(t.d)); setFlip($("[data-h]", box), pad(t.h)); setFlip($("[data-m]", box), pad(t.m)); setFlip($("[data-s]", box), pad(t.s)); }
    }
    $$("[data-ends]").forEach((n) => (n.textContent = `${span(Number(n.dataset.ends) - now)} left`));
    const drop = nextLawDrop(now);
    $$("[data-next-law]").forEach((n) => (n.textContent = drop ? `in ${span(drop - now)}` : "–"));
  }
  tick();
  setInterval(tick, 1000);

  // ---- Veto it yourself (home) ---------------------------------------------------------------------------------
  const deck = $("[data-deck]");
  if (deck && D.rules?.length) {
    const meter = $("[data-meter]");
    const max = T.vetoesPerMonth || 2;
    let used = 0;
    const showMeter = () => fill(meter, Array.from({ length: max }, (_, i) => el("i", { class: i < max - used ? "" : "used" })), el("span", { text: used >= max ? "No vetoes left. Tap one to take it back." : `${max - used} of ${max} vetoes left` }));
    const lawCard = (r) => {
      const b = el("button", { type: "button", class: `law deal ${r.kind}`, "aria-pressed": "false" },
        el("span", { class: "kind", text: r.kind === "good" ? "Good law" : "Bad law" }), el("b", { text: r.name }), el("span", { class: "d", text: r.description }), el("span", { class: "stamp", "aria-hidden": "true", text: "VETOED" }));
      b.addEventListener("animationend", (e) => { if (e.animationName === "deal") b.classList.remove("deal"); });
      b.addEventListener("click", () => {
        b.classList.remove("deal");
        const on = b.classList.contains("vetoed");
        if (on) { b.classList.remove("vetoed"); used--; }
        else if (used < max) { b.classList.add("vetoed"); used++; setTimeout(() => shards(b, ["#D62839", "#FF6B81", "#fff"]), calm ? 0 : 200); }
        else { toast("Out of vetoes this month!"); return; }
        b.setAttribute("aria-pressed", String(!on));
        showMeter();
      });
      return b;
    };
    const deal = () => {
      used = 0;
      const good = D.rules.filter((r) => r.kind === "good"), bad = D.rules.filter((r) => r.kind === "bad");
      const pick = (arr) => arr.splice(Math.floor(Math.random() * arr.length), 1)[0];
      const hand = [pick(bad), pick(good), Math.random() < 0.5 ? pick(bad) : pick(good)].filter(Boolean).sort(() => Math.random() - 0.5);
      fill(deck, hand.map((r, i) => { const b = lawCard(r); b.style.setProperty("--n", i); return b; }));
      showMeter();
    };
    deal();
    $("[data-deal]")?.addEventListener("click", deal);
  }

  // Full deck (Town Hall)
  const full = $("[data-deck-full]");
  if (full) {
    const draw = (f) => fill(full, D.rules.filter((r) => f === "all" || r.kind === f).map((r) =>
      el("article", { class: `law ${r.kind}` }, el("span", { class: "kind", text: r.kind === "good" ? "Good law" : "Bad law" }), el("b", { text: r.name }), el("span", { class: "d", text: r.description }))));
    draw("all");
    $$("[data-deck-filter] button").forEach((b) => b.addEventListener("click", () => { $$("[data-deck-filter] button").forEach((x) => x.setAttribute("aria-pressed", String(x === b))); draw(b.dataset.f); }));
  }

  // ---- The month timeline -------------------------------------------------------------------------------------------
  const month = $("[data-month]");
  if (month) {
    const p = ammanParts();
    const n = daysIn(p.y, p.mo);
    const at = (day) => `${((day - 1) / n) * 100}%`;
    const width = (a, b) => `${((b - a) / n) * 100}%`;
    const bar = $(".month-bar", month);
    const nom = T.nominationsDay || 22, vote = T.votingDay || 26;
    fill(bar,
      el("span", { class: "zone nom", style: `left:${at(nom)};width:${width(nom, vote)}`, text: "Nominations" }),
      el("span", { class: "zone vote", style: `left:${at(vote)};width:${width(vote, n + 1)}`, text: "Voting" }),
      (T.ruleDays || [1, 8, 15, 22]).map((d) => el("span", { class: "tick", style: `left:calc(${at(d)} + ${d === 1 ? 0 : -1}px)`, title: `Law drop on the ${ord(d)}` })));
    const hourFrac = ((Date.now() + AMMAN) % 86400e3) / 86400e3;
    const todayMark = el("span", { class: "month-today", "data-label": "Today", style: "left:0" });
    month.append(todayMark);
    whenSeen(month, () => setTimeout(() => (todayMark.style.left = `${((p.d - 1 + hourFrac) / n) * 100}%`), calm ? 0 : 500)); // today's marker travels once you can see it
    const name = new Date(Date.UTC(p.y, p.mo, 1)).toLocaleDateString("en-GB", { month: "short", timeZone: "UTC" });
    fill($(".month-days", month), [...new Set([1, ...(T.ruleDays || []), nom, vote, n])].map((d) => el("span", { style: `left:${((d - 0.5) / n) * 100}%`, text: `${d} ${d === 1 ? name : ""}`.trim() })));
  }

  // ---- Events ------------------------------------------------------------------------------------------------------
  const ev = D.events;
  if ($("[data-event-name]") && ev?.rotation?.length) {
    const dayIdx = ["SUNDAY", "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY"].indexOf(ev.day);
    const [fy, fm, fd] = String(ev.first).split("-").map(Number);
    const first = ammanAt(fy, fm - 1, fd, ev.time);
    let next = first;
    const now = Date.now();
    if (now > first) {
      const p = ammanParts(now);
      next = ammanAt(p.y, p.mo, p.d + ((dayIdx - p.wd + 7) % 7), ev.time);
      if (next + 3600e3 < now) next += 7 * 86400e3;
    }
    const idx = Math.max(0, Math.round((next - first) / (7 * 86400e3))) % ev.rotation.length;
    const e = ev.rotation[idx];
    $("[data-event-name]").textContent = e.name;
    $("[data-event-desc]").textContent = e.description;
    const when = $("[data-event-when]");
    fill(when, `${localTime(next)} your time · `, el("span", { "data-ends": String(next) }));
    $("[data-event-meet]").textContent = ev.meetAt;
    fill($("[data-rotation]"), ev.rotation.map((r, i) => el("li", { class: i === idx ? "next" : "", text: r.name })));
    tick();
  }

  // ---- Ranks, vote sites ---------------------------------------------------------------------------------------------
  const ladder = $("[data-ladder]");
  if (ladder && D.ranks?.length) fill(ladder, D.ranks.map((r) => el("li", { style: `--c:${r.color}` }, el("b", { text: r.name }), el("span", { class: "hrs", text: `${r.hours}h played` }), el("p", { text: r.perks }))));
  const sites = $("[data-vote-sites]");
  if (sites && D.votes?.sites?.length) fill(sites, D.votes.sites.filter((s) => /^https:\/\//.test(s.url)).map((s) => el("a", { class: "btn btn-ghost", href: s.url, target: "_blank", rel: "noopener", text: s.name })));

  // ---- Live data ----------------------------------------------------------------------------------------------------------
  // 1. /api/live (Cloudflare function): what the bot last sent + Discord counts.
  // 2. If the bot's server info is old or missing, ask mcsrvstat.us (public ping) instead.
  const FRESH_MS = 20 * 60_000;
  let live = {};
  const state = {};

  async function getLive() {
    if (!cfg.liveUrl || location.protocol === "file:") return null;
    try { const res = await fetch(cfg.liveUrl, { cache: "no-store" }); return res.ok ? await res.json() : null; } catch { return null; }
  }
  async function pingServer() {
    if (!cfg.serverAddress) return null;
    try {
      const res = await fetch(`https://api.mcsrvstat.us/3/${encodeURIComponent(cfg.serverAddress)}`);
      const data = await res.json();
      return { online: !!data.online, players: data.players?.online ?? 0, max: data.players?.max, list: (data.players?.list ?? []).map((p) => p?.name).filter((n) => /^[A-Za-z0-9_.*-]{1,20}$/.test(n ?? "")) };
    } catch { return null; }
  }

  async function refresh() {
    live = (await getLive()) || {};
    if (/^[A-Za-z0-9-]{2,32}$/.test(live.invite ?? "")) setDiscord(`https://discord.gg/${live.invite}`);
    const fresh = live.updatedAt && Date.now() - live.updatedAt < FRESH_MS;
    const server = fresh && live.server ? live.server : await pingServer();
    const town = fresh ? live.town : undefined;
    showServer(server);
    showDiscord(live.discord);
    showMayor(town);
    showRulesPreview(town);
    showHomeBoard(town);
    showFeed(fresh ? live.feed : undefined);
    showStrip(server, live.discord, town);
    showOnline(server);
    showTop(fresh ? live.top : undefined);
    showSeason();
    if ($("[data-town-mayor]")) renderTownHall(fresh ? live : {});
    const upd = $("[data-town-updated]");
    if (upd && fresh) upd.textContent = `Live from the server · updated ${new Date(live.updatedAt).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}`;
    state.server = server; state.town = town;
  }
  refresh();
  // Every minute while the tab is open; paused in background tabs (fewer calls to /api/live and mcsrvstat),
  // and refreshed straight away when you come back to a tab that missed an update.
  let lastRefresh = Date.now();
  setInterval(() => { if (!document.hidden) { lastRefresh = Date.now(); refresh(); } }, 60_000);
  document.addEventListener("visibilitychange", () => {
    if (!document.hidden && Date.now() - lastRefresh > 60_000) { lastRefresh = Date.now(); refresh(); }
  });

  function showServer(s) {
    $$("[data-status]").forEach((node) => {
      node.classList.toggle("up", !!s?.online);
      node.classList.toggle("down", !!s && !s.online);
      const text = node.closest(".ipbox") ? "" : !s ? " Checking…" : s.online ? ` Online · ${fmt(s.players ?? 0)}${s.max ? `/${fmt(s.max)}` : ""}` : " Offline right now";
      fill(node, el("span", { class: "dot" }), text || null);
    });
    $$("[data-players]").forEach((n) => (s?.online ? count(n, s.players ?? 0) : plain(n, s ? "Offline" : "–")));
  }

  function showDiscord(d) {
    $$("[data-discord-members]").forEach((n) => (d?.members ? count(n, d.members) : plain(n, "Join")));
    $$("[data-discord-online]").forEach((n) => (n.textContent = d?.online ? `members · ${fmt(d.online)} online` : "on Discord"));
    $$("[data-discord-members-n]").forEach((n) => (d?.members ? count(n, d.members) : plain(n, "–")));
    $$("[data-discord-online-n]").forEach((n) => (d?.online ? count(n, d.online) : plain(n, "–")));
    $$("[data-discord-count]").forEach((n) => { n.hidden = !d?.members; if (d?.members) n.textContent = fmt(d.members); });
  }

  const PHASES = { signatures: "signatures + campaigning", campaign: "signatures + campaigning", voting: "voting open" };
  const vetoText = (m) => (typeof m?.vetoesLeft === "number" ? `${m.vetoesLeft} of ${m.vetoesMax ?? 2} vetoes left` : "Mayor this month");
  function showMayor(town) {
    const name = town?.mayor?.name;
    $$("[data-mayor-name]").forEach((n) => (n.textContent = name || "Up for grabs"));
    $$("[data-mayor-sub]").forEach((n) => {
      const phase = town?.election?.phase;
      n.textContent = phase && phase !== "none" ? `Election: ${PHASES[phase] ?? phase}` : name ? vetoText(town.mayor) : "First election at launch";
    });
    $$("[data-mayor-head]").forEach((n) => fill(n, name ? el("img", { class: n.className, src: head(name, 64), alt: "", width: 64, height: 64 }) : null));
  }

  function ruleItem(r) {
    const status = { active: "In force", vetoed: "Vetoed", upcoming: "Coming up", voting: "On the ballot" }[r.status] ?? "";
    return el("li", { class: `rule ${r.status} ${r.kind ?? ""}` },
      el("span", { class: "rule-tag", text: status }),
      el("b", { text: r.name }),
      r.description ? el("span", { class: "rule-desc", text: r.description }) : null,
      typeof r.votes === "number" && r.status === "voting" ? el("span", { class: "rule-votes", text: `${fmt(r.votes)} votes` }) : null,
      r.status === "vetoed" ? el("span", { class: "stamp", "aria-hidden": "true", text: "VETOED" }) : null);
  }
  /** True when this data is already on the page, so the once-a-minute refresh doesn't replay animations. */
  const shown = new WeakMap();
  const same = (node, data) => { const k = JSON.stringify(data); if (shown.get(node) === k) return true; shown.set(node, k); return false; };
  function showRulesPreview(town) {
    const list = $("[data-rules-preview]");
    if (!list || !town?.rules?.length || same(list, town.rules)) return;
    fill(list, town.rules.slice(0, 5).map(ruleItem));
    $("[data-rules-example]")?.setAttribute("hidden", "");
  }

  function electionBoard(target, town, compact) {
    const e = town?.election;
    const phase = e?.phase === "campaign" ? "signatures" : e?.phase ?? "none";
    const needed = e?.signaturesNeeded ?? T.signaturesNeeded ?? 5;
    const cands = [...(e?.candidates ?? [])].sort((a, b) => (b.votes ?? 0) - (a.votes ?? 0) || (b.signatures ?? 0) - (a.signatures ?? 0));
    const total = cands.reduce((n, c) => n + (c.votes ?? 0), 0);
    if (same(target, [town?.election, phase])) return;
    const order = ["signatures", "voting"];
    fill(target,
      el(compact ? "h3" : "h2", {}, phase === "voting" ? "Live results" : "Election", e?.endsAt ? el("span", { class: "closes", "data-ends": String(e.endsAt) }) : null),
      el("ol", { class: "phases" }, order.map((p, i) => el("li", { class: p === phase ? "now" : order.indexOf(phase) > i ? "done" : "", text: { signatures: "1. Signatures + campaign", voting: "2. Vote" }[p] }))),
      phase === "none" ? el("p", { class: "muted", text: `No election running. Nominations open on ${e?.endsAt ? new Date(e.endsAt).toLocaleDateString("en-GB", { day: "numeric", month: "long", timeZone: "Asia/Amman" }) : `the ${ord(T.nominationsDay || 22)}`}.` }) : null,
      cands.length
        ? el("ul", { class: "candidates" }, cands.map((c) => el("li", {},
            el("img", { src: head(c.name, 48), alt: "", width: 44, height: 44, loading: "lazy" }),
            el("div", {}, el("b", { text: c.name }), c.slogan ? el("span", { class: "slogan", text: `“${c.slogan}”` }) : null,
              el("span", { class: "bar" }, el("i", { "data-w": String(phase === "voting" ? (total ? Math.round(((c.votes ?? 0) / total) * 100) : 0) : Math.min(100, Math.round(((c.signatures ?? 0) / needed) * 100))) }))),
            el("span", { class: "count", text: phase === "voting" ? `${fmt(c.votes ?? 0)} votes` : `${fmt(c.signatures ?? 0)}/${fmt(needed)}` }))))
        : phase !== "none" ? el("p", { class: "muted", text: "No candidates yet. Be the first: /mayor run <slogan>" }) : null,
      phase === "voting" ? el("p", { class: "muted small", style: "margin:12px 0 0", text: "Vote in game with /mayor vote <name>, or in Discord #town-hall." }) : null);
    requestAnimationFrame(() => setTimeout(() => $$(".bar i[data-w]", target).forEach((i) => (i.style.width = `${i.dataset.w}%`)), 60));
    tick();
  }
  function showHomeBoard(town) {
    const b = $("[data-home-board]");
    if (!b) return;
    const phase = town?.election?.phase;
    b.hidden = !phase || phase === "none";
    if (!b.hidden) { electionBoard(b, town, true); b.style.marginBottom = "16px"; }
  }

  function showFeed(feed) {
    $$("[data-feed-list]").forEach((list) => {
      if (!feed?.length || same(list, feed)) return;
      fill(list, feed.slice(0, list.closest(".page") ? 20 : 8).map((f) => el("li", {},
        el("time", { text: new Date(f.t).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" }) }),
        el("span", { class: `k-${f.kind}`, text: f.text }))));
    });
  }

  function showStrip(server, discord, town) {
    const strip = $("[data-strip]");
    if (!strip) return;
    const items = [];
    const it = (...kids) => el("span", { class: "strip-item" }, ...kids);
    if (server) items.push(it(el("span", { class: `dot${server.online ? " live" : ""}` }), server.online ? el("b", { text: `${fmt(server.players ?? 0)} playing` }) : "Server offline right now"));
    if (Date.now() < launch) items.push(it("Season 1 opens ", el("b", { text: $("[data-launch-short]")?.textContent || "1 Jan" })));
    if (discord?.members) items.push(it(el("b", { text: fmt(discord.members) }), " on Discord"));
    items.push(it("Mayor: ", el("b", { class: "gold", text: town?.mayor?.name || "up for grabs" })));
    const active = town?.rules?.filter((r) => r.status === "active").map((r) => r.name);
    if (active?.length) items.push(it("In force: ", el("b", { text: active.join(", ") })));
    const vetoed = town?.rules?.filter((r) => r.status === "vetoed").map((r) => r.name);
    if (vetoed?.length) items.push(it("Vetoed: ", el("b", { text: vetoed.join(", ") })));
    const drop = nextLawDrop();
    if (drop) items.push(it("Next law ", el("b", { text: localTime(drop) })));
    const evName = $("[data-event-name]")?.textContent;
    if (evName) items.push(it("Saturday: ", el("b", { text: evName })));
    if (live.feed?.[0]) items.push(it(el("b", { text: live.feed[0].text })));
    fill(strip, items, items.map((n) => { const c = n.cloneNode(true); c.setAttribute("aria-hidden", "true"); return c; }));
  }

  function showOnline(server) {
    const wrap = $("[data-online]");
    if (!wrap || !server?.online || !server.list?.length) return;
    fill(wrap, server.list.map((name) => el("div", {}, el("img", { src: head(name, 48), alt: "", width: 48, height: 48, loading: "lazy" }), el("span", { text: name }))));
  }

  const STAT = { playtime: "Hours played", kills: "Mob kills", pvp: "Player kills", mined: "Blocks mined", walked: "Km walked", deaths: "Deaths", money: "Richest" };
  const statValue = (stat, v) => (stat === "playtime" ? `${fmt(Math.round(v / 60))}h` : stat === "money" ? `$${fmt(v)}` : fmt(v));
  let lbStat = null;
  function showTop(top) {
    const tabs = $("[data-lb-tabs]"), list = $("[data-lb]");
    if (!tabs || !list) return;
    const boards = Object.entries(top || {}).filter(([, rows]) => rows?.length);
    if (!boards.length) return;
    if (!lbStat || !top[lbStat]?.length) lbStat = boards[0][0];
    const draw = () => {
      fill(tabs, boards.map(([k]) => { const b = el("button", { type: "button", role: "tab", "aria-selected": String(k === lbStat), text: STAT[k] ?? k }); b.addEventListener("click", () => { lbStat = k; draw(); }); return b; }));
      const rows = top[lbStat];
      const max = Math.max(...rows.map((r) => r.value), 1);
      fill(list, rows.map((r, i) => el("li", {},
        el("span", { class: "pos", text: String(i + 1) }), el("img", { src: head(r.name, 40), alt: "", width: 36, height: 36, loading: "lazy" }),
        el("span", { class: "who", text: r.name }), el("span", { class: "val", text: statValue(lbStat, r.value) }),
        el("span", { class: "lbar" }, el("i", { "data-w": String(Math.round((r.value / max) * 100)) })))));
      requestAnimationFrame(() => setTimeout(() => $$(".lbar i", list).forEach((i) => (i.style.width = `${i.dataset.w}%`)), 40));
    };
    draw();
  }

  function showSeason() {
    const n = $("[data-season-left]");
    if (!n || !seasonEnd) return;
    const start = Number.isNaN(launch) ? 0 : launch;
    if (Date.now() < start) { n.textContent = String(left(start - Date.now()).d); $("[data-season-sub]").textContent = "days until Season 1"; }
    else { n.textContent = String(left(seasonEnd - Date.now()).d); $("[data-season-sub]").textContent = `days left in ${D.season.name}`; }
  }

  // ---- Town Hall page ------------------------------------------------------------------------------------------------
  function renderTownHall(data) {
    const town = data.town;
    $("[data-town-empty]").hidden = !!town;
    if (!town) return;
    const m = town.mayor;
    const mayorBox = $("[data-town-mayor]");
    mayorBox.hidden = false;
    if (m) {
      const max = m.vetoesMax ?? 2, leftV = m.vetoesLeft ?? max;
      fill(mayorBox,
        el("img", { class: "mayor-head", src: head(m.name, 96), alt: "", width: 84, height: 84 }),
        el("div", {},
          el("p", { class: "eyebrow", text: town.month ? `Mayor · ${monthName(town.month)}` : "Mayor" }),
          el("h2", { class: "mayor-name", text: m.name }),
          el("div", { class: "vetoes", "aria-label": `${leftV} of ${max} vetoes left` },
            Array.from({ length: max }, (_, i) => el("span", { class: i < leftV ? "veto" : "veto used", title: i < leftV ? "Veto ready" : "Veto used" })),
            el("span", { class: "veto-text", text: `${leftV} of ${max} vetoes left` }))));
    } else {
      fill(mayorBox, el("div", {}, el("p", { class: "eyebrow", text: "Mayor" }), el("h2", { class: "mayor-name", text: "No mayor yet" }),
        el("p", { class: "muted", text: `Anyone can run. Get ${T.signaturesNeeded ?? 5} signatures in game to get on the ballot.` })));
    }

    const elBox = $("[data-town-election]");
    elBox.hidden = false;
    electionBoard(elBox, town, false);

    const r = town.recall;
    const recallBox = $("[data-town-recall]");
    recallBox.hidden = !r?.active;
    if (r?.active) {
      const pct = r.needed ? Math.min(100, Math.round(((r.signatures ?? 0) / r.needed) * 100)) : 0;
      fill(recallBox,
        el("h2", { text: "⚠ Recall in progress" }),
        el("p", { text: r.phase === "voting" ? `Enough players signed. The server is voting on removing the mayor.${typeof r.yes === "number" ? ` Remove: ${fmt(r.yes)} · Keep: ${fmt(r.no ?? 0)}.` : ""}` : `Players are signing a petition to remove the mayor: ${fmt(r.signatures ?? 0)} of ${fmt(r.needed ?? 0)} signatures.` }),
        r.phase !== "voting" ? el("span", { class: "bar" }, el("i", { style: `width:${pct}%` })) : null,
        r.endsAt ? el("p", { class: "muted" }, el("span", { "data-ends": String(r.endsAt) })) : null);
    }

    const groups = [["active", "In force this month"], ["voting", "On the ballot"], ["upcoming", "Coming up (the mayor can still veto)"], ["vetoed", "Vetoed by the mayor"]];
    const rulesBox = $("[data-town-rules]");
    rulesBox.hidden = false;
    const rules = town.rules ?? [];
    if (!same(rulesBox, rules)) fill(rulesBox, el("h2", { text: "Laws this month" }), rules.length ? null : el("p", { class: "muted", text: "No laws drawn yet." }),
      groups.map(([status, title]) => { const items = rules.filter((x) => x.status === status); return items.length ? el("div", { class: "rule-group" }, el("h3", { text: title }), el("ul", { class: "rules" }, items.map(ruleItem))) : null; }));

    const sugBox = $("[data-town-suggestions]");
    const sug = town.suggestions ?? [];
    sugBox.hidden = sug.length === 0;
    fill(sugBox, el("h2", { text: "Player ideas" }), el("ul", { class: "suggestions" }, sug.map((s) => el("li", {}, el("span", {}, el("b", { text: s.name }), s.by ? el("span", { class: "muted", text: ` by ${s.by}` }) : null), el("span", { class: "count", text: `▲ ${fmt(s.votes ?? 0)}` })))));

    const v = data.vote;
    const voteBox = $("[data-town-vote]");
    voteBox.hidden = !v?.open;
    if (v?.open) {
      const sum = (v.tally ?? []).reduce((a, b) => a + b, 0);
      fill(voteBox, el("h2", { text: "Open vote" }),
        el("ul", { class: "candidates" }, v.options.map((o, i) => el("li", { style: "grid-template-columns:minmax(0,1fr) auto" },
          el("div", {}, el("b", { text: o }), el("span", { class: "bar" }, el("i", { style: `width:${sum ? Math.round(((v.tally[i] ?? 0) / sum) * 100) : 0}%` }))),
          el("span", { class: "count", text: `${fmt(v.tally[i] ?? 0)} votes` })))),
        el("p", { class: "muted", text: "Vote in game with /veto, or with the buttons in our Discord." }));
    }
  }
  function monthName(ym) { const [y, mo] = ym.split("-").map(Number); return y && mo ? new Date(y, mo - 1, 1).toLocaleDateString("en-GB", { month: "long", year: "numeric" }) : ym; }

  // ---- Minecraft chat: press T (or /) anywhere -------------------------------------------------------------------------
  const chat = el("div", { class: "chat", "aria-live": "polite" });
  const log = el("div", { class: "chat-log" });
  const input = el("input", { type: "text", "aria-label": "Chat command", placeholder: "Type a command, like /mayor", maxlength: "40", autocomplete: "off", spellcheck: "false", enterkeyhint: "send" });
  const close = el("button", { type: "button", class: "x", "aria-label": "Close chat", text: "Esc" });
  const form = el("form", {}, input, close);
  const suggest = el("div", { class: "suggest" });
  chat.append(log, form);
  document.body.append(chat);
  const c = (cls, text) => el("span", { class: cls, text });
  const say = (...parts) => { log.append(el("p", {}, ...parts)); while (log.children.length > 8) log.firstChild.remove(); };
  const go = (href) => { say(c("mc-grey", "Taking you there…")); setTimeout(() => (location.href = href), 350); };
  const SECRET = Object.create(null);
  const COMMANDS = {
    "/help": () => say(c("mc-gold", "Commands: "), Object.keys(COMMANDS).join(" ")),
    "/ip": () => { say("Join at ", c("mc-aqua", cfg.serverAddress), " (Java, latest version)"); copyIp(null); },
    "/join": () => say("1. Copy ", c("mc-aqua", cfg.serverAddress), " 2. Multiplayer → Add Server 3. Non-premium: ", c("mc-aqua", "/register <password>")),
    "/discord": () => { say(c("mc-blue", cfg.discordUrl.replace("https://", "")), live.discord?.members ? ` · ${fmt(live.discord.members)} members` : ""); window.open(cfg.discordUrl, "_blank", "noopener"); },
    "/mayor": () => { const m = state.town?.mayor; say(c("mc-gold", m ? `[Mayor] ${m.name}` : "[Mayor] nobody yet"), m ? ` · ${vetoText(m)}` : ` · run with /mayor run <slogan> from the ${ord(T.nominationsDay || 22)}`); },
    "/laws": () => { const rules = state.town?.rules; if (!rules?.length) { say(c("mc-grey", "No laws yet. The deck has "), c("mc-aqua", `${D.rules.length} laws`), c("mc-grey", ": /town to see them")); return; } rules.slice(0, 5).forEach((r) => say(c(r.status === "vetoed" ? "mc-red" : r.kind === "good" ? "mc-green" : "mc-gold", `${r.status === "vetoed" ? "✖" : "✔"} ${r.name}`), c("mc-grey", ` (${r.status})`))); },
    "/next": () => { const d = nextLawDrop(); say("Next law drops ", c("mc-aqua", d ? localTime(d) : "soon"), d ? ` (in ${span(d - Date.now())})` : ""); },
    "/event": () => say(c("mc-gold", `Saturday: ${$("[data-event-name]")?.textContent || D.events?.rotation?.[0]?.name || "event"}`), " at 7 PM Amman, /warp events"),
    "/online": () => { const s = state.server; say(s?.online ? c("mc-green", `${fmt(s.players)} online`) : c("mc-red", "Server offline"), s?.list?.length ? `: ${s.list.slice(0, 10).join(", ")}` : ""); },
    "/launch": () => say("Season 1 opens ", c("mc-aqua", note?.textContent || "1 January"), Date.now() < launch ? ` (in ${span(launch - Date.now())})` : ""),
    "/snow": () => { snowOn = !snowOn; if (!snowOn) scenes.forEach((s) => s.clear()); say(c("mc-aqua", snowOn ? "Snow on." : "Snow off.")); },
    "/town": () => go("town.html"), "/live": () => go("live.html"), "/guide": () => go("guide.html"), "/rules": () => go("rules.html"), "/apply": () => go("apply.html"), "/vote": () => go("index.html#vote"),
  };
  fill(suggest, ["/help", "/ip", "/mayor", "/laws", "/next", "/event", "/discord"].map((k) => { const b = el("button", { type: "button", text: k }); b.addEventListener("click", () => run(k)); return b; }));
  chat.append(suggest);
  suggest.hidden = true;
  const hist = [];
  let hp = 0;
  function run(raw) {
    const v = raw.trim().toLowerCase().replace(/\s+/g, " ");
    if (!v) return;
    hist.push(v); hp = hist.length;
    say(c("mc-grey", "<you> "), v);
    const fn = COMMANDS[v.split(" ")[0]] || (v.startsWith("/") ? SECRET[v.split(" ")[0].slice(1)] : null);
    if (fn) fn(); else if (v.startsWith("/")) say(c("mc-red", "Unknown command. Try /help")); else say(c("mc-aqua", "Nobody can hear you here. Join the server and say it there!"));
  }
  const openChat = (prefix = "") => { chat.classList.add("open"); suggest.hidden = false; input.value = prefix; input.focus(); if (!log.children.length) say(c("mc-gold", "[Veto] "), "This is the website's chat. Type ", c("mc-aqua", "/help")); };
  const closeChat = () => { chat.classList.remove("open"); suggest.hidden = true; input.blur(); };
  form.addEventListener("submit", (e) => { e.preventDefault(); run(input.value); input.value = ""; });
  close.addEventListener("click", closeChat);
  input.addEventListener("keydown", (e) => {
    if (e.key === "Escape") closeChat();
    else if (e.key === "ArrowUp" && hist.length) { hp = Math.max(0, hp - 1); input.value = hist[hp]; e.preventDefault(); }
    else if (e.key === "ArrowDown" && hist.length) { hp = Math.min(hist.length, hp + 1); input.value = hist[hp] ?? ""; e.preventDefault(); }
    else if (e.key === "Tab" && input.value) { const m = Object.keys(COMMANDS).find((k) => k.startsWith(input.value.toLowerCase())); if (m) { input.value = m; e.preventDefault(); } }
  });
  $$("[data-chat-open]").forEach((b) => b.addEventListener("click", () => { links?.classList.remove("open"); toggle?.setAttribute("aria-expanded", "false"); openChat("/"); }));
  addEventListener("keydown", (e) => {
    const typing = /^(INPUT|TEXTAREA|SELECT)$/.test(document.activeElement?.tagName) || document.activeElement?.isContentEditable;
    if (typing || e.ctrlKey || e.metaKey || e.altKey) return;
    if (e.key === "t" || e.key === "T") { e.preventDefault(); openChat(); }
    else if (e.key === "/") { e.preventDefault(); openChat("/"); }
  });

  // ---- Little extras: progress bar, back to top ------------------------------------------------------------
  const bar = el("div", { class: "progress", "aria-hidden": "true" });
  const up = el("button", { type: "button", class: "to-top", "aria-label": "Back to top", text: "↑" });
  document.body.append(bar, up);
  up.addEventListener("click", () => scrollTo({ top: 0, behavior: calm ? "auto" : "smooth" }));
  const onScrollUi = () => {
    const max = document.documentElement.scrollHeight - innerHeight;
    bar.style.transform = `scaleX(${max > 0 ? Math.min(1, scrollY / max) : 0})`;
    up.classList.toggle("show", scrollY > innerHeight * 1.2);
  };
  addEventListener("scroll", onScrollUi, { passive: true });
  onScrollUi();

  // ---- Easter eggs ------------------------------------------------------------------------------------------------
  // Each one pops a Minecraft-style "Advancement Made!" toast. Found ones are remembered in this browser only.
  const EGGS = {
    konami: ["Mayor of Cheats", "Entered the Konami code"],
    logo: ["Spin Doctor", "Spun the logo"],
    moon: ["Moonstruck", "Clicked the moon"],
    sleigh: ["Caught Santa", "Clicked the sleigh"],
    mayor: ["Campaign Season", "Typed MAYOR on the keyboard"],
    creeper: ["That's a Nice Website", "Ran /creeper"],
    op: ["Nice Try", "Asked for op"],
    presents: ["Present Hunter", "Found every hidden present"],
  };
  const store = (key, fallback) => { try { return JSON.parse(localStorage.getItem(key)) ?? fallback; } catch { return fallback; } };
  const save = (key, v) => { try { localStorage.setItem(key, JSON.stringify(v)); } catch { /* private mode */ } };
  const found = new Set(store("veto-eggs", []));
  const advQueue = [];
  let advBusy = false;
  function advancement(title, sub, icon = "★") {
    advQueue.push([title, sub, icon]);
    if (advBusy) return;
    const next = () => {
      const item = advQueue.shift();
      if (!item) { advBusy = false; return; }
      advBusy = true;
      const t = el("div", { class: "adv", role: "status" }, el("i", { text: item[2] }), el("div", {}, el("b", { text: "Advancement Made!" }), item[0], el("br"), el("small", { text: item[1] })));
      document.body.append(t);
      requestAnimationFrame(() => requestAnimationFrame(() => t.classList.add("show")));
      setTimeout(() => { t.classList.remove("show"); setTimeout(() => { t.remove(); next(); }, 450); }, 3600);
    };
    next();
  }
  function egg(id, icon) {
    const [title, how] = EGGS[id];
    const isNew = !found.has(id);
    found.add(id);
    save("veto-eggs", [...found]);
    advancement(title, isNew ? `${how} · secrets ${found.size}/${Object.keys(EGGS).length}` : how, icon);
  }
  function stamp(text = "VETOED") {
    if (calm) return toast(text);
    const s = el("div", { class: "stamp-big", "aria-hidden": "true", text });
    document.body.append(s);
    const shaker = $("main") || document.body;
    setTimeout(() => shaker.classList.add("shake"), 300);
    setTimeout(() => shaker.classList.remove("shake"), 800);
    setTimeout(() => s.remove(), 2400);
  }
  function confetti(colors = ["#FFD54F", "#4FC3F7", "#D62839", "#7EE2A8", "#fff"]) {
    if (calm) return;
    const cv = el("canvas", { class: "fx", "aria-hidden": "true" });
    document.body.append(cv);
    const ctx = cv.getContext("2d");
    cv.width = innerWidth; cv.height = innerHeight;
    const parts = Array.from({ length: 140 }, (_, i) => ({ x: Math.random() * innerWidth, y: -20 - Math.random() * innerHeight * 0.6, vy: 2 + Math.random() * 4, vx: (Math.random() - 0.5) * 2, r: Math.random() * 6, s: 5 + Math.random() * 6, c: colors[i % colors.length] }));
    let frames = 0;
    const go = () => {
      ctx.clearRect(0, 0, cv.width, cv.height);
      for (const p of parts) { p.y += p.vy; p.x += p.vx; p.r += 0.05; ctx.save(); ctx.translate(p.x, p.y); ctx.rotate(p.r); ctx.fillStyle = p.c; ctx.fillRect(-p.s / 2, -p.s / 2, p.s, p.s); ctx.restore(); }
      if (++frames < 240) requestAnimationFrame(go); else cv.remove();
    };
    go();
  }

  // Konami code, and typing MAYOR
  const KONAMI = ["ArrowUp", "ArrowUp", "ArrowDown", "ArrowDown", "ArrowLeft", "ArrowRight", "ArrowLeft", "ArrowRight", "b", "a"];
  let keys = [];
  addEventListener("keydown", (e) => {
    if (/^(INPUT|TEXTAREA|SELECT)$/.test(document.activeElement?.tagName)) return;
    keys = [...keys, e.key.length === 1 ? e.key.toLowerCase() : e.key].slice(-10);
    if (keys.join() === KONAMI.join()) { keys = []; stamp(); egg("konami", "⌨"); }
    if (keys.slice(-5).join("") === "mayor") { keys = []; confetti(["#FFD54F", "#C9A227", "#fff"]); egg("mayor", "♛"); }
  });

  // Click the logo 5 times
  let logoClicks = 0, logoTimer;
  $$(".nav .brand").forEach((a) => a.addEventListener("click", (e) => {
    const samePage = new URL(a.href, location.href).pathname === location.pathname || (here === "index.html" && /index\.html$|\/$/.test(a.href));
    if (!samePage) return;
    e.preventDefault();
    clearTimeout(logoTimer);
    logoTimer = setTimeout(() => (logoClicks = 0), 1500);
    if (++logoClicks >= 5) {
      logoClicks = 0;
      const img = $(".logo img", a);
      img.classList.remove("spin"); void img.offsetWidth; img.classList.add("spin");
      egg("logo", "⟳");
    } else if (logoClicks === 1) scrollTo({ top: 0, behavior: calm ? "auto" : "smooth" });
  }));

  // The moon, Santa's sleigh and one hidden present per page
  const MOON = '<svg viewBox="0 0 16 16" shape-rendering="crispEdges"><rect x="4" y="1" width="8" height="14" fill="#EAF6FF"/><rect x="1" y="4" width="14" height="8" fill="#EAF6FF"/><rect x="2" y="2" width="12" height="12" fill="#EAF6FF"/><rect x="5" y="4" width="3" height="3" fill="#BFE9FF"/><rect x="10" y="8" width="2" height="2" fill="#BFE9FF"/><rect x="6" y="10" width="2" height="2" fill="#BFE9FF"/><rect x="11" y="4" width="1" height="1" fill="#BFE9FF"/></svg>';
  const SUN = '<svg viewBox="0 0 16 16" shape-rendering="crispEdges"><rect x="7" y="0" width="2" height="2" fill="#FFD54F"/><rect x="7" y="14" width="2" height="2" fill="#FFD54F"/><rect x="0" y="7" width="2" height="2" fill="#FFD54F"/><rect x="14" y="7" width="2" height="2" fill="#FFD54F"/><rect x="2" y="2" width="2" height="2" fill="#FFD54F"/><rect x="12" y="2" width="2" height="2" fill="#FFD54F"/><rect x="2" y="12" width="2" height="2" fill="#FFD54F"/><rect x="12" y="12" width="2" height="2" fill="#FFD54F"/><rect x="5" y="3" width="6" height="10" fill="#FFC107"/><rect x="3" y="5" width="10" height="6" fill="#FFC107"/><rect x="4" y="4" width="8" height="8" fill="#FFC107"/><rect x="5" y="5" width="4" height="3" fill="#FFE082"/></svg>';
  const SLEIGH = '<svg viewBox="0 0 120 30" shape-rendering="crispEdges" fill="#071a33"><path d="M2 14h10l4-4h4v4h6l2 4H8z"/><path d="M28 16h10l4-4h4v4h6l2 4H34z"/><rect x="18" y="5" width="2" height="6"/><rect x="44" y="7" width="2" height="6"/><path d="M60 22h40l6-6v-6h-6v4H70v-6h-6v8h-4z"/><rect x="58" y="24" width="50" height="2"/><rect x="76" y="2" width="10" height="10"/><rect x="78" y="0" width="6" height="3" fill="#D62839"/><path d="M2 18 L60 20" stroke="#071a33" stroke-width="1"/></svg>';
  $$("[data-scene]:not([data-scene=end])").forEach((scene) => {
    const moon = el("button", { type: "button", class: "moon" });
    moon.innerHTML = MOON.replace("<svg", '<svg class="luna"') + SUN.replace("<svg", '<svg class="sun"');
    const label = () => moon.setAttribute("aria-label", day() ? "The sun" : "The moon");
    label(); addEventListener("veto:theme", label);
    moon.addEventListener("click", () => { scenes.find((s) => s.scene === scene)?.shower(); egg("moon", day() ? "☀" : "☾"); });
    scene.append(moon);
    if (festive && scene.classList.contains("scene") && !scene.classList.contains("mini") && !calm) {
      const sleigh = el("button", { type: "button", class: "sleigh", "aria-label": "Santa's sleigh" });
      sleigh.innerHTML = SLEIGH;
      sleigh.addEventListener("click", () => { sleigh.style.animationPlayState = "paused"; confetti(["#D62839", "#fff", "#1F7A4D", "#FFD54F"]); egg("sleigh", "🎅"); setTimeout(() => (sleigh.style.animationPlayState = "running"), 1200); });
      sleigh.addEventListener("animationend", () => sleigh.classList.remove("fly"));
      scene.append(sleigh);
      const fly = () => { if (!document.hidden && !sleigh.classList.contains("fly")) { void sleigh.offsetWidth; sleigh.classList.add("fly"); } };
      setTimeout(fly, 7000);
      setInterval(fly, 45000);
    }
  });

  const PRESENT = '<svg viewBox="0 0 12 12" shape-rendering="crispEdges"><rect x="1" y="4" width="10" height="8" fill="#D62839"/><rect x="0" y="3" width="12" height="3" fill="#E04454"/><rect x="5" y="3" width="2" height="9" fill="#FFD54F"/><rect x="3" y="1" width="2" height="2" fill="#FFD54F"/><rect x="7" y="1" width="2" height="2" fill="#FFD54F"/></svg>';
  const PRESENT_SPOTS = { "index.html": ["#ranks", "right:6%;top:40px"], "town.html": ["[data-scene]", "right:20%;bottom:14px"], "live.html": [".footer", "left:46%;top:18px"], "guide.html": ["#ranks", "right:14px;bottom:10px"], "rules.html": ["[data-scene]", "left:56%;bottom:10px"] };
  const presents = new Set(store("veto-presents", []));
  const spot = PRESENT_SPOTS[here];
  const holder = spot && $(spot[0]);
  if (holder && !presents.has(here)) {
    if (getComputedStyle(holder).position === "static") holder.style.position = "relative";
    const p = el("button", { type: "button", class: "present", style: spot[1], "aria-label": "A hidden present" });
    p.innerHTML = PRESENT;
    p.addEventListener("click", () => {
      presents.add(here);
      save("veto-presents", [...presents]);
      p.classList.add("found");
      setTimeout(() => p.remove(), 500);
      const n = presents.size, all = Object.keys(PRESENT_SPOTS).length;
      if (n >= all) { confetti(); egg("presents", "🎁"); }
      else advancement(`Present ${n} of ${all}`, "One is hidden on every page. In game, find them all for $5,000.", "🎁");
    });
    holder.append(p);
  }

  // Secret chat commands (not in /help)
  Object.assign(COMMANDS, {});
  SECRET.op = SECRET.sudo = () => { say(c("mc-red", "You are not op. Nice try.")); egg("op", "⛔"); };
  SECRET.creeper = () => { say(c("mc-green", "Sssssss…")); setTimeout(() => { stamp("BOOM"); egg("creeper", "💥"); }, 1200); };
  SECRET.herobrine = () => say(c("mc-grey", "Removed Herobrine."));
  SECRET.veto = () => { stamp(); say(c("mc-gold", "Only the mayor can veto. Run on the 22nd!")); };
  SECRET.secrets = () => say(c("mc-gold", `Secrets found: ${found.size}/${Object.keys(EGGS).length}`), c("mc-grey", ` · presents ${presents.size}/${Object.keys(PRESENT_SPOTS).length}`));
  SECRET.gamemode = () => say(c("mc-red", "Unknown or incomplete command. This is a website."));

  console.log("%cVETO SMP%c\nCurious? The whole site is open source: https://github.com/DrizeFrize0/veto-smp\nPsst: try the Konami code, or press T and type /secrets.", "font:28px 'Lilita One',sans-serif;color:#4FC3F7;text-shadow:2px 2px 0 #0B3B66", "font:13px monospace;color:#1565C0");
})();
