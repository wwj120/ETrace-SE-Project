import { chromium } from 'playwright-core'
import assert from 'node:assert/strict'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { BASE_URL, resetDemo } from './demo-api.mjs'

const projectRoot = fileURLToPath(new URL('../../', import.meta.url))
const assets = path.join(projectRoot, 'assets')
const mobile = process.argv.includes('--mobile')
const checkOnly = mobile || process.argv.includes('--check')
if (!checkOnly) fs.mkdirSync(assets, { recursive: true })

const browser = await chromium.launch({
  executablePath:
    process.env.EDGE_PATH || 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
  headless: true,
  args: ['--no-sandbox'],
})
const context = await browser.newContext({
  viewport: mobile ? { width: 390, height: 844 } : { width: 1920, height: 1080 },
  deviceScaleFactor: 1,
})
const page = await context.newPage()
page.setDefaultTimeout(12000)
const browserErrors = []
const apiFailures = []
page.on('response', (response) => {
  const { pathname } = new URL(response.url())
  if (response.status() < 400) return
  if (response.status() === 409 && pathname.endsWith('/collect')) return
  console.error(response.status(), pathname)
  apiFailures.push(`${response.status()} ${response.request().method()} ${pathname}`)
})
page.on('console', (message) => {
  if (message.type() !== 'error') return
  if (message.text().endsWith('409 (Conflict)')) return
  browserErrors.push(`console: ${message.text()}`)
})
page.on('pageerror', (error) => browserErrors.push(`pageerror: ${error.message}`))

async function shot(filename, fullPage = false) {
  if (mobile) {
    const overflow = await page.locator('html').evaluate((root) => root.scrollWidth > root.clientWidth)
    assert.equal(overflow, false, `Horizontal overflow at ${filename}`)
  }
  if (checkOnly) return
  await page.screenshot({ path: path.join(assets, filename), fullPage })
  console.log('captured', filename)
}

