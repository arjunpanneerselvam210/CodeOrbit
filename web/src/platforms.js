export async function loadPlatforms(signal) {
  const response = await fetch('/api/platforms', { signal })
  if (!response.ok) throw new Error('Platform availability request failed')
  return response.json()
}
