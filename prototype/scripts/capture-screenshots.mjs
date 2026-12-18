import { chromium } from 'playwright-core'
import fs from 'node:fs'
import path from 'node:path'
import { BASE_URL, resetDemo } from './demo-api.mjs'

const prototypeRoot = path.resolve(import.meta.dirname, '..')
const projectRoot = path.resolve(prototypeRoot, '..')
const assets = path.join(projectRoot, 'assets')
fs.mkdirSync(assets, { recursive: true })

await resetDemo()

const browser = await chromium.launch({
  executablePath:
    process.env.EDGE_PATH || 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
  headless: true,
  args: ['--no-sandbox'],
})
const context = await browser.newContext({
  viewport: { width: 1920, height: 1080 },
  deviceScaleFactor: 1,
})
const page = await context.newPage()
const browserErrors = []
page.on('console', (message) => {
  if (message.type() === 'error') browserErrors.push(`console: ${message.text()}`)
})
page.on('pageerror', (error) => browserErrors.push(`pageerror: ${error.message}`))

async function shot(filename) {
  await page.screenshot({ path: path.join(assets, filename) })
  console.log('captured', filename)
}

async function switchRole(label) {
  await page.locator('.switch-trigger').click()
  await page.locator('.el-dropdown-menu__item').filter({ hasText: label }).click()
  await page.waitForLoadState('networkidle')
}

async function loginResident() {
  await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' })
  await page.locator('[data-testid="demo-resident1"]').click()
  await page.locator('[data-testid="login-submit"]').click()
  await page.waitForURL('**/resident/orders')
  await page.waitForLoadState('networkidle')
}

await loginResident()

// 01 — 居民新建预约页
await page.goto(`${BASE_URL}/resident/create`, { waitUntil: 'networkidle' })
await page.locator('[data-testid="fill-demo"]').click()
await page.waitForTimeout(4200)
await shot('fig-ui-01-create-order.png')
await page.locator('[data-testid="submit-order"]').click()
await page.waitForURL('**/resident/orders**')
await page.waitForLoadState('networkidle')
const orderNo = new URL(page.url()).searchParams.get('created')
if (!orderNo) throw new Error('创建预约后未拿到订单号')
console.log('flow order', orderNo)

// 派单
await switchRole('周宁')
await page.waitForURL('**/admin/dispatch')
await page.locator('[data-testid="assign-button"]').first().click()
await page.waitForTimeout(800)

// 居民确认现场交接（不确认风险），随后打开风险确认弹窗
await switchRole('林晓雨')
await page.waitForURL('**/resident/orders')
await page.locator('[data-testid="confirm-handover"]').click()
await page.locator('[data-testid="confirm-handover"]').waitFor({ state: 'detached' })
await page.waitForTimeout(3600)

// 03a — 高风险风险知晓确认弹窗
await page.locator('[data-testid="risk-ack-button"]').click()
await page.waitForSelector('.risk-dialog')
await page.waitForTimeout(900)
await shot('fig-ui-03a-risk-ack.png')

// 完成风险确认
await page.locator('.ack-option').filter({ hasText: '我已自行清除' }).click()
await page.locator('[data-testid="risk-submit"]').click()
await page.locator('.risk-dialog').waitFor({ state: 'hidden' })
await page.waitForTimeout(3600)

// 揽收成功
await switchRole('陈致远')
await page.waitForURL('**/collector/tasks')
await page.locator('[data-testid="collect-button"]').click()
await page.waitForSelector('.success-panel')
await page.waitForTimeout(900)
await shot('fig-ui-03b-collect-success.png')
await page.waitForTimeout(3600)

// 站点入库 / 出站
await switchRole('泉城回收站')
await page.waitForURL('**/station')
await page.waitForLoadState('networkidle')
await page.locator('[data-testid="station-checkin"]').click()
await page.waitForTimeout(3600)
await page.locator('[data-testid="station-outbound"]').click()
await page.waitForTimeout(400)
const batchInput = page.getByTestId('batch-no')
const tag = await batchInput.evaluate((element) => element.tagName)
if (tag === 'INPUT') await batchInput.fill('B20261218-01')
else await batchInput.locator('input').fill('B20261218-01')
await page.locator('[data-testid="outbound-submit"]').click()
await page.waitForTimeout(3600)

// 处置方接收
await switchRole('绿源处置中心')
await page.waitForURL('**/recycler')
await page.waitForLoadState('networkidle')
await page.locator('[data-testid="receive-button"]').click()
await page.waitForSelector('.receive-success')
await page.waitForTimeout(3600)

// 居民导出凭证
await switchRole('林晓雨')
await page.waitForURL('**/resident/orders')
await page.locator('[data-testid="export-certificate"]').click()
await page.waitForURL('**/certificate')
await page.waitForSelector('.certificate-frame')
await page.frameLocator('.certificate-frame').getByText('本凭证为教学演示凭证，不构成法定环保文书。').waitFor()
await page.waitForTimeout(700)
await shot('fig-ui-05-certificate.png')

// 04 — 完整监管链时间线（Certified 后共 8 条事件）
await page.goto(`${BASE_URL}/orders/${encodeURIComponent(orderNo)}`, { waitUntil: 'networkidle' })
await page.waitForFunction(() => document.querySelectorAll('.custody-timeline .el-timeline-item').length === 8)
await page.waitForTimeout(700)
await shot('fig-ui-04-custody-timeline.png')

console.log('browser errors:', browserErrors.length ? browserErrors.join('\n') : 'none')
console.log('screenshots in', assets)
await browser.close()
