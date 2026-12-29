// Exercise the APK's bundled pages in mobile Chromium with a simulated device interface.
// This complements signature verification and does not exercise the Android OS dialogs.
import { chromium } from 'playwright'
import { execFileSync } from 'node:child_process'
import { existsSync } from 'node:fs'
import { strict as assert } from 'node:assert'
import { extname } from 'node:path'
import { fileURLToPath } from 'node:url'

const apk = fileURLToPath(new URL('./build/Palmstay.apk', import.meta.url))
const origin = 'https://appassets.androidplatform.net'
const files = execFileSync('unzip', ['-Z1', apk], { encoding: 'utf8' }).trim().split('\n')
const mime = {
  '.js': 'application/javascript',
  '.css': 'text/css',
  '.html': 'text/html',
  '.webmanifest': 'application/manifest+json',
  '.woff2': 'font/woff2',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.webp': 'image/webp',
}
assert(files.includes('classes.dex') && !files.includes('assets/www/sw.js'))
const assets = new Map(
  files
    .filter((f) => f.startsWith('assets/www/'))
    .map((f) => [f.slice(10), execFileSync('unzip', ['-p', apk, f])]),
)
const browser = await chromium.launch({
  executablePath: existsSync('/usr/bin/chromium') ? '/usr/bin/chromium' : undefined,
})
try {
  const page = await browser.newPage({
    viewport: { width: 390, height: 844 },
    isMobile: true,
    hasTouch: true,
  })
  const failures = []
  page.on('pageerror', (e) => failures.push(e.message))
  await page.route('**/*', async (route) => {
    const url = new URL(route.request().url())
    const path = url.pathname === '/' ? '/index.html' : url.pathname
    if (url.origin !== origin || !assets.has(path)) {
      failures.push(url.href)
      return route.abort()
    }
    await route.fulfill({
      body: assets.get(path),
      contentType: mime[extname(path)],
      headers: {
        'Content-Security-Policy':
          "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'; connect-src 'none'",
      },
    })
  })
  await page.addInitScript(() => {
    let buffer = ''
    window.PalmstayDevice = {
      beginBackup() {
        buffer = ''
      },
      appendBackup(part) {
        buffer += part
        return part.length <= 65536
      },
      saveBackup() {
        window.backup = buffer
      },
      copyQuote(text) {
        window.copied = text
      },
      printQuote() {
        window.printed = true
      },
    }
  })
  const tap = (name) => page.getByRole('button', { name, exact: typeof name === 'string' }).tap()
  await page.goto(origin)
  await tap(/^View quote/)
  await tap('Copy quote')
  await tap('Print')
  assert.match(await page.evaluate(() => window.copied), /LKR 19,000/)
  assert(await page.evaluate(() => window.printed))
  await page.getByRole('dialog').getByRole('button', { name: 'Create booking' }).tap()
  await page.getByLabel('Guest name').fill('Test guest')
  await tap('Confirm booking')
  await tap('Close')
  await page.reload()
  await tap('Bookings')
  await page.locator('.entry').waitFor()
  assert.match(await page.locator('.entry').innerText(), /Test guest/)
  await tap('Settings')
  await page.getByText('Stored in this app', { exact: true }).waitFor()
  await tap('Download backup')
  const backup = await page.evaluate(() => window.backup)
  assert.equal(JSON.parse(backup).bookings[0].name, 'Test guest')
  await page
    .getByLabel('Choose backup file')
    .setInputFiles({ name: 'test.json', mimeType: 'application/json', buffer: Buffer.from(backup) })
  await tap('Replace local data')
  await page.getByText('Backup restored', { exact: true }).waitFor()
  assert.equal(
    await page.evaluate(async () => (await navigator.serviceWorker.getRegistrations()).length),
    0,
  )
  assert.deepEqual(failures, [])
  console.log(
    'APK asset check passed. Quote, print and clipboard calls, booking persistence, backup and restore, local resources only.',
  )
} finally {
  await browser.close()
}
