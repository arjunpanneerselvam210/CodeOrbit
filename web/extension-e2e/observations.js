// Dedicated loopback API and synthetic provider pages. Run before starting the development stack.
import { chromium, expect } from '@playwright/test'
import { createServer } from 'node:http'
import { mkdtemp, rm, readFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'

import { pregrantHost } from './fixture-host.js'
const extension = fileURLToPath(new URL('../../extension/', import.meta.url))
const manifest = JSON.parse(
  await readFile(join(extension, 'manifest.json'), 'utf8'),
)
assert.deepEqual(manifest.optional_host_permissions, [
  'https://codeforces.com/*',
])
assert.deepEqual(manifest.host_permissions, ['http://127.0.0.1/*'])
assert.deepEqual(manifest.permissions, ['storage', 'scripting'])
assert.match(
  manifest.content_security_policy.extension_pages,
  /script-src 'self'/,
)
const root = await mkdtemp(join(tmpdir(), 'codeorbit-observation-'))
const profile = join(root, 'profile')
const fixtureExtension = await pregrantHost(extension, root)
const requests = []
const archiveSaves = []
const seen = new Set()
let user = 'alice'
let holdOverview = false,
  releaseOverview
const server = createServer(async (req, res) => {
  const send = (body, status = 200) => {
    res.writeHead(status, { 'Content-Type': 'application/json' })
    res.end(JSON.stringify(body))
  }
  if (req.url === '/api/extension/pair')
    return send({ code: 'fixture', secret: 'fixture-secret' })
  if (req.url === '/api/extension/exchange') return send({ token: user })
  if (req.headers.authorization !== 'Bearer ' + user) return send({}, 401)
  if (req.url === '/api/extension/status') return send({ username: user })
  if (req.url === '/api/extension/overview') {
    if (holdOverview) {
      holdOverview = false
      await new Promise((resolve) => {
        releaseOverview = resolve
      })
    }
    return send({
      handle: user,
      link: user + '-link',
      solves: seen.size,
      submissions: seen.size,
    })
  }
  if (req.url === '/api/extension/archive/options')
    return send({
      link: user + '-link',
      binding: 'fixture',
      submissions: user === 'alice' && seen.size ? ['123'] : [],
    })
  if (req.url === '/api/extension/archive/preview')
    return send({
      repository: 'test/solutions',
      branch: 'main',
      visibility: 'private',
      path: 'problems/codeforces/100-A/HashMap.js',
    })
  if (req.url === '/api/extension/archive/save') {
    let raw = ''
    for await (const part of req) raw += part
    archiveSaves.push(JSON.parse(raw))
    return send({ job: 'fixture-job', state: 'pending' }, 202)
  }
  if (req.url === '/api/extension/observations') {
    let raw = ''
    for await (const part of req) raw += part
    const value = JSON.parse(raw)
    requests.push(value)
    if (
      value.handle === user &&
      value.link === user + '-link' &&
      value.submission === 123
    ) {
      seen.add(value.submission)
      return send({ status: 'recorded' })
    }
    return send({ status: 'unverified' })
  }
  send({}, 404)
})
let ctx
try {
  await new Promise((resolve, reject) => {
    server.once('error', reject)
    server.listen(8080, '127.0.0.1', resolve)
  })
  ctx = await chromium.launchPersistentContext(profile, {
    channel: 'chromium',
    headless: true,
    args: [
      '--disable-extensions-except=' + fixtureExtension,
      '--load-extension=' + fixtureExtension,
    ],
  })
  const worker =
    ctx.serviceWorkers()[0] ||
    (await ctx.waitForEvent('serviceworker', { timeout: 15000 }))
  const popup = await ctx.newPage()
  await popup.goto(new URL('popup.html', worker.url()).href)
  async function pair() {
    await popup.getByText('Start pairing', { exact: true }).click()
    await expect(popup.locator('#status')).toContainText('Enter this code')
    await popup.getByText('Finish pairing', { exact: true }).click()
    await expect(popup.locator('#status')).toHaveText('Connected')
  }
  await pair()
  await popup.getByRole('button', { name: 'Enable Codeforces' }).click()
  await expect(popup.locator('#status')).toContainText('Enabled.', {
    timeout: 10000,
  })
  let verdict = 'pending',
    handle = 'alice'
  await ctx.route('https://codeforces.com/**', (route) => {
    const id = new URL(route.request().url()).pathname.split('/').pop()
    return route.fulfill({
      contentType: 'text/html',
      body: `<header id="header"><div class="lang-chooser"><a href="/profile/${handle}">${handle}</a><a href="/logout/demo">Logout</a></div></header>
      <table><tr data-submission-id="${id}"><td><span class="verdict-${verdict}">${verdict}</span></td></tr></table><textarea>edited source must never leave this page</textarea>`,
    })
  })
  const tab = await ctx.newPage()
  async function open(id) {
    await tab.goto('https://codeforces.com/contest/100/submission/' + id)
    // Wait for the isolated-world observer to receive its document binding.
    await tab.waitForTimeout(200)
  }
  await open(123)
  assert.equal(requests.length, 0)
  verdict = 'rejected'
  await open(124)
  assert.equal(requests.length, 0)
  verdict = 'accepted'
  handle = 'bob'
  await open(123)
  await expect
    .poll(() =>
      worker.evaluate(
        async () =>
          (await globalThis.chrome.storage.session.get('last')).last?.message,
      ),
    )
    .toContain('does not match')
  await popup.reload()
  await expect(popup.locator('#stats')).toContainText('does not match')
  assert.equal(requests.length, 0)
  handle = 'alice'
  verdict = 'pending'
  await open(123)
  await tab.locator('span').evaluate((el) => {
    el.className = 'verdict-accepted'
    el.textContent = 'Accepted'
  })
  await expect.poll(() => requests.length).toBe(1)
  assert.deepEqual(requests[0], {
    link: 'alice-link',
    handle: 'alice',
    contest: 100,
    submission: 123,
  })
  verdict = 'accepted'
  await open(123)
  await expect.poll(() => requests.length).toBe(2)
  assert.equal(seen.size, 1)
  await popup.reload()
  await popup.getByLabel('Approach name').fill('HashMap')
  await popup.getByText('Preview destination').click()
  await expect(popup.locator('#destination')).toContainText(
    'test/solutions (private) · main',
  )
  await popup.getByText('Skip', { exact: true }).click()
  assert.equal(archiveSaves.length, 0)
  await popup.reload()
  await popup.getByLabel('Approach name').fill('HashMap')
  await popup.getByText('Preview destination').click()
  await popup.getByText('Save approach').click()
  await expect(popup.locator('#destination')).toContainText(
    'Archive request recorded',
  )
  assert.deepEqual(archiveSaves, [
    {
      link: 'alice-link',
      binding: 'fixture',
      submission: '123',
      approach: 'HashMap',
      path: 'problems/codeforces/100-A/HashMap.js',
    },
  ])
  // Navigate while the worker checks the binding. A previous document must not be submitted.
  holdOverview = true
  await open(125)
  await expect.poll(() => Boolean(releaseOverview)).toBe(true)
  await tab.goto('about:blank')
  releaseOverview()
  await tab.waitForTimeout(250)
  assert.equal(requests.length, 2)
  verdict = 'pending'
  await open(126)
  user = 'bob'
  await pair()
  await tab.locator('span').evaluate((el) => {
    el.className = 'verdict-accepted'
  })
  await tab.waitForTimeout(250)
  assert.equal(requests.length, 2)
  await popup.getByRole('button', { name: 'Open dashboard' }).click()
  await expect
    .poll(() =>
      ctx.pages().some((page) => page.url() === 'http://127.0.0.1:8080/'),
    )
    .toBe(true)
  console.log(
    'Extension browser fixtures passed: pending, rejected, wrong account, accepted, replay, stale navigation and new pairing.',
  )
} finally {
  releaseOverview?.()
  await ctx?.close()
  server.closeAllConnections()
  await new Promise((resolve) => server.close(resolve))
  await rm(root, { recursive: true, force: true })
}
