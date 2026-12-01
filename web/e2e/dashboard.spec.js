import { test, expect } from '@playwright/test'
import process from 'node:process'

test.use({ hasTouch: true })

test('private practice dashboard matches a hand-counted PostgreSQL fixture on mobile', async ({
  page,
  request,
}) => {
  test.skip(
    process.env.CODEORBIT_DASHBOARD_FIXTURE !== '1',
    'Requires the disposable dashboard SQL fixture',
  )
  await page.setViewportSize({ width: 360, height: 800 })
  expect((await request.get('/api/account/dashboard')).status()).toBe(403)
  await page.goto('/')
  await page.getByLabel('Username', { exact: true }).fill('dashboard_fixture')
  await page
    .getByLabel('Password', { exact: true })
    .fill('dashboard-fixture-password')
  await page.getByRole('button', { name: 'Sign in', exact: true }).click()
  await expect(
    page.getByRole('heading', { name: 'Practice dashboard' }),
  ).toBeVisible()
  const overview = page.getByRole('region', { name: 'Practice overview' })
  const cf = overview
    .getByRole('article')
    .filter({
      has: page.getByRole('heading', { name: 'Codeforces', exact: true }),
    })
  await expect(cf.getByText('1 identified solve')).toBeVisible()
  await expect(
    cf.getByText('2 accepted submissions across saved handles'),
  ).toBeVisible()
  await expect(cf.getByText('Last refresh failed.')).toBeVisible()
  await expect(cf.getByText(/Stale · Last synced/)).toBeVisible()
  const toggle = cf.locator('summary')
  await toggle.focus()
  await page.keyboard.press('Enter')
  const count = async (label, expected) =>
    expect(
      cf.locator('dt').filter({ hasText: label }).locator('..').locator('dd'),
    ).toHaveText(expected)
  await count('JavaScript', '2')
  await count('Arrays', '1')
  await count('Hash Tables', '1')
  await count('900', '1')
  const lc = overview
    .getByRole('article')
    .filter({
      has: page.getByRole('heading', { name: 'LeetCode', exact: true }),
    })
  await lc.locator('summary').tap()
  await expect(lc.getByText(/25% \(1 of 4 problems\)/)).toBeVisible()
  const summary = await (
    await page.request.get('/api/account/dashboard')
  ).json()
  expect([summary.solved, summary.submissions]).toEqual([2, 21])
  await expect(overview.locator('.totals strong')).toHaveText(['2', '21'])
  const rows = overview.getByRole('listitem')
  await expect(rows).toHaveCount(20)
  await expect(rows.nth(0)).toContainText('Pair Sum')
  await expect(rows.nth(1)).toContainText('Pair Sum')
  const first = await (
    await page.request.get('/api/account/dashboard/activity?page=0')
  ).json()
  expect(first.entries[0].day).toBe('2026-01-03')
  await overview.getByRole('button', { name: 'Next' }).click()
  await expect(rows).toHaveCount(1)
  await expect(rows.first().locator('time')).toHaveText('2026-01-01')
  const last = await (
    await page.request.get('/api/account/dashboard/activity?page=1')
  ).json()
  expect(last.hasNext).toBe(false)
  const ids = [...first.entries, ...last.entries].map(
    (s) => s.linkId + '/' + s.submissionId,
  )
  expect(new Set(ids).size).toBe(21)
  await expect(overview.getByRole('button', { name: 'Next' })).toBeDisabled()
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= window.innerWidth,
    ),
  ).toBe(true)
})
