# Landing page

Plain HTML, CSS and JS. No build step. Hosted on Cloudflare Pages at vetosmp.net.

| File | What it is |
| --- | --- |
| `config.js` | Server address, Discord link, launch time. **The only file to edit for launch.** |
| `index.html` | The home page |
| `rules.html` | Season 1 rules |
| `style.css` | Look. Brand colours are the variables at the top. |
| `main.js` | Copy-address button, countdown, live server status (from mcsrvstat.us) |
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

## Launch-day check (2 minutes)

- [ ] https://vetosmp.net loads on phone and laptop, countdown shows the right time
- [ ] Copy-address button copies `play.vetosmp.net`
- [ ] Discord buttons open the invite, and the invite hasn't expired (Discord: invite settings, "Expire after: Never")
- [ ] https://vetosmp.net/pack/VetoSMP.zip downloads (the server needs it for the resource pack)
- [ ] https://vetosmp.net/nope shows the "Lost in the snow" page
- [ ] Share the link in a Discord DM: the preview card shows the logo image
