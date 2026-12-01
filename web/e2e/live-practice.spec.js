import { expect, test } from '@playwright/test'
import process from 'node:process'

test('imports public practice through the signed-in dashboard', async ({
  page,
}) => {
  const handle = process.env.CODEORBIT_LIVE_HANDLE
  test.skip(
    !handle,
    'Set CODEORBIT_LIVE_HANDLE to opt into the public Codeforces check',
  )
  test.setTimeout(65000)
  await page.goto('/')
  await page.getByRole('button', { name: 'Create account' }).click()
  await page
    .getByLabel('Username', { exact: true })
    .fill('practice_' + crypto.randomUUID().slice(0, 8))
  await page.getByLabel('Display name').fill('Practice Test')
  await page.getByLabel('Email').fill('practice@example.test')
  await page
    .getByLabel('Password (12 characters minimum)')
    .fill('dedicated-test-fixture')
  await page.getByRole('button', { name: 'Register', exact: true }).click()
  await page.getByLabel('Platform', { exact: true }).selectOption('codeforces')
  await page.getByLabel('Platform handle').fill(handle)
  await page.getByRole('button', { name: 'Add or replace handle' }).click()
  const completed = page.waitForResponse((res) => res.url().endsWith('/sync'))
  await page
    .getByRole('button', { name: 'Import public practice data' })
    .click()
  expect((await completed).status()).toBe(200)
  await expect(
    page.getByText(/Codeforces public API · Last synced/),
  ).toBeVisible()
  const [link] = await (await page.request.get('/api/account/links')).json()
  expect(Number.isFinite(Date.parse(link.lastSuccess))).toBeTruthy()
  expect(link.acceptedEvents).toBeGreaterThanOrEqual(link.identifiedSolves)
  expect(link.syncFailed).toBe(false)
  console.log('Live import', {
    rating: link.rating,
    identifiedSolves: link.identifiedSolves,
    acceptedEvents: link.acceptedEvents,
    coverage: link.coverage,
  })
})
