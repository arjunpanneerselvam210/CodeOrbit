import { test, expect } from '@playwright/test'

test('private accounts, handle history, session rotation and extension authorization', async ({
  page,
  playwright,
  baseURL,
}) => {
  const suffix = crypto.randomUUID().slice(0, 8)
  const username = 'alice_' + suffix
  const password = 'test-only-long-password'
  await page.goto('/')
  await page
    .getByRole('button', { name: 'Create account', exact: true })
    .click()
  await page
    .getByLabel('Username', { exact: true })
    .fill(username.toUpperCase())
  await page.getByLabel('Display name').fill('Alice')
  await page.getByLabel('Email', { exact: true }).fill('alice@example.test')
  await page.getByLabel('Password (12 characters minimum)').fill(password)
  await page.getByRole('button', { name: 'Register', exact: true }).click()
  await expect(
    page.getByRole('heading', { name: 'Account settings' }),
  ).toBeVisible()
  const api = page.request
  const headers = { 'X-CodeOrbit-Request': '1' }
  const write = (client, path, data) =>
    client.post('/api/' + path, { data, headers })
  const account = await (await api.get('/api/account')).json()
  expect(account.username).toBe(username)
  await page.getByLabel('Display name').fill('Alice Updated')
  await page.getByRole('button', { name: 'Save profile' }).click()
  await expect
    .poll(
      async () => (await (await api.get('/api/account')).json()).displayName,
    )
    .toBe('Alice Updated')
  await page.getByLabel('Platform handle').fill('first_handle')
  await page.getByRole('button', { name: 'Add or replace handle' }).click()
  await expect(page.getByText('leetcode · first_handle')).toBeVisible()
  const first = (await (await api.get('/api/account/links')).json())[0]
  expect(
    (
      await write(api, 'account/links', {
        platform: 'leetcode',
        handle: 'new_handle',
      })
    ).ok(),
  ).toBeTruthy()
  const second = (await (await api.get('/api/account/links')).json())[0]
  expect(second.id).not.toBe(first.id)
  const bob = await playwright.request.newContext({ baseURL })
  try {
    expect(
      (
        await write(bob, 'auth/register', { profile: account, password })
      ).status(),
    ).toBe(409)
    const profile = { ...account, username: 'bob_' + suffix }
    expect(
      (await write(bob, 'auth/register', { profile, password })).ok(),
    ).toBeTruthy()
    expect(
      (
        await write(bob, 'auth/login', { username: profile.username, password })
      ).ok(),
    ).toBeTruthy()
    expect(
      (
        await write(bob, 'account/links', {
          platform: 'codechef',
          handle: 'bob',
        })
      ).ok(),
    ).toBeTruthy()
    expect(
      (await (await bob.get('/api/account/links')).json()).map((l) => l.handle),
    ).toEqual(['bob'])
    expect(
      (
        await bob.delete('/api/account/links/' + second.id, { headers })
      ).status(),
    ).toBe(404)
    expect((await api.delete('/api/account/links/' + second.id)).status()).toBe(
      403,
    )
    expect(
      (await api.delete('/api/account/links/' + second.id, { headers })).ok(),
    ).toBeTruthy()
  } finally {
    await bob.dispose()
  }

  const machine = await playwright.request.newContext({ baseURL })
  try {
    const pair = await (await write(machine, 'extension/pair', {})).json()
    expect(
      (await write(api, 'account/extension', { code: pair.code })).ok(),
    ).toBeTruthy()
    const { token } = await (
      await write(machine, 'extension/exchange', { secret: pair.secret })
    ).json()
    const auth = { Authorization: 'Bearer ' + token }
    expect(
      await (
        await machine.get('/api/extension/status', { headers: auth })
      ).json(),
    ).toEqual({ username })
    expect(
      (await machine.get('/api/account', { headers: auth })).status(),
    ).toBe(403)
    expect(
      (await api.delete('/api/account/extension', { headers })).ok(),
    ).toBeTruthy()
    expect(
      (await machine.get('/api/extension/status', { headers: auth })).status(),
    ).toBe(401)

    const cookies = await page.context().cookies()
    expect(
      cookies
        .filter((c) => c.name.startsWith('__Host-'))
        .every((c) => c.secure && c.httpOnly && c.sameSite === 'Strict'),
    ).toBe(true)
    const previous = cookies.find((c) => c.name === '__Host-refresh')
    expect((await write(api, 'auth/refresh', {})).ok()).toBeTruthy()
    expect(
      (
        await machine.post('/api/auth/refresh', {
          headers: { ...headers, Cookie: previous.name + '=' + previous.value },
        })
      ).status(),
    ).toBe(401)
    await page.getByRole('button', { name: 'Sign out' }).click()
    await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible()
    const access = cookies.find((c) => c.name === '__Host-access')
    expect(
      (
        await machine.get('/api/account', {
          headers: { Cookie: access.name + '=' + access.value },
        })
      ).status(),
    ).toBe(403)
  } finally {
    await machine.dispose()
  }
})
