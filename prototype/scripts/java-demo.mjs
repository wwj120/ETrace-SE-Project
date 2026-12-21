// Run a fresh H2 instance and serve the production Vue build on the same origin.
import { spawn, spawnSync } from 'node:child_process'
import { once } from 'node:events'
import { existsSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { preview } from 'vite'

const jar = fileURLToPath(new URL('../../backend/target/etrace-backend-1.0.0.jar', import.meta.url))
if (!existsSync(jar)) throw new Error('请先在项目根目录执行 mvn -f backend/pom.xml verify')
// On Windows the PATH entry can be a launcher that forks a separate JVM.
const settings = spawnSync('java', ['-XshowSettings:properties', '-version'], { encoding: 'utf8', windowsHide: true })
const home = settings.stderr?.match(/java\.home = (.+)/)?.[1].trim() ?? process.env.JAVA_HOME
if (!home) throw new Error('需要 JDK 17 或以上版本')
const java = spawn(home + '/bin/java', ['-jar', jar, '--server.address=127.0.0.1', '--server.port=0'],
  { windowsHide: true, stdio: ['ignore', 'pipe', 'inherit'] })
let server
const close = () => {
  server?.httpServer.close()
  java.kill()
}
process.on('SIGINT', close)
process.on('SIGTERM', close)
try {
  const port = await new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error('Java startup timeout')), 90000)
    java.on('error', reject)
    java.on('exit', () => { clearTimeout(timer); reject(new Error('Java stopped')) })
    let log = ''
    java.stdout.on('data', chunk => {
      log = (log + chunk).slice(-6000)
      if (process.env.DEBUG || chunk.toString().includes('ERROR')) process.stdout.write(chunk)
      const match = /Tomcat started on port (\d+)/.exec(log)
      if (match) { clearTimeout(timer); resolve(match[1]) }
    })
  })
  const argv = process.argv.slice(2)
  server = await preview({
    configFile: false, root: 'frontend',
    preview: { host: '127.0.0.1', port: argv.length ? 0 : 4173,
      proxy: { '/api': 'http://127.0.0.1:' + port } },
  })
  const base = 'http://127.0.0.1:' + server.httpServer.address().port
  console.log('Vue + Java', base)
  if (argv.length) {
    const child = spawn(process.execPath, ['scripts/capture-screenshots.mjs', '--java', ...argv],
      { env: { ...process.env, ETRACE_BASE_URL: base }, windowsHide: true, stdio: 'inherit' })
    const [code] = await once(child, 'exit')
    process.exitCode = code ?? 1
  } else {
    await once(java, 'exit')
  }
} finally {
  close()
}
