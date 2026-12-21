import crypto from 'node:crypto'

export const ROLE_HOME = {
  RESIDENT: '/resident/orders',
  COLLECTOR: '/collector/tasks',
  STATION: '/station',
  RECYCLER: '/recycler',
  ADMIN: '/admin/dispatch',
}

export const DEMO_ACCOUNTS = [
  { username: 'resident1', password: '123456', role: 'RESIDENT', label: '居民 · 林晓雨' },
  { username: 'resident2', password: '123456', role: 'RESIDENT', label: '居民 · 赵明远（越权测试）' },
  { username: 'collector1', password: '123456', role: 'COLLECTOR', label: '回收员 · 陈致远' },
  { username: 'station1', password: '123456', role: 'STATION', label: '仓管 · 泉城回收站' },
  { username: 'recycler1', password: '123456', role: 'RECYCLER', label: '处置方 · 绿源处置中心' },
  { username: 'admin1', password: '123456', role: 'ADMIN', label: '管理员 · 周宁' },
]

export const db = {
  users: [],
  zones: [],
  categories: [],
  slots: [],
  orders: [],
  sessions: new Map(),
}

function formatDate(d) {
  const year = d.getFullYear()
  const month = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function addDays(d, days) {
  const copy = new Date(d)
  copy.setDate(copy.getDate() + days)
  return copy
}

export function localDateString(date = new Date()) {
  return formatDate(date)
}

export function nowIso() {
  return new Date().toISOString()
}

export function maskPhone(phone) {
  const raw = String(phone ?? '')
  if (raw.length < 7) return raw
  return `${raw.slice(0, 3)}****${raw.slice(-4)}`
}

export function resetDb() {
  db.users = [
    {
      id: 'user-resident-1',
      username: 'resident1',
      password: '123456',
      role: 'RESIDENT',
      displayName: '林晓雨',
      phone: '13812345678',
      createdAt: nowIso(),
    },
    {
      id: 'user-resident-2',
      username: 'resident2',
      password: '123456',
      role: 'RESIDENT',
      displayName: '赵明远',
      phone: '13900001111',
      createdAt: nowIso(),
    },
    {
      id: 'user-collector-1',
      username: 'collector1',
      password: '123456',
      role: 'COLLECTOR',
      displayName: '陈致远',
      phone: '13700002222',
      createdAt: nowIso(),
    },
    {
      id: 'user-station-1',
      username: 'station1',
      password: '123456',
      role: 'STATION',
      displayName: '泉城回收站',
      phone: '13600003333',
      createdAt: nowIso(),
    },
    {
      id: 'user-recycler-1',
      username: 'recycler1',
      password: '123456',
      role: 'RECYCLER',
      displayName: '绿源处置中心',
      phone: '13500004444',
      createdAt: nowIso(),
    },
    {
      id: 'user-admin-1',
      username: 'admin1',
      password: '123456',
      role: 'ADMIN',
      displayName: '周宁',
      phone: '13400005555',
      createdAt: nowIso(),
    },
  ]

  db.zones = [
    {
      id: 'zone-a',
      code: 'ZA',
      name: '泉城示范区 A',
      description: '历下区 · 泉城路街道',
      enabled: true,
    },
    {
      id: 'zone-b',
      code: 'ZB',
      name: '泉城示范区 B',
      description: '市中区 · 大观园街道',
      enabled: true,
    },
  ]

  db.categories = [
    { id: 'cat-phone', code: 'PHONE', name: '智能手机', riskLevel: 'HIGH', enabled: true },
    { id: 'cat-laptop', code: 'LAPTOP', name: '笔记本电脑', riskLevel: 'HIGH', enabled: true },
    { id: 'cat-tablet', code: 'TABLET', name: '平板电脑', riskLevel: 'HIGH', enabled: true },
    { id: 'cat-appliance', code: 'APPLIANCE', name: '小家电', riskLevel: 'LOW', enabled: true },
    { id: 'cat-hazard', code: 'HAZARDOUS', name: '工业危废', riskLevel: 'FORBIDDEN', enabled: true },
  ]

  const slotDefinitions = [
    { slotCode: '09:00-12:00', startTime: '09:00', endTime: '12:00', capacity: 2 },
    { slotCode: '14:00-17:00', startTime: '14:00', endTime: '17:00', capacity: 3 },
    { slotCode: '18:00-20:00', startTime: '18:00', endTime: '20:00', capacity: 1 },
  ]

  db.slots = []
  const today = new Date()
  for (const zone of db.zones) {
    for (let offset = 1; offset <= 7; offset += 1) {
      const slotDate = formatDate(addDays(today, offset))
      for (const definition of slotDefinitions) {
        db.slots.push({
          id: `slot-${zone.id}-${slotDate}-${definition.startTime.replace(':', '')}`,
          zoneId: zone.id,
          slotDate,
          slotCode: definition.slotCode,
          startTime: definition.startTime,
          endTime: definition.endTime,
          capacity: definition.capacity,
          version: 0,
        })
      }
    }
  }

  db.orders = []
  db.sessions.clear()
}

export function newSession(user) {
  const token = crypto.randomBytes(24).toString('hex')
  db.sessions.set(token, user.id)
  return token
}

export function findUserByToken(token) {
  const userId = db.sessions.get(token)
  if (!userId) return null
  return db.users.find((user) => user.id === userId) ?? null
}

export function publicUser(user) {
  return {
    id: user.id,
    username: user.username,
    role: user.role,
    displayName: user.displayName,
    maskedPhone: maskPhone(user.phone),
  }
}

export const OCCUPYING_STATUSES = new Set(['Scheduled', 'Assigned', 'Collected'])

export function slotOccupied(slot) {
  return db.orders.filter(
    (order) =>
      order.zoneId === slot.zoneId &&
      order.slotDate === slot.slotDate &&
      order.slotCode === slot.slotCode &&
      OCCUPYING_STATUSES.has(order.status),
  ).length
}

export function metaView(admin = false) {
  return {
    zones: db.zones
      .filter((zone) => admin || zone.enabled)
      .map((zone) => ({ id: zone.id, code: zone.code, name: zone.name, enabled: zone.enabled, description: zone.description })),
    categories: db.categories.map((category) => ({ ...category })),
    slots: db.slots.map((slot) => ({
      ...slot,
      occupied: slotOccupied(slot),
      remaining: Math.max(0, slot.capacity - slotOccupied(slot)),
    })),
  }
}

export function nextOrderNo() {
  const today = formatDate(new Date()).replaceAll('-', '')
  const prefix = `E${today}`
  const sequence = db.orders.filter((order) => order.orderNo.startsWith(prefix)).length + 1
  return `${prefix}${String(sequence).padStart(4, '0')}`
}

export function serializeEvent(event) {
  return {
    id: event.id,
    eventType: event.eventType,
    fromStatus: event.fromStatus,
    toStatus: event.toStatus,
    actorId: event.actorId,
    actorRole: event.actorRole,
    actorName: event.actorName,
    createdAt: event.createdAt,
    note: event.note ?? null,
  }
}

export function serializeOrder(order, { withEvents = false } = {}) {
  const zone = db.zones.find((item) => item.id === order.zoneId)
  const resident = db.users.find((item) => item.id === order.residentId)
  const collector = order.assignment
    ? db.users.find((item) => item.id === order.assignment.collectorId)
    : null

  return {
    id: order.id,
    orderNo: order.orderNo,
    residentId: order.residentId,
    residentName: resident?.displayName ?? '居民',
    zoneId: order.zoneId,
    zoneName: zone?.name ?? '未配置服务区',
    slotDate: order.slotDate,
    slotCode: order.slotCode,
    addressText: order.addressText,
    phone: maskPhone(order.phone),
    status: order.status,
    batchNo: order.batchNo,
    rejectReasonCode: order.rejectReasonCode,
    residentConfirmedAt: order.residentConfirmedAt,
    createdAt: order.createdAt,
    updatedAt: order.updatedAt,
    items: order.items.map((item) => ({
      id: item.id,
      categoryId: item.categoryId,
      categoryName: item.category?.name ?? '未知品类',
      categoryCode: item.category?.code ?? 'UNKNOWN',
      riskLevel: item.category?.riskLevel ?? 'LOW',
      quantity: item.quantity,
    })),
    riskAck: order.riskAck,
    assignment: order.assignment
      ? {
          collectorId: order.assignment.collectorId,
          collectorName: collector?.displayName ?? '回收员',
          assignedAt: order.assignment.assignedAt,
          active: true,
        }
      : null,
    certificate: order.certificate
      ? {
          certNo: order.certificate.certNo,
          issuedAt: order.certificate.issuedAt,
        }
      : null,
    events: withEvents ? order.events.map(serializeEvent) : undefined,
  }
}
