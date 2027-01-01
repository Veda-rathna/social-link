// Draws the pictures in docs/screenshots/ from the screens that the tests save in app/build/shots/.
// Needs Playwright with Chromium. See docs/BUILD.md.
import fs from 'node:fs'
import path from 'node:path'
import { createRequire } from 'node:module'

const root = path.resolve(import.meta.dirname, '..')
const { chromium } = createRequire(path.join(root, 'tools/x.cjs'))('playwright')
const read = (type, file) => `data:${type};base64,` + fs.readFileSync(path.join(root, file)).toString('base64')
// Name some pictures to draw only those. The screens of the others may then be missing.
const only = process.argv.slice(2)
const shot = name => only.length && !fs.existsSync(path.join(root, `app/build/shots/${name}.png`)) ? '' : `<img src="${read('image/png', `app/build/shots/${name}.png`)}">`

// The same drawing as ic_launcher_foreground.xml.
const icon = `<svg viewBox="18 18 72 72" fill="none" stroke-width="7" stroke-linecap="round"><circle cx="43" cy="36" r="8" fill="#fff"/><circle cx="65" cy="36" r="8" fill="#A9DDCD"/>
<path stroke="#fff" d="M31,66C31,54 36,50 43,50C54,50 54,72 65,72"/><path stroke="#A9DDCD" d="M77,66C77,54 72,50 65,50C61,50 58.4,52.8 56.4,56.4M51.6,65.6C49.6,69.2 47,72 43,72"/></svg>`

const phones = (...names) => `<main class="phones">${names.map(n => `<figure>${shot(n)}</figure>`).join('')}</main>`
// Pictures of the other systems come from the runs at GitHub (artifacts linux-pictures and iphone-pictures), see docs/BUILD.md.
const other = name => `<img src="${read('image/webp', `docs/screenshots/platforms/${name}.webp`)}">`
const tablets = (...names) => `<main class="tablets">${names.map(n => `<figure>${shot(n)}</figure>`).join('')}</main>`
const pictures = {
  hero: `<main class="hero"><div>${icon}<h1>Social Link</h1><p>Remember who to call,<br>and what you talked about.</p></div>${['show_people', 'show_today', 'show_person_dark'].map(n => `<figure>${shot(n)}</figure>`).join('')}</main>`,
  today: phones('show_today', 'today_end', 'filter_menu', 'reminder_edit'),
  people: phones('show_people', 'show_person', 'log_time', 'people_ready'),
  family: phones('show_tree', 'show_tree_sheet', 'show_tree_list', 'show_tree_ocean'),
  dates: phones('show_calendar', 'show_history', 'show_circles', 'show_badge'),
  drive: phones('welcome', 'data_off', 'data_on_clean', 'data_dark'),
  sync: phones('show_gcal', 'show_met2', 'gcal_on', 'show_csync'),
  themes: phones('looks', 'ocean_today', 'violet_people', 'lagoon_person'),
  tablet: tablets('show_tablet', 'show_tree_tablet'),
  computer: `<main class="tablets">${['computer-people', 'computer-calendar'].map(n => `<figure>${other(n)}</figure>`).join('')}</main>`,
  iphone: `<main class="phones">${['iphone-today', 'iphone-people', 'iphone-calendar', 'iphone-dark'].map(n => `<figure>${other(n)}</figure>`).join('')}</main>`,
}
const style = `
@font-face{font-family:Onest;src:url(${read('font/ttf', 'shared/src/commonMain/composeResources/font/onest.ttf')});font-weight:100 900}
*{box-sizing:border-box;margin:0}body{width:1800px;font-family:Onest;background:transparent}
main{width:1800px;border-radius:44px;overflow:hidden;background:radial-gradient(900px 700px at 78% 100%,#2f7a59,transparent 70%),radial-gradient(800px 600px at 0% 0%,#1f5a41,transparent 72%),#12271d;display:flex}
figure{border-radius:46px;border:9px solid #0b120e;outline:2px solid #ffffff30;overflow:hidden;box-shadow:0 34px 60px #0009}img{display:block;width:100%}
.phones{gap:42px;padding:62px 72px 100px;align-items:flex-start}.phones figure{flex:1}.phones figure:nth-child(even){margin-top:40px}
.tablets{gap:40px;padding:68px 52px}.tablets figure{flex:1;border-radius:32px;align-self:flex-start}
.hero{height:900px;gap:36px;padding:0 70px 0 100px;align-items:flex-start}.hero div{flex:1;align-self:center;color:#fff;white-space:nowrap}.hero figure{width:326px;margin-top:118px}.hero figure:nth-of-type(2){margin-top:56px}
svg{width:132px;border-radius:34px;background:#1f5a41;outline:2px solid #ffffff26}h1{font-size:104px;letter-spacing:-5px;font-weight:650;margin:34px 0 18px}p{font-size:36px;line-height:1.4;color:#cbe9d6}`

const browser = await chromium.launch()
const page = await browser.newPage({ viewport: { width: 1800, height: 900 } })
for (const [name, html] of Object.entries(pictures)) {
  if (only.length && !only.includes(name)) continue
  await page.setContent(`<style>${style}</style>${html}`)
  await page.evaluate(() => document.fonts.ready)
  const png = (await page.locator('main').screenshot({ omitBackground: true })).toString('base64')
  const webp = await page.evaluate(async data => {
    const image = new Image(); image.src = 'data:image/png;base64,' + data; await image.decode()
    const c = document.createElement('canvas'); c.width = image.width; c.height = image.height
    c.getContext('2d').drawImage(image, 0, 0); return c.toDataURL('image/webp', 0.88)
  }, png)
  fs.writeFileSync(path.join(root, `docs/screenshots/${name}.webp`), Buffer.from(webp.split(',')[1], 'base64'))
}
await browser.close()
