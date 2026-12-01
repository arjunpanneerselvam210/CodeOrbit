import { expect, test } from '@playwright/test'

test('renders the PostgreSQL-backed platform catalog through the web service', async ({ page, request }) => {
  const health = await request.get('/api/health')
  expect(health.ok()).toBe(true)
  expect(await health.json()).toEqual({ status: 'UP' })
  expect((await request.post('/api/platforms')).status()).toBe(403)
  expect((await request.get('/api/private')).status()).toBe(403)

  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Platform availability' })).toBeVisible()
  await expect(page.getByRole('listitem')).toHaveCount(5)

  for (const name of ['LeetCode', 'GeeksforGeeks', 'CodeChef', 'HackerRank']) {
    const card = page.getByRole('listitem').filter({ has: page.getByRole('heading', { name, exact: true }) })
    await expect(card.getByText('Sync unavailable')).toBeVisible()
  }
  await expect(page.getByText('Sync available', { exact: true })).toBeVisible()
})
