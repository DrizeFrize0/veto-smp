(() => {
  const cfg = window.VETO || {};

  // Discord links and the server address come from config.js.
  document.querySelectorAll("[data-discord]").forEach((a) => {
    a.href = cfg.discordUrl;
    a.target = "_blank";
    a.rel = "noopener";
  });
  document.querySelectorAll("[data-ip]").forEach((el) => (el.textContent = cfg.serverAddress));

  // Click the address to copy it.
  const ipButton = document.querySelector("[data-copy-ip]");
  const hint = document.querySelector("[data-ip-hint]");
  ipButton?.addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText(cfg.serverAddress);
      hint.textContent = "Copied! Paste it in Multiplayer → Add Server";
    } catch {
      hint.textContent = "Select and copy the address above";
    }
    ipButton.classList.add("copied");
    setTimeout(() => {
      hint.textContent = "Click to copy";
      ipButton.classList.remove("copied");
    }, 2500);
  });

  // Countdown to launch. After launch it hides itself.
  const launch = new Date(cfg.launchAt).getTime();
  const box = document.querySelector("[data-countdown]");
  const note = document.querySelector("[data-launch-note]");
  const pad = (n) => String(n).padStart(2, "0");
  function tick() {
    const left = launch - Date.now();
    if (!box || Number.isNaN(launch)) return;
    if (left <= 0) {
      box.hidden = true;
      note.textContent = "Season 1 is live. Hop on!";
      return;
    }
    const s = Math.floor(left / 1000);
    box.querySelector("[data-d]").textContent = Math.floor(s / 86400);
    box.querySelector("[data-h]").textContent = pad(Math.floor((s % 86400) / 3600));
    box.querySelector("[data-m]").textContent = pad(Math.floor((s % 3600) / 60));
    box.querySelector("[data-s]").textContent = pad(s % 60);
    setTimeout(tick, 1000);
  }
  tick();

  // Live status from mcsrvstat.us (free public API). Refreshes every minute.
  const status = document.querySelector("[data-status]");
  async function checkStatus() {
    if (!status || !cfg.serverAddress || cfg.serverAddress.includes("example.com")) {
      if (status) status.hidden = true;
      return;
    }
    try {
      const res = await fetch(`https://api.mcsrvstat.us/3/${encodeURIComponent(cfg.serverAddress)}`);
      const data = await res.json();
      status.classList.toggle("up", !!data.online);
      status.classList.toggle("down", !data.online);
      status.lastChild.textContent = data.online
        ? ` Online · ${data.players?.online ?? 0}/${data.players?.max ?? "?"} playing`
        : " Offline right now";
    } catch {
      status.hidden = true;
    }
  }
  checkStatus();
  setInterval(checkStatus, 60_000);
})();
