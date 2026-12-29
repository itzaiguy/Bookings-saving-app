// No third-party packages required. Only compiled, known assets are served.
import { createServer } from 'node:http'
import { readdirSync, readFileSync } from 'node:fs'
import { extname } from 'node:path'
import { fileURLToPath } from 'node:url'
const root = fileURLToPath(new URL('./dist/', import.meta.url))
const port = Number(process.env.PALMSTAY_PORT || 4321)
const host = '127.0.0.1'
const address = host + ':' + port
const types = {
  '.html': 'text/html; charset=utf-8',
  '.css': 'text/css',
  '.js': 'text/javascript',
  '.webmanifest': 'application/manifest+json',
  '.svg': 'image/svg+xml',
  '.webp': 'image/webp',
  '.png': 'image/png',
  '.woff2': 'font/woff2',
}
const files = new Map()
for (const name of readdirSync(root, { recursive: true })) {
  const mime = types[extname(name)]
  if (mime) files.set('/' + name.replaceAll('\\', '/'), { mime, data: readFileSync(root + name) })
}
if (!files.has('/index.html')) throw Error('Build the app first or extract the complete Palmstay archive.')
files.set('/', files.get('/index.html'))
const server = createServer((req, res) => {
  if (req.headers.host !== address || !['HEAD', 'GET'].includes(req.method)) {
    res.writeHead(403).end()
    return
  }
  const path = req.url.split('?')[0],
    file = files.get(path)
  if (!file) {
    res.writeHead(404).end()
    return
  }
  res.writeHead(200, {
    'Content-Type': file.mime,
    'Cache-Control': 'no-cache',
    'X-Frame-Options': 'DENY',
    'X-Content-Type-Options': 'nosniff',
    'Referrer-Policy': 'no-referrer',
    'Cross-Origin-Resource-Policy': 'same-origin',
    'Permissions-Policy': 'camera=(), microphone=(), geolocation=()',
    'Content-Security-Policy':
      "default-src 'self'; script-src 'self'; style-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'",
  })
  res.end(req.method === 'GET' ? file.data : undefined)
})
server.on('error', (e) => {
  console.error(
    e.code === 'EADDRINUSE' ? 'Port already in use. Close the other server and try again.' : e.message,
  )
  process.exitCode = 1
})
server.listen(port, host, () =>
  console.log('Palmstay is ready. Open http://' + address + '/ in your browser. Press Ctrl+C to stop.'),
)
