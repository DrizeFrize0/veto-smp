# Landing page

Plain HTML, CSS and JS. No build step. Hosted on Cloudflare Pages at vetosmp.net.

Look: **Polar Night** (picked by jado, 11 Dec 2026): a night sky with aurora, blocky mountains and snow on every page,
ice-white content, the brand colours from `brand/BRAND-KIT.txt`. Press **T** on any page for the Minecraft-style chat.

| File | What it is |
| --- | --- |
| `config.js` | Server address, Discord link, launch time, Christmas switch. **The only file to edit by hand for launch.** |
| `data.js` | **Generated.** Every law in the deck, town timings, the event rotation, ranks and vote sites, read from the server's `config.yml` and `info.txt`. Don't edit: run `python3 site/build_guide.py` |
| `index.html` | Home: night scene with IP + countdown + live card, live strip, how Veto works + the "veto it yourself" game, the month timeline, live Town Hall (results board, server feed), next event, ranks, features, how to join, Discord, voting, FAQ |
| `town.html` | Town Hall: mayor + vetoes left, election results board, recall, laws this month (vetoed ones get stamped), player ideas, every law in the deck |
| `live.html` | Live stats: server and Discord numbers, who's online (heads), leaderboards (tabs), the server feed |
| `guide.html` | **Generated** from `infra/server/essentials/info.txt` (the in-game `/info` pages) |
| `rules.html`, `apply.html`, `404.html` | Rules, staff applications, "Lost in the snow" |
| `style.css` | Look. Brand colours are the variables at the top. |
| `main.js` | Night scene, chat (T), countdowns, the veto game, the month timeline, live data, Town Hall, leaderboards |
| `build_guide.py` | Writes `guide.html` and `data.js`, and copies the shared head, header and footer into every page (between the `<!-- site:... -->` markers). CI runs it with `--check` |
| `../functions/api/live.js` | Cloudflare Pages Function at `/api/live`. The bot POSTs a snapshot, the pages GET it. Also asks Discord for the member count |
| `_headers` | Security and cache headers for Cloudflare |
| `robots.txt`, `sitemap.xml` | Help Google find the site. Add new pages to the sitemap |

To change the nav or footer, edit `header()` / `footer()` in `build_guide.py`, then run it.

## Add a changelog entry (1 minute)

Open `site/changelog.json` and add one line at the top of `entries`:

```json
{ "date": "2026-12-12", "tag": "new", "title": "Short title", "text": "One or two plain sentences a player understands." },
```

`tag` is `new`, `changed`, `fixed` or `removed`. The page groups entries by date itself. Write for players: no code, file names or PR numbers. Merge to main and Cloudflare publishes it.

## Preview locally

`python3 -m http.server -d site 8000`, then open http://localhost:8000. (Opening the file directly works too, minus live data.)

## One-time Cloudflare setup (about 10 minutes)

1. Make a free account at https://dash.cloudflare.com.
2. **Add your domain** `vetosmp.net` to Cloudflare. It gives you 2 nameservers. Put them in your domain registrar's settings (where you bought the domain). This takes up to a few hours to switch over.
3. **Workers & Pages → Create → Pages → Connect to Git**, then pick `DrizeFrize0/veto-smp`.
4. Build settings: Framework **None**, build command **empty**, output directory **`site`**. Save and deploy.
5. In the Pages project, **Custom domains → Set up a domain**, enter `vetosmp.net`, and do it again for `www.vetosmp.net`.
6. For the Minecraft address, add a DNS record in Cloudflare: Type **A**, Name **play**, IPv4 **your Oracle VM's public IP**, Proxy status **DNS only (grey cloud)**. Players can then join with `play.vetosmp.net`.

After that, every push to `main` updates the site within a minute.

## Security headers

`site/_headers` tells browsers which scripts, fonts, images and servers our pages may use (a Content-Security-Policy). Anything else is blocked. So when you:

- **edit or add an inline `<script>`**: run `node --test tests/site/headers.test.mjs`. It prints the new hash to put in `script-src`. Code in `main.js` needs nothing.
- **use a new outside host** (font, image, API): add it to the right line there, and to the test.

## Live data (5 minutes, after the site is up)

The pages show players online (and who), Discord members, the mayor, laws, the election, leaderboards and a feed of public events (joins, votes, new laws, vetoes, elections; never chat or staff events). The flow:

```
VetoCore (game) --> bot (every minute) --POST--> vetosmp.net/api/live --GET--> the pages
                                     Discord invite counts ----^
```

1. Make a token on the Pi: `openssl rand -hex 32`. Copy it.
2. Cloudflare: **Workers & Pages → KV → Create namespace**, name it `veto-live`.
3. Pages project → **Settings → Bindings → Add → KV namespace**: variable name `LIVE`, namespace `veto-live`.
4. Pages project → **Settings → Variables and secrets → Add**: type **Secret**, name `SITE_PUSH_TOKEN`, value = the token. Redeploy.
5. On the Pi, in `bot/.env`: `SITE_PUSH_TOKEN=<the same token>`, then `docker compose up -d --build`.
6. Check: https://vetosmp.net/api/live shows `"server"` within 2 minutes. The bot log says `Website sync on`.

Without steps 2-5 the site still works: Discord numbers come straight from Discord, and server status from the public ping.

## Launch-day check (2 minutes)

- [ ] https://vetosmp.net loads on phone and laptop, countdown shows the right time
- [ ] Copy-address button copies `play.vetosmp.net`
- [ ] Discord buttons open the invite, and the invite hasn't expired (Discord: invite settings, "Expire after: Never")
- [ ] https://vetosmp.net/pack/VetoSMP.zip downloads (the server needs it for the resource pack)
- [ ] https://vetosmp.net/api/live shows `server` and `discord`, and the Town Hall shows the mayor
- [ ] https://vetosmp.net/nope shows the "Lost in the snow" page
- [ ] Share the link in a Discord DM: the preview card shows the logo image
