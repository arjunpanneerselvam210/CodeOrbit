import { afterEach, expect, it, vi } from 'vitest'
import { loadPlatforms } from './platforms.js'

afterEach(() => vi.unstubAllGlobals())

it('loads the public catalog from the same origin', async () => {
  const catalog = [{ slug: 'leetcode', availability: 'UNAVAILABLE' }]
  const request = vi.fn().mockResolvedValue(Response.json(catalog))
  const { signal } = new AbortController()
  vi.stubGlobal('fetch', request)

  expect(await loadPlatforms(signal)).toEqual(catalog)
  expect(request).toHaveBeenCalledWith('/api/platforms', { signal })
})

it('rejects a backend failure so the UI can offer a retry', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 503 })))
  await expect(loadPlatforms()).rejects.toThrow('Platform availability request failed')
})
