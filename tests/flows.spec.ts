import { test, expect, type Page } from '@playwright/test'
import AxeBuilder from '@axe-core/playwright'
import { advance, today, shortDate } from '../src/common'
const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })
const start = async (p: Page) => {
  await p.goto('/')
  await expect(button(p, 'Create booking')).toBeVisible()
}
const create = async (p: Page, guest: string, fromQuote = false) => {
  const source = fromQuote ? p.getByRole('dialog', { name: 'Quote summary' }) : p
  await source.getByRole('button', { name: 'Create booking', exact: true }).click()
  await p.getByLabel('Guest name').fill(guest)
  await p.getByLabel('Phone number').fill('0712345678')
  await p.getByLabel('Notes').fill('Late check-in')
  await button(p, 'Confirm booking').click()
  await expect(p.getByRole('dialog')).toContainText(guest)
}
test('multi-night family quote, child policy, extra bed, clipboard and print', async ({
  page,
  context,
}) => {
  await context.grantPermissions(['clipboard-read', 'clipboard-write'])
  await start(page)
  await page.getByRole('button', { name: /^Check-out / }).click()
  await page.getByLabel('Enter Check-out date').fill(advance(today(), 3))
  await button(page, 'Set').click()
  await page.getByRole('button', { name: /^Super Deluxe/ }).click()
  await page.getByRole('button', { name: /^Half board/ }).click()
  await button(page, 'Increase Children').click()
  await expect(button(page, 'Create booking')).toBeDisabled()
  await page.getByLabel('Child 1 age').selectOption('4')
  await button(page, 'Increase Children').click()
  await page.getByLabel('Child 2 age').selectOption('5')
  await page.getByRole('switch').click()
  await expect(page.locator('.summary')).toContainText('88,500')
  await page.getByRole('button', { name: /^View quote/ }).click()
  await button(page, 'Copy quote').click()
  expect(await page.evaluate(() => navigator.clipboard.readText())).toContain('Total — LKR 88,500')
  await page.emulateMedia({ media: 'print' })
  await expect(page.locator('.print-only')).toContainText('LKR 88,500')
  await expect(page.locator('nav')).toBeHidden()
  await page.emulateMedia({ media: 'screen' })
  await button(page, 'Close').click()
  await button(page, 'Reset').click()
  await expect(page.locator('.total')).toContainText('19,000')
})
test('local booking lifecycle, safe rendering, filters, edit and cancellation', async ({ page }) => {
  await start(page)
  const guest = 'Guest <b>guest</b>'
  await create(page, guest)
  await expect(page.locator('dialog .booking-info b')).toHaveCount(0)
  await button(page, 'Edit booking').click()
  await page.getByRole('button', { name: /^Deluxe/ }).click()
  await button(page, 'Review changes').click()
  await expect(page.getByLabel('Guest name')).toHaveValue(guest)
  await page.getByLabel('Guest name').fill('Alex Pereira')
  await button(page, 'Save changes').click()
  await expect(page.getByRole('dialog')).toContainText('15,000')
  await page.reload()
  await button(page, 'Bookings').click()
  await page.getByLabel('Search bookings').fill('unknown')
  await expect(page.getByText('No matching bookings')).toBeVisible()
  await page.getByLabel('Search bookings').fill('071234')
  await page.locator('.entry').click()
  await expect(page.getByRole('dialog')).toContainText('Alex Pereira')
  page.on('dialog', (d) => d.accept())
  await button(page, 'Cancel booking').click()
  await button(page, 'Reinstate booking').click()
  await button(page, 'Check in').click()
  await button(page, 'Check out').click()
  await expect(page.getByRole('dialog')).toContainText('Checked out')
  await button(page, 'Delete').click()
  await expect(page.getByText('No bookings yet')).toBeVisible()
})
test('phone layout, date selection, offline cold reload and offline booking', async ({ page, context }) => {
  await page.setViewportSize({ width: 360, height: 760 })
  await start(page)
  await page.evaluate(async () => {
    await navigator.serviceWorker.ready
  })
  await context.setOffline(true)
  await page.reload()
  await expect(page.locator('img').last()).toHaveJSProperty('complete', true)
  await page.getByRole('button', { name: /^Check-in / }).click()
  await button(page, shortDate(today())).click()
  await page.getByRole('button', { name: /^View quote/ }).click()
  await create(page, 'Local guest', true)
  await button(page, 'Close').click()
  await page.reload()
  await button(page, 'Bookings').click()
  await expect(page.locator('.entry')).toContainText('Local guest')
  await expect(page.locator('body')).toHaveJSProperty('scrollWidth', 360)
})
test('accessibility of main screens and booking forms, layout at narrow widths', async ({ page }) => {
  await start(page)
  for (const screen of ['Calculator', 'Rate chart', 'Settings', 'Bookings', 'Create booking']) {
    if (screen === 'Create booking') await button(page, 'Calculator').click()
    await button(page, screen).click()
    for (const width of [320, 375, 820, 1024, 1440]) {
      await page.setViewportSize({ width, height: 800 })
      expect.soft(await page.evaluate(() => document.documentElement.scrollWidth), screen).toBe(width)
    }

    const scan = await new AxeBuilder({ page })
      .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
      .analyze()
    expect
      .soft(
        scan.violations.map((v) => [v.id, ...v.nodes.map((n) => n.target)]),
        screen,
      )
      .toEqual([])
    if (screen === 'Create booking') await button(page, 'Close').click()
  }
})
test('a second tab flags outdated quotes without overwriting its form', async ({ page, context }) => {
  await start(page)
  const other = await context.newPage()
  await start(other)
  await other.getByRole('button', { name: /^Super Deluxe/ }).click()
  await create(page, 'Another tab')
  await expect(other.getByRole('alert')).toContainText('changed in another tab')
  await expect(other.locator('.total')).toContainText('20,000')
  await button(other, 'Reload to get the latest data').click()
  await button(other, 'Bookings').click()
  await expect(other.locator('.entry')).toContainText('Another tab')
})
test('production server only serves the built application with restrictive headers', async ({
  request,
}) => {
  const res = await request.get('/')
  expect(res.headers()['content-security-policy']).toContain("frame-ancestors 'none'")
  expect(res.headers()['x-content-type-options']).toBe('nosniff')
  expect((await request.get('/package.json')).status()).toBe(404)
  expect((await request.post('/')).status()).toBe(403)
})

