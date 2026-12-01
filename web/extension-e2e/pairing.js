import { chromium, expect } from '@playwright/test'
import { fileURLToPath } from 'node:url'
import { mkdtemp, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

import { pregrantHost } from './fixture-host.js'
import process from 'node:process'
const live = process.env.CODEORBIT_LIVE_CAPTURE_HANDLE
const source = fileURLToPath(new URL('../../extension/', import.meta.url))
const profile = await mkdtemp(join(tmpdir(), 'codeorbit-chromium-'))
let context
try {
  const extension = live ? await pregrantHost(source, profile) : source
  context = await chromium.launchPersistentContext(join(profile, 'browser'), {
    channel: 'chromium',
    headless: true,
    args: [
      '--disable-extensions-except=' + extension,
      '--load-extension=' + extension,
    ],
  })
  const worker =
    context.serviceWorkers()[0] ??
    (await context.waitForEvent('serviceworker', { timeout: 15000 }))
  const popup = await context.newPage()
  await popup.goto(new URL('popup.html', worker.url()).href)
  await popup.getByRole('button', { name: 'Start pairing' }).click()
  await expect(popup.getByRole('status')).toContainText('Enter this code')
  const code = (await popup.getByRole('status').innerText()).split(': ').pop()
  const dashboard = await context.newPage()
  await dashboard.goto('http://127.0.0.1:8080')
  const username = 'pair_' + crypto.randomUUID().slice(0, 8)
  await dashboard.getByRole('button', { name: 'Create account' }).click()
  await dashboard.getByLabel('Username', { exact: true }).fill(username)
  await dashboard.getByLabel('Display name').fill('Extension Test')
  await dashboard.getByLabel('Email').fill('pair@example.test')
  await dashboard
    .getByLabel('Password (12 characters minimum)')
    .fill('dedicated-test-fixture')
  await dashboard.getByRole('button', { name: 'Register', exact: true }).click()
  if (live) {
    if (!/^[A-Za-z0-9_.-]{1,100}$/.test(live))
      throw new Error('Invalid test handle')
    await dashboard
      .getByLabel('Platform', { exact: true })
      .selectOption('codeforces')
    await dashboard.getByLabel('Platform handle').fill(live)
    await dashboard
      .getByRole('button', { name: 'Add or replace handle' })
      .click()
    await dashboard
      .getByLabel('Record accepted submissions for @' + live + ' on Codeforces')
      .check()
  }
  await dashboard.getByLabel('Pairing code from your extension').fill(code)
  await dashboard.getByRole('button', { name: 'Approve extension' }).click()
  await expect(dashboard.getByRole('status')).toContainText('Approved')
  await popup.getByRole('button', { name: 'Finish pairing' }).click()
  await expect(popup.getByRole('status')).toHaveText('Connected')
  await popup.reload()
  await expect(popup.getByRole('status')).toHaveText('Connected as ' + username)
  if (live) {
    const response = await fetch(
      'https://codeforces.com/api/user.status?handle=' +
        encodeURIComponent(live) +
        '&from=1&count=25',
      { signal: AbortSignal.timeout(8000) },
    )
    const rows = (await response.json()).result
    const event = rows.find(
      (row) =>
        row.verdict === 'OK' &&
        row.contestId &&
        row.author.members.length === 1 &&
        row.author.members[0].handle.toLowerCase() === live.toLowerCase(),
    )
    if (!event)
      throw new Error('No recent solo acceptance for this test handle')
    // The external API is live. Account header and detail page are test fixtures.
    await new Promise((resolve) => setTimeout(resolve, 2200))
    await popup.getByRole('button', { name: 'Enable Codeforces' }).click()
    await expect(popup.locator('#status')).toContainText('Enabled.')
    const page = await context.newPage()
    const url =
      'https://codeforces.com/contest/' +
      event.contestId +
      '/submission/' +
      event.id
    await page.route(url, (route) =>
      route.fulfill({
        contentType: 'text/html',
        body: `<header id="header"><div class="lang-chooser"><a href="/profile/${live}">${live}</a><a href="/logout/test">Logout</a></div></header><table><tr data-submission-id="${event.id}"><td><span class="verdict-accepted">Accepted</span></td></tr></table>`,
      }),
    )
    await page.goto(url)
    await expect
      .poll(
        async () =>
          (await (await dashboard.request.get('http://127.0.0.1:8080/api/account/dashboard')).json())
            .submissions,
        { timeout: 22000 },
      )
      .toBe(1)
    await popup.reload()
    await expect(popup.locator('#stats')).toContainText(
      '1 distinct solves · 1 accepted submissions',
    )
    console.log(
      'Public verdict verified through unpacked extension, Spring Boot and PostgreSQL',
      event.id,
      event.programmingLanguage,
    )
  }
  await dashboard
    .getByRole('button', { name: 'Revoke extension access' })
    .click()
  await expect(dashboard.getByRole('status')).toContainText('revoked')
  await popup.reload()
  await expect(popup.getByRole('status')).toContainText(
    'Authorization unavailable',
  )
  console.log('Unpacked extension pairing and revocation passed.')
} finally {
  await context?.close()
  await rm(profile, { recursive: true, force: true })
}
