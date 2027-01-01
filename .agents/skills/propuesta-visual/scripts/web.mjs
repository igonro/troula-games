// Captura la página de los invitados con las mismas partidas que la aplicación. La llama capturas.sh con --web.
// Habla con el navegador directamente, para no instalar nada: hacen falta Chromium o Chrome y Node 22 o posterior.
import { spawn, execFileSync } from 'node:child_process'
import { existsSync, mkdirSync, mkdtempSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { createServer } from 'node:http'
import { tmpdir } from 'node:os'
import { dirname, join, normalize } from 'node:path'

const { CAPTURAS: folder, CAPTURAS_NOMBRE: name, CAPTURAS_SOLO: only, CAPTURAS_TEMA: theme, CAPTURAS_PANTALLA: size } = process.env
const [width, height] = (size || '360x640').split('x').map(Number)
const wanted = only ? only.split(',') : []
const shots = readdirSync(join(folder, 'estados')).sort()
  .flatMap(game => readdirSync(join(folder, 'estados', game)).sort().map(file => `${game}/${file.replace('.json', '')}`))
  .filter(id => !wanted.length || wanted.some(it => id === it || id.startsWith(it + '/')))
const looks = JSON.parse(readFileSync(join(folder, 'web/personajes.json')))
const wait = ms => new Promise(done => setTimeout(done, ms))

const server = createServer((request, response) => {
  const file = join(folder, 'web', normalize(request.url === '/' ? '/index.html' : request.url))
  if (!existsSync(file)) return response.writeHead(404).end()
  response.writeHead(200, { 'content-type': file.endsWith('.html') ? 'text/html; charset=utf-8' : file.endsWith('.ttf') ? 'font/ttf' : 'image/webp' }).end(readFileSync(file))
})
await new Promise(done => server.listen(0, '127.0.0.1', done))

function findBrowser() {
  if (process.env.CHROME) return process.env.CHROME
  for (const it of ['chromium', 'chromium-browser', 'google-chrome', 'google-chrome-stable']) try { return execFileSync('which', [it], { encoding: 'utf8' }).trim() } catch {}
  throw new Error('No encuentro Chromium ni Chrome. Pon su ruta en CHROME.')
}
const profile = mkdtempSync(join(tmpdir(), 'troula-capturas-'))
const browser = spawn(findBrowser(), ['--headless=new', '--remote-debugging-port=0', '--no-first-run', '--hide-scrollbars', '--disable-background-timer-throttling', '--disable-renderer-backgrounding', '--disable-backgrounding-occluded-windows', `--user-data-dir=${profile}`, 'about:blank'], { stdio: 'ignore' })
const problems = new Set()

try {
  const portFile = join(profile, 'DevToolsActivePort')
  for (let i = 0; !existsSync(portFile); i++) { if (i > 150) throw new Error('El navegador no arranca.'); await wait(100) }
  await wait(100)
  const port = readFileSync(portFile, 'utf8').split('\n')[0]
  const queue = [...shots]

  async function tab() {
    const target = await (await fetch(`http://127.0.0.1:${port}/json/new?about:blank`, { method: 'PUT' })).json()
    const socket = new WebSocket(target.webSocketDebuggerUrl)
    await new Promise((done, fail) => { socket.onopen = done; socket.onerror = fail })
    const pending = new Map()
    let last = 0, id = ''
    socket.onmessage = ({ data }) => {
      const message = JSON.parse(data)
      if (message.id) { const { done, fail } = pending.get(message.id) || {}; pending.delete(message.id); message.error ? fail?.(new Error(message.error.message)) : done?.(message.result) }
      else if (message.method === 'Runtime.exceptionThrown') problems.add(`${id}: ${message.params.exceptionDetails.exception?.description?.split('\n')[0]}`)
    }
    const send = (method, params = {}) => new Promise((done, fail) => {
      const number = ++last
      const late = setTimeout(() => { pending.delete(number); fail(new Error(`${method} no responde`)) }, 15_000)
      pending.set(number, { done: it => { clearTimeout(late); done(it) }, fail: it => { clearTimeout(late); fail(it) } })
      socket.send(JSON.stringify({ id: number, method, params }))
    })
    const run = async (task, ...values) => {
      const { result, exceptionDetails } = await send('Runtime.evaluate', { expression: `(${task})(...${JSON.stringify(values)})`, awaitPromise: true, returnByValue: true })
      if (exceptionDetails) throw new Error(exceptionDetails.exception?.description || exceptionDetails.text)
      return result.value
    }
    await send('Runtime.enable')
    // Hay varias pestañas a la vez y Chromium deja de pintar las que no están delante.
    await send('Emulation.setFocusEmulationEnabled', { enabled: true })
    await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 2, mobile: true })
    await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: theme === 'claro' ? 'light' : 'dark' }, { name: 'prefers-reduced-motion', value: 'reduce' }] })
    await send('Page.navigate', { url: `http://127.0.0.1:${server.address().port}/` })
    for (let i = 0; !(await run('() => typeof render === "function" && document.readyState === "complete"')); i++) { if (i > 100) throw new Error('La página no carga.'); await wait(100) }
    await run('() => document.fonts.load("20px Lilita").then(() => true)')

    while ((id = queue.shift())) try {
      const saved = JSON.parse(readFileSync(join(folder, 'estados', id + '.json')))
      const wide = await run(async (id, saved, looks) => {
        // Lo mismo que hay al estar dentro de una sala, con lo que mandaría el anfitrión.
        const me = saved.names[saved.seat]
        boxes = {}; local = {}; reading = people = menu = false; editing = person = ''
        profile.avatar = looks[me]; playerName = me; status = 'CONNECTED'; alarm = saved.alarm || null
        room = { match: id, game: saved.game, view: saved.view, players: saved.names.map(name => ({ name, online: true, avatar: looks[name], x: '', photo: '' })) }
        render()
        paintAlarm()
        // Las cuentas atrás y demás pasos previos se dan por vistos, como en la aplicación.
        const before = (saved.view.mini || saved.view).frames || []
        if (before.length && local.start) { local.start -= before.reduce((sum, it) => sum + it.ms, 100); render() }
        // Los mapas del Modo Esmorga se descargan aparte.
        const land = typeof scene !== 'undefined' && scene && scene.game && lands[scene.game.land]
        if (land && saved.game === 'ESMORGA') {
          const path = '/mapa/' + land.id
          if (!(landscapes[path] || {}).width) { const image = new Image(); image.src = path; await image.decode(); landscapes[path] = image }
          scene.fresh = true
          render()
        }
        await new Promise(done => setTimeout(done, saved.game === 'ESMORGA' ? 500 : 150))
        // La página recuerda el tamaño de la pantalla anterior: se calcula de nuevo para que no dependa del orden.
        fit(true)
        scrollTo(0, 0)
        return document.documentElement.scrollWidth - innerWidth
      }, id, saved, looks)
      if (wide > 1) problems.add(`${id}: se sale ${wide} px por la derecha`)
      const { data } = await send('Page.captureScreenshot', { format: 'png' })
      const file = join(folder, 'img', name, id + '.png')
      mkdirSync(dirname(file), { recursive: true })
      writeFileSync(file, Buffer.from(data, 'base64'))
    } catch (error) { problems.add(`${id}: ${error.message.split('\n')[0]}`) }
    socket.close()
  }
  await Promise.all(Array.from({ length: 4 }, tab))
} finally {
  await new Promise(done => { browser.once('exit', done); browser.kill() })
  server.close()
  rmSync(profile, { recursive: true, force: true, maxRetries: 5 })
}
for (const it of [...problems].slice(0, 30)) console.log('FALLO', it)
