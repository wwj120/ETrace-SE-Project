function escapeHtml(value) {
  return String(value ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#039;')
}

const dateTimeFormatter = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
  hour12: false,
})

export function formatDateTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return escapeHtml(value)
  return dateTimeFormatter.format(date).replaceAll('/', '-')
}

const eventLabels = {
  ORDER_SCHEDULED: '创建预约',
  ORDER_ASSIGNED: '派单',
  RISK_ACKNOWLEDGED: '高风险知情确认',
  COLLECTED: '回收员揽收',
  REJECTED: '拒收',
  AT_STATION: '站点入库',
  OUTBOUND: '批次出站',
  RECEIVED_BY_RECYCLER: '处置方接收',
  CERTIFIED: '凭证出具',
  EXCEPTION: '挂起异常',
  EXCEPTION_RESOLVED: '异常恢复',
  CANCELLED: '取消订单',
}

const riskLabels = { HIGH: '高风险', LOW: '低风险', FORBIDDEN: '禁收' }
const ackLabels = {
  SELF_WIPE_DECLARED: '居民自行清除并声明',
  STATION_WIPE_REQUESTED: '到站后专业清除（教学演示）',
}

export function eventLabel(type) {
  return eventLabels[type] ?? type
}

export function renderCertificate(order) {
  const issuedAt = order.certificate?.issuedAt ?? new Date().toISOString()
  const certNo = order.certificate?.certNo ?? `CERT-${order.orderNo}`
  const items = order.items
    .map(
      (item) => `
        <tr>
          <td>${escapeHtml(item.category?.name ?? '未知品类')}</td>
          <td>${escapeHtml(item.category?.code ?? '—')}</td>
          <td><span class="pill ${escapeHtml(item.category?.riskLevel ?? 'LOW')}">${escapeHtml(riskLabels[item.category?.riskLevel] ?? item.category?.riskLevel)}</span></td>
          <td class="num">${escapeHtml(item.quantity)}</td>
        </tr>`,
    )
    .join('')

  const events = order.events
    .map(
      (event) => `
        <li>
          <span class="dot"></span>
          <div class="event-line">
            <strong>${escapeHtml(eventLabel(event.eventType))}</strong>
            <span class="muted">${escapeHtml(formatDateTime(event.createdAt))}</span>
            <span class="muted">${escapeHtml(event.fromStatus ?? '—')} → ${escapeHtml(event.toStatus)} · ${escapeHtml(event.actorName)}</span>
          </div>
        </li>`,
    )
    .join('')

  const ack = order.riskAck
    ? `<div class="ack">
         <div><span class="muted">确认方式</span><strong>${escapeHtml(ackLabels[order.riskAck.method] ?? order.riskAck.method)}</strong></div>
         <div><span class="muted">告知文案版本</span><strong>${escapeHtml(order.riskAck.textVersion)}</strong></div>
         <div><span class="muted">确认时间</span><strong>${escapeHtml(formatDateTime(order.riskAck.acknowledgedAt))}</strong></div>
       </div>`
    : '<p class="muted">本订单无高风险品类，无需风险知情确认。</p>'

  return `<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>ETrace 回收凭证 ${escapeHtml(order.orderNo)}</title>
  <style>
    :root {
      color-scheme: light;
      --cert-ink: #252b30;
      --cert-muted: #555f66;
      --cert-brand: #2e4b62;
      --cert-canvas: #f5f3ef;
      --cert-fill: #f8f7f4;
      --cert-brand-fill: #f0f4f7;
      --cert-line: #dedbd5;
      --cert-line-soft: #ece9e4;
    }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      background: var(--cert-canvas);
      color: var(--cert-ink);
      font-family: "Microsoft YaHei", "PingFang SC", "Noto Sans SC", Arial, sans-serif;
    }
    .sheet {
      width: min(1120px, calc(100% - 20px));
      margin: 10px auto;
      padding: 24px 38px 22px;
      background: #ffffff;
      border-top: 6px solid var(--cert-brand);
      box-shadow: 0 18px 50px rgba(27, 41, 53, .14);
      position: relative;
    }
    .watermark {
      position: absolute;
      right: 30px;
      top: 88px;
      font-size: 72px;
      font-weight: 800;
      color: rgba(46, 75, 98, .04);
      transform: rotate(-18deg);
      pointer-events: none;
      white-space: nowrap;
    }
    header { display: flex; justify-content: space-between; gap: 18px; border-bottom: 1px solid var(--cert-line); padding-bottom: 12px; }
    .brand { display: flex; align-items: center; gap: 10px; }
    .logo {
      width: 38px; height: 38px; border-radius: 11px; background: var(--cert-brand); color: #fff;
      display: grid; place-items: center; font-size: 20px; font-weight: 800; letter-spacing: -1px;
    }
    .brand h1 { font-size: 22px; margin: 0; letter-spacing: .3px; }
    .brand p { margin: 3px 0 0; color: var(--cert-muted); font-size: 11px; }
    .title { text-align: right; }
    .title h2 { margin: 0; font-size: 19px; letter-spacing: 2px; color: var(--cert-brand); }
    .title p { margin: 4px 0 0; font-size: 11px; color: var(--cert-muted); }
    .meta-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 3px 22px; margin: 12px 0 7px; font-size: 11.5px; }
    .meta-grid div { display: flex; align-items: baseline; justify-content: space-between; gap: 10px; min-width: 0; border-bottom: 1px dashed var(--cert-line); padding: 4px 0; }
    .muted { color: var(--cert-muted); }
    .meta-grid strong { color: var(--cert-ink); text-align: right; overflow-wrap: anywhere; }
    section { margin-top: 10px; }
    h3 { font-size: 14px; margin: 0 0 6px; color: var(--cert-brand); display: flex; align-items: center; gap: 6px; }
    h3::before { content: ""; width: 4px; height: 15px; border-radius: 4px; background: var(--cert-brand); }
    table { width: 100%; border-collapse: collapse; font-size: 11.5px; }
    th { text-align: left; font-weight: 600; color: var(--cert-ink); background: var(--cert-fill); padding: 6px 8px; border-bottom: 1px solid var(--cert-line); }
    td { padding: 6px 8px; border-bottom: 1px solid var(--cert-line-soft); }
    .num { text-align: right; }
    .pill { padding: 1px 6px; border-radius: 999px; font-size: 8.5px; font-weight: 600; }
    .pill.HIGH { background: #fff3e3; color: #864e21; }
    .pill.LOW { background: var(--cert-fill); color: var(--cert-ink); }
    .pill.FORBIDDEN { background: #fff4f2; color: #b42318; }
    ol.timeline { list-style: none; margin: 0; padding: 0 0 0 14px; position: relative; }
    ol.timeline::before { content: ""; position: absolute; left: 2px; top: 5px; bottom: 5px; width: 1px; background: var(--cert-line); }
    ol.timeline li { position: relative; display: flex; gap: 8px; padding: 0 0 4px; font-size: 10.5px; line-height: 1.5; }
    ol.timeline .dot { width: 7px; height: 7px; border-radius: 50%; background: var(--cert-brand); box-shadow: 0 0 0 2px var(--cert-brand-fill); margin-top: 4px; flex: 0 0 auto; margin-left: -14px; position: relative; z-index: 1; }
    ol.timeline .event-line { display: flex; flex-wrap: wrap; gap: 1px 8px; }
    ol.timeline strong { display: inline-block; min-width: 76px; color: var(--cert-ink); }
    .ack { display: grid; grid-template-columns: 1fr 1fr 1fr; gap: 8px; background: var(--cert-brand-fill); border: 1px solid var(--cert-line); border-radius: 8px; padding: 9px 11px; font-size: 10.5px; }
    .ack div { display: flex; flex-direction: column; gap: 2px; }
    .ack strong { font-size: 11px; }
    .declaration {
      margin-top: 12px;
      padding: 11px 14px;
      border: 1.5px solid #d92d20;
      border-radius: 8px;
      background: #fff7f6;
      color: #9f1c14;
      font-size: 13px;
      font-weight: 700;
      line-height: 1.5;
    }
    .declaration small { display: block; font-weight: 400; color: #8b4b45; margin-top: 2px; font-size: 10px; }
    footer { display: flex; justify-content: space-between; margin-top: 9px; color: var(--cert-muted); font-size: 10.5px; }
    @media screen and (max-width: 620px) {
      .sheet { margin: 0; width: 100%; padding: 16px; }
      header, footer { flex-direction: column; gap: 8px; }
      .title { text-align: left; }
      .brand h1 { font-size: 18px; }
      .meta-grid, .ack { grid-template-columns: minmax(0, 1fr); }
      .watermark { display: none; }
      th, td { padding: 6px 4px; overflow-wrap: anywhere; }
    }
    @media print {
      body { background: #fff; }
      .sheet { margin: 0; box-shadow: none; width: auto; }
    }
  </style>
</head>
<body>
  <main class="sheet">
    <div class="watermark">教学演示</div>
    <header>
      <div class="brand">
        <div class="logo">E</div>
        <div>
          <h1>ETrace 电子废弃物回收凭证</h1>
          <p>Electronic Waste Pickup &amp; Chain of Custody</p>
        </div>
      </div>
      <div class="title">
        <h2>回收凭证</h2>
        <p>CC-ETRACE-DEMO</p>
      </div>
    </header>

    <div class="meta-grid">
      <div><span class="muted">凭证编号</span><strong>${escapeHtml(certNo)}</strong></div>
      <div><span class="muted">生成时间</span><strong>${escapeHtml(formatDateTime(issuedAt))}</strong></div>
      <div><span class="muted">订单号</span><strong>${escapeHtml(order.orderNo)}</strong></div>
      <div><span class="muted">当前状态</span><strong>${escapeHtml(order.status)}</strong></div>
      <div><span class="muted">居民</span><strong>${escapeHtml(order.resident?.displayName ?? '—')}</strong></div>
      <div><span class="muted">联系电话</span><strong>${escapeHtml(order.phoneMasked)}</strong></div>
      <div><span class="muted">服务区</span><strong>${escapeHtml(order.zone?.name ?? '—')}</strong></div>
      <div><span class="muted">预约时段</span><strong>${escapeHtml(order.slotDate)} ${escapeHtml(order.slotCode)}</strong></div>
      <div><span class="muted">上门地址</span><strong>${escapeHtml(order.addressText)}</strong></div>
      <div><span class="muted">回收员</span><strong>${escapeHtml(order.assignment?.collectorName ?? '—')}</strong></div>
    </div>

    <section>
      <h3>品类明细</h3>
      <table>
        <thead>
          <tr><th>品类</th><th>编码</th><th>风险等级</th><th class="num">数量</th></tr>
        </thead>
        <tbody>${items}</tbody>
      </table>
    </section>

    <section>
      <h3>监管链记录</h3>
      <ol class="timeline">${events}</ol>
    </section>

    <section>
      <h3>高风险设备知情确认摘要</h3>
      ${ack}
    </section>

    <div class="declaration" role="note">
      本凭证为教学演示凭证，不构成法定环保文书。
      <small>BR-10 · 仅用于软件工程课程设计与原型演示，不作为实际电子废弃物回收、处置或数据销毁的法律证明。</small>
    </div>

    <footer>
      <span>ETrace · 全链路溯源原型</span>
      <span>凭证校验码：${escapeHtml(certNo)}</span>
    </footer>
  </main>
</body>
</html>`
}
