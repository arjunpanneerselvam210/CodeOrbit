// Headless Chromium cannot approve a native optional-host dialog.
// Pre-grant the provider only in this isolated test copy.
import { cp, readFile, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
export async function pregrantHost(source, root) {
  const target = join(root, 'fixture-extension')
  const manifest = JSON.parse(
    await readFile(join(source, 'manifest.json'), 'utf8'),
  )
  await cp(source, target, { recursive: true })
  await writeFile(
    join(target, 'manifest.json'),
    JSON.stringify({
      ...manifest,
      host_permissions: [
        ...manifest.host_permissions,
        ...manifest.optional_host_permissions,
      ],
      optional_host_permissions: [],
    }),
  )
  return target
}
