export const BASE_URL = process.env.ETRACE_BASE_URL || 'http://127.0.0.1:8080'

async function call(path, { method = 'GET', token, body } = {}) {
  const response = await fetch(`${BASE_URL}${path}`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const text = await response.text()
  const data = text ? JSON.parse(text) : null
  if (!response.ok) {
    const error = new Error(data?.message || `HTTP ${response.status}`)
    error.status = response.status
    error.code = data?.code
    error.data = data
    throw error
  }
  return data
}

export async function apiLogin(username, password = '123456') {
  return call('/api/auth/login', { method: 'POST', body: { username, password } })
}

export async function resetDemo() {
  const admin = await apiLogin('admin1')
  await call('/api/demo/reset', { method: 'POST', token: admin.token, body: {} })
}

export async function getOrders(token, query = '') {
  return call(`/api/orders${query}`, { token })
}

export async function createAssignedConfirmedOrder() {
  const resident = await apiLogin('resident1')
  const meta = await call('/api/meta/init', { token: resident.token })
  const zone = meta.zones.find((item) => item.id === 'zone-a') ?? meta.zones[0]
  const slot = meta.slots.find(
    (item) => item.zoneId === zone.id && item.remaining > 0,
  )
  if (!slot) throw new Error('no free slot in demo data')

  const order = await call('/api/orders', {
    method: 'POST',
    token: resident.token,
    body: {
      zoneId: zone.id,
      slotDate: slot.slotDate,
      slotCode: slot.slotCode,
      addressText: '山东省济南市历下区泉城路 88 号 3 单元 502',
      phone: '13812345678',
      items: [
        { categoryId: 'cat-phone', quantity: 1 },
        { categoryId: 'cat-appliance', quantity: 1 },
      ],
    },
  })

  const admin = await apiLogin('admin1')
  const collectors = await call('/api/users?role=COLLECTOR', { token: admin.token })
  const collector = collectors[0]
  await call(`/api/orders/${encodeURIComponent(order.id)}/assign`, {
    method: 'POST',
    token: admin.token,
    body: { collectorId: collector.id },
  })
  await call(`/api/orders/${encodeURIComponent(order.id)}/confirm-handover`, {
    method: 'POST',
    token: resident.token,
    body: {},
  })

  return {
    order: await call(`/api/orders/${encodeURIComponent(order.id)}`, { token: resident.token }),
    resident,
    admin,
    collector,
    collectorUser: await apiLogin('collector1'),
  }
}
