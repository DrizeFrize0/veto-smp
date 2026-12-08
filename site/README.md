# Landing page

Plain HTML, CSS and JS. No build step. Hosted on Cloudflare Pages at vetosmp.net.

| File | What it is |
| --- | --- |
| `config.js` | Server address, Discord link, launch time, Christmas switch. **The only file to edit for launch.** |
| `index.html` | The home page: mayor pitch, live tiles (players, Discord, mayor), rules preview, top players |
| `town.html` | Town Hall: live mayor, vetoes left, election, recall, this month's rules, suggestions |
| `apply.html` | How to apply for staff (the form itself is in Discord #apply) |
| `rules.html` | Season 1 rules |
| `style.css` | Look. Brand colours are the variables at the top. |
| `main.js` | Copy-address button, countdowns, live data, Town Hall, Christmas snow |
| `../functions/api/live.js` | Cloudflare Pages Function at `/api/live`. The bot POSTs a snapshot, the pages GET it. Also asks Discord for the member count |
| `_headers` | Security and cache headers for Cloudflare |
| `404.html` | Shown for any missing page (Cloudflare Pages uses it automatically) |
| `robots.txt`, `sitemap.xml` | Help Google find the site. Add new pages to the sitemap |

## Preview locally

Open `site/index.html` in a browser. That's it.

## One-time Cloudflare setup (about 10 minutes)

1. Make a free account at https://dash.cloudflare.com.
2. **Add your domain** `vetosmp.net` to Cloudflare. It gives you 2 nameservers. Put them in your domain registrar's settings (where you bought the domain). This takes up to a few hours to switch over.
3. **Workers & Pages → Create → Pages → Connect to Git**, then pick `DrizeFrize0/veto-smp`.
4. Build settings: Framework **None**, build command **empty**, output directory **`site`**. Save and deploy.
5. In the Pages project, **Custom domains → Set up a domain**, enter `vetosmp.net`, and do it again for `www.vetosmp.net`.
6. For the Minecraft address, add a DNS record in Cloudflare: Type **A**, Name **play**, IPv4 **your Oracle VM's public IP**, Proxy status **DNS only (grey cloud)**. Players can then join with `play.vetosmp.net`.

After that, every push to `main` updates the site within a minute.

## Live data (5 minutes, after the site is up)

The pages show players online, Discord members, the mayor, votes and top players. The flow:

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
