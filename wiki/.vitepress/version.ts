import { execFileSync } from 'node:child_process'
import { readFileSync } from 'node:fs'
import type { MarkdownRenderer } from 'vitepress'

/** Repository root, i.e. the folder holding `pom.xml` and `wiki/`. */
const repoRoot = new URL('../../', import.meta.url)

/**
 * `floyd-core` version in the root `pom.xml` — what the code is at right now.
 * The navbar badge shows it, so an unreleased `-SNAPSHOT` line is expected there.
 */
function pomVersion(): string {
  try {
    const pom = readFileSync(new URL('../../pom.xml', import.meta.url), 'utf-8')
    return pom.match(/<artifactId>\s*floyd-core\s*<\/artifactId>\s*<version>\s*([^<]+?)\s*<\/version>/)?.[1] ?? 'unknown'
  } catch {
    return 'unknown'
  }
}

/**
 * Highest stable release tag, without a leading `v` (`1.0.6`). Tags carrying a
 * suffix (`1.0.7-SNAPSHOT`, `1.0.7-snapshot.20261208`) are skipped: only a plain
 * version is something JitPack serves as a stable artifact.
 */
function latestStableVersion(): string | undefined {
  try {
    const output = execFileSync('git', ['tag', '--list'], {
      cwd: repoRoot,
      encoding: 'utf-8',
      stdio: ['ignore', 'pipe', 'ignore']
    })

    let newest: { tag: string; parts: number[] } | undefined
    for (const tag of output.split('\n').map((line) => line.trim())) {
      const parts = parseStableVersion(tag)
      if (!parts) {
        continue
      }
      if (!newest || compareVersions(parts, newest.parts) > 0) {
        newest = { tag, parts }
      }
    }
    return newest?.tag.replace(/^v/i, '')
  } catch {
    return undefined
  }
}

function parseStableVersion(tag: string): number[] | undefined {
  const matched = tag.match(/^v?(\d+(?:\.\d+)*)$/i)
  return matched?.[1].split('.').map(Number)
}

function compareVersions(left: number[], right: number[]): number {
  const length = Math.max(left.length, right.length)
  for (let index = 0; index < length; index += 1) {
    const difference = (left[index] ?? 0) - (right[index] ?? 0)
    if (difference !== 0) {
      return difference
    }
  }
  return 0
}

/** Current pom version — rendered by the navbar badge. */
export const coreVersion = pomVersion()

/** Latest stable release — what the documentation tells users to depend on. */
export const stableVersion = latestStableVersion() ?? coreVersion

/**
 * Values available to Markdown as `{{key}}`.
 *
 * `version` is a released version (`1.0.6`): a `-SNAPSHOT` from `pom.xml` does
 * not exist on JitPack, so documentation snippets must not use it. Falls back to
 * the pom version when the checkout has no tags (a `wiki/`-only copy).
 */
const vars: Readonly<Record<string, string>> = {
  version: stableVersion
}

/**
 * Substitutes `{{key}}` placeholders in the raw Markdown source. Running before
 * `normalize` means the substitution also happens inside fenced code blocks,
 * which is exactly where dependency snippets live.
 */
export function floydVersionVars(md: MarkdownRenderer): void {
  md.core.ruler.before('normalize', 'floyd-version-vars', (state) => {
    state.src = state.src.replace(
      /\{\{\s*([\w.-]+)\s*\}\}/g,
      (placeholder: string, key: string) => vars[key] ?? placeholder
    )
  })
}
