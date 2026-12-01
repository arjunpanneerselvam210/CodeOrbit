import { expect, test } from '@playwright/test'

test('reviews GitHub repository consent and restores archive status after reload', async ({
  page,
}) => {
  const profile = {
    username: 'gh_' + crypto.randomUUID().slice(0, 8),
    displayName: 'Archive test',
    email: 'test@example.test',
    zone: 'UTC',
  }
  const headers = { 'X-CodeOrbit-Request': '1' }
  const password = 'fixture-only-password'
  expect(
    (
      await page.request.post('/api/auth/register', {
        headers,
        data: { profile, password },
      })
    ).ok(),
  ).toBeTruthy()
  expect(
    (
      await page.request.post('/api/auth/login', {
        headers,
        data: { username: profile.username, password },
      })
    ).ok(),
  ).toBeTruthy()
  const repo = {
    installation: 1,
    id: 17,
    name: 'test/solutions',
    branch: 'main',
    visibility: 'private',
  }
  let connection = { version: 'first', login: 'fixture' },
    jobs = [],
    consent
  await page.route('**/api/account/github**', async (route) => {
    const request = route.request()
    const path = new URL(request.url()).pathname
    if (path.endsWith('/repositories')) return route.fulfill({ json: [repo] })
    if (path.endsWith('/bind')) {
      consent = request.postDataJSON()
      connection = {
        version: 'second',
        login: 'fixture',
        branch: consent.branch,
        repository: repo.name,
        visibility: repo.visibility,
      }
      jobs = [
        {
          id: 'fixture',
          path: 'problems/codeforces/1-A/HashMap.js',
          branch: 'main',
          state: 'synced',
          commit: 'abcd1234',
        },
      ]
      return route.fulfill({ status: 204 })
    }
    if (request.method() === 'DELETE') {
      connection = null
      return route.fulfill({ status: 204 })
    }
    return route.fulfill({
      json: {
        configured: true,
        connection,
        jobs,
        sourcePlatforms: ['codeforces'],
        installUrl: 'https://github.com/apps/example/installations/new',
      },
    })
  })
  await page.goto('/')
  await page
    .getByRole('button', { name: 'List installed repositories' })
    .click()
  await page.getByRole('combobox', { name: 'Repository', exact: true }).selectOption('1/17')
  await page.getByRole('button', { name: 'Enable uploads' }).click()
  expect(consent).toBeUndefined()
  await page
    .getByLabel('Allow solution uploads to test/solutions (private) on main')
    .check()
  await page.getByRole('button', { name: 'Enable uploads' }).click()
  await expect(
    page.getByText('Archive destination · test/solutions · private · main'),
  ).toBeVisible()
  expect(consent).toEqual({
    version: 'first',
    installation: 1,
    repository: 17,
    name: 'test/solutions',
    visibility: 'private',
    branch: 'main',
    consent: true,
  })
  await page.reload()
  await expect(
    page.getByText(/HashMap.js · main · synced abcd1234/),
  ).toBeVisible()
  await page.getByRole('button', { name: 'Disconnect GitHub' }).click()
  await expect(
    page.getByRole('button', { name: 'Connect GitHub', exact: true }),
  ).toBeVisible()
})