test('room arrows, swipe, price comparison and the itemized total', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await start(page)
  await button(page, 'Previous room type').click()
  await expect(page.getByRole('button', { name: /^Super Deluxe/ })).toHaveAttribute('aria-pressed', 'true')
  await expect(page.getByRole('button', { name: /^Half board/ })).toContainText('24,000')
  const photo = page.locator('.room-picture')
  await photo.dispatchEvent('touchstart', { touches: [{ identifier: 1, clientX: 300, clientY: 110 }] })
  await photo.dispatchEvent('touchend', { changedTouches: [{ identifier: 1, clientX: 90, clientY: 114 }] })
  await expect(page.getByRole('button', { name: /^Superior/ })).toHaveAttribute('aria-pressed', 'true')
  await button(page, 'Next room type').click()
  await expect(page.getByRole('button', { name: /^Deluxe/ })).toHaveAttribute('aria-pressed', 'true')
  await page.getByRole('button', { name: /^View quote/ }).click()
  await expect(page.getByRole('dialog')).toContainText('Deluxe')
  await expect(page.getByRole('dialog')).toContainText('15,000')
  await button(page, 'Close').click()
  await expect(page.getByRole('dialog')).toHaveCount(0)
})

test('room thumbnails match the preview and reduced motion keeps the controls usable', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await start(page)
  const photo = page.locator('.room-picture img.active')
  await expect(photo).toHaveAttribute('src', '/pool.webp')
  for (const name of ['Superior', 'Deluxe', 'Super Deluxe']) {
    const thumb = page.getByRole('button', { name: new RegExp('^' + name) })
    await thumb.click()
    await expect(photo).toHaveAttribute('src', (await thumb.locator('img').getAttribute('src'))!)
    await expect(photo).toHaveCSS('transition-duration', '0s')
  }
  await page.getByRole('button', { name: /^Full board/ }).click()
  await expect(page.locator('.total')).toContainText('27,000')
  await page.getByRole('button', { name: /^View quote/ }).click()
  await expect(page.getByRole('dialog')).toHaveCSS('animation-name', 'none')
  await page.keyboard.press('Escape')
  await button(page, 'Reset').click()
  await expect(photo).toHaveAttribute('src', '/pool.webp')
  await expect(button(page, 'Create booking')).toBeInViewport({ ratio: 1 })
})
