import { defineConfig } from 'vite'
import { createHash } from 'node:crypto'
import { readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { join, sep } from 'node:path'
const headers = {
  'X-Content-Type-Options': 'nosniff',
  'X-Frame-Options': 'DENY',
  'Referrer-Policy': 'no-referrer',
  'Permissions-Policy': 'camera=(), microphone=(), geolocation=()',
}
export default defineConfig({
  server: { headers },
  preview: { headers },
  plugins: [
    {
      name: 'offline',
      apply: 'build',
      writeBundle(options) {
        const root = options.dir!
        const paths = readdirSync(root, { recursive: true, withFileTypes: true })
          .filter((f) => f.isFile() && f.name !== 'sw.js')
          .map((f) =>
            join(f.parentPath, f.name)
              .slice(root.length + 1)
              .split(sep)
              .join('/'),
          )
        const hash = createHash('sha256')
        paths.forEach((p) => hash.update(readFileSync(join(root, p))))
        const code = readFileSync('sw-template.js', 'utf8')
          .replace('__VERSION__', hash.digest('hex').slice(0, 16))
          .replace('__ASSETS__', JSON.stringify(['/', ...paths.map((p) => '/' + p)]))
        writeFileSync(join(root, 'sw.js'), code)
      },
    },
  ],
})