async function settleScreenshot(delay) {
  if (!checkOnly) await page.waitForTimeout(delay)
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

try {
  if (!process.argv.includes('--java')) await resetDemo()
  let createdId
  page.on('response', async (res) => {
    if (res.request().method() === 'POST' && res.url().endsWith('/api/orders') && res.status() === 201) {
      createdId = (await res.json()).id
    }
  })
  await loginResident()

  // 01 — 居民新建预约页
  await page.goto(`${BASE_URL}/resident/create`, { waitUntil: 'networkidle' })
  await page.getByText('已填写 0 / 3 项', { exact: true }).waitFor()
  await page.locator('[data-testid="fill-demo"]').click()
  await page.getByText('已填写 3 / 3 项', { exact: true }).waitFor()
  await settleScreenshot(400)
  await shot('fig-ui-01-create-order.png')
  await page.locator('[data-testid="submit-order"]').click()
  await page.waitForURL('**/resident/orders**')
  await page.waitForLoadState('networkidle')
  const orderNo = new URL(page.url()).searchParams.get('created')
  if (!orderNo) throw new Error('创建预约后未拿到订单号')
  console.log('flow order', orderNo)

  const search = page.getByRole('textbox', { name: '搜索订单' })
  await search.fill('不匹配的订单编号')
  await page.getByText('没有符合条件的订单', { exact: true }).waitFor()
  await search.fill(orderNo.toLowerCase())
  await page.locator('.order-table').getByRole('button', { name: orderNo, exact: true }).waitFor()
  await page.getByRole('group', { name: '按订单状态筛选' })
    .getByRole('button', { name: /已完成/ }).click()
  await page.getByText('没有符合条件的订单', { exact: true }).waitFor()
  await page.getByRole('button', { name: '重置', exact: true }).click()
  await page.locator('.order-table').getByRole('button', { name: orderNo, exact: true }).waitFor()

  // 派单
  await switchRole('周宁')
  await page.waitForURL('**/admin/dispatch')
  const assigned = page.waitForResponse((response) =>
    response.request().method() === 'POST' && response.url().endsWith('/assign'),
  )
  await page.locator('[data-testid="assign-button"]').first().click()
  assert.equal((await (await assigned).json()).status, 'Assigned')

  // 确认交接后先验证服务端门禁，再完成风险确认。
  await switchRole('林晓雨')
  await page.waitForURL('**/resident/orders')
  await page.locator('[data-testid="confirm-handover"]').click()
  await page.locator('[data-testid="confirm-handover"]').waitFor({ state: 'detached' })
  await switchRole('陈致远')
  await page.waitForURL('**/collector/tasks')
  const collectBlocked = page.waitForResponse((response) =>
    response.request().method() === 'POST' && response.url().endsWith('/collect'),
  )
  await page.getByTestId('collect-button').click()
  const blocked = await collectBlocked
  assert.equal(blocked.status(), 409)
  assert.equal((await blocked.json()).code, 'RISK_GATE_BLOCKED')
  await page.getByText('[RISK_GATE_BLOCKED]', { exact: true }).waitFor()
  await settleScreenshot(450)
  await shot('fig-ui-02-risk-gate-blocked.png')
  await page.getByRole('button', { name: '关闭错误提示' }).click()
  console.log('verified HTTP 409 RISK_GATE_BLOCKED')
  await switchRole('林晓雨')
  await page.waitForURL('**/resident/orders')

  // 03a — 高风险风险知晓确认弹窗
  await page.locator('[data-testid="risk-ack-button"]').click()
  await page.waitForSelector('.risk-dialog')
  await settleScreenshot(900)
  await shot('fig-ui-03a-risk-ack.png')

  // 完成风险确认
  await page.locator('.ack-option').filter({ hasText: '我已自行清除' }).click()
  await page.locator('[data-testid="risk-submit"]').click()
  await page.locator('.risk-dialog').waitFor({ state: 'hidden' })
  await settleScreenshot(3600)

  // 揽收成功
  await switchRole('陈致远')
  await page.waitForURL('**/collector/tasks')
  await page.locator('[data-testid="collect-button"]').click()
  await page.waitForSelector('.success-panel')
  await settleScreenshot(900)
  await shot('fig-ui-03b-collect-success.png')
  await settleScreenshot(3600)

  // 站点入库 / 出站
  await switchRole('泉城回收站')
  await page.waitForURL('**/station')
  await page.waitForLoadState('networkidle')
  await page.locator('[data-testid="station-checkin"]').click()
  await settleScreenshot(3600)
  await page.locator('[data-testid="station-outbound"]').click()
  const batchInput = page.getByTestId('batch-no')
  const tag = await batchInput.evaluate((element) => element.tagName)
  if (tag === 'INPUT') await batchInput.fill('B20261218-01')
  else await batchInput.locator('input').fill('B20261218-01')
  await page.locator('[data-testid="outbound-submit"]').click()
  await settleScreenshot(3600)

  // 处置方接收
  await switchRole('绿源处置中心')
  await page.waitForURL('**/recycler')
  await page.waitForLoadState('networkidle')
  await page.locator('[data-testid="receive-button"]').click()
  await page.waitForSelector('.receive-success')
  await settleScreenshot(3600)

  // 居民导出凭证
  await switchRole('林晓雨')
  await page.waitForURL('**/resident/orders')
  const certificateMethods = []
  page.on('request', (request) => {
    if (request.url().includes('/api/orders/') && request.url().endsWith('/certificate')) {
      certificateMethods.push(request.method())
    }
  })
  await page.locator('[data-testid="export-certificate"]').click()
  await page.waitForURL('**/certificate')
  await page.waitForSelector('.certificate-frame')
  await page.frameLocator('.certificate-frame').getByText('本凭证为教学演示凭证，不构成法定环保文书。').waitFor()
  assert.deepEqual(certificateMethods, ['POST', 'GET'])
  if (mobile) {
    const overflow = await page.frameLocator('.certificate-frame').locator('html')
      .evaluate((root) => root.scrollWidth > root.clientWidth)
    assert.equal(overflow, false, 'Horizontal overflow in the certificate')
  }
  await settleScreenshot(700)
  await shot('fig-ui-05-certificate.png')

  // 04 — 完整监管链时间线（Certified 后共 8 条事件）
  await page.goto(`${BASE_URL}/orders/${encodeURIComponent(createdId ?? orderNo)}`, { waitUntil: 'networkidle' })
  await page.waitForFunction(() => document.querySelectorAll('.custody-timeline .el-timeline-item').length === 8)
  assert.equal(await page.locator('.custody-timeline .event-data').count(), 0)
  await page.getByText('显示事件代码', { exact: true }).click()
  assert.equal(await page.locator('.custody-timeline .event-data').count(), 8)
  await settleScreenshot(700)
  await shot('fig-ui-04-custody-timeline.png', true)

  if (process.argv.includes('--measure')) {
    const durations = []
    const url = page.url()
    for (let i = 0; i < 30; i++) {
      const start = performance.now()
      await page.goto(url, { waitUntil: 'domcontentloaded' })
      await page.locator('.custody-timeline .el-timeline-item').nth(7).waitFor()
      durations.push(Math.round(performance.now() - start))
    }
    const p95 = durations.slice().sort((a, b) => a - b)[Math.ceil(0.95 * durations.length) - 1]
    console.log(JSON.stringify({ samplesMs: durations, p95 }))
    await page.goto(BASE_URL + '/resident/create', { waitUntil: 'networkidle' })
    await page.evaluate(() => {
      window.bookingClicks = 0
      document.addEventListener('click', () => { window.bookingClicks++ }, true)
    })
    await page.getByTestId('zone-select').locator('button').first().click()
    await page.getByTestId('slot-select').locator('button:enabled').first().click()
    await page.getByPlaceholder('街道、门牌号、单元房号').fill('泉城路 8 号')
    await page.getByPlaceholder('演示用 11 位手机号').fill('13812345678')
    await page.getByText('选择回收品类', { exact: true }).first().click()
    await page.getByRole('option', { name: /小家电/ }).click()
    await page.getByTestId('submit-order').click()
    await page.waitForURL('**/resident/orders**')
    const clicks = await page.evaluate(() => window.bookingClicks)
    console.log('Single-item booking clicks (keyboard input, default date)', clicks)
    assert.equal(clicks, 5)
  }
  assert.deepEqual(browserErrors, [])
  assert.deepEqual(apiFailures, [])
  console.log('Verified certificate issue/preview and all 8 custody events')
  if (!checkOnly) console.log('screenshots in', assets)
} finally {
  await browser.close()
}
