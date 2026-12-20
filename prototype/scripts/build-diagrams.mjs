import { spawnSync } from 'node:child_process'
import { existsSync, readdirSync } from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const projectRoot = fileURLToPath(new URL('../../', import.meta.url))
const assetDir = path.join(projectRoot, 'assets')
const sourceDir = path.join(assetDir, 'diagrams', 'source')
const jar = path.resolve(process.env.PLANTUML_JAR || path.join(projectRoot, 'plantuml.jar'))
const outputDir = path.resolve(process.argv[2] || assetDir)

if (!existsSync(jar)) {
  console.error('请通过 PLANTUML_JAR 指定 PlantUML jar 的路径。')
  process.exit(1)
}

const sources = readdirSync(sourceDir)
  .filter((file) => file.endsWith('.puml'))
  .map((file) => path.join(sourceDir, file))
const result = spawnSync(
  'java',
  ['-jar', jar, '-failfast2', '-tpng', '-charset', 'UTF-8', '-o', outputDir, ...sources],
  { stdio: 'inherit' },
)

if (result.error) console.error(result.error.message)
process.exitCode = result.status ?? 1
