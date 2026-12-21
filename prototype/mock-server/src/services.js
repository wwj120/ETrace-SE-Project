import crypto from 'node:crypto'
import {
  OCCUPYING_STATUSES,
  db,
  metaView,
  newSession,
  nextOrderNo,
  nowIso,
  publicUser,
  serializeOrder,
  slotOccupied,
} from './store.js'
import { ApiError, ERROR_CODES, STATUS, validationError } from './errors.js'
import { riskGate } from './domain/riskGate.js'
import {
  ORDER_STATUS,
  SUSPENDABLE_STATUSES,
  TERMINAL_STATUSES,
  illegalTransition,
  transitionOrder,
} from './domain/orderFsm.js'
import { renderCertificate } from './certificate.js'

const ACK_METHODS = new Set(['SELF_WIPE_DECLARED', 'STATION_WIPE_REQUESTED'])
const RISK_LEVELS = new Set(['LOW', 'HIGH', 'FORBIDDEN'])
const SYSTEM_ACTOR = { id: 'system', role: 'SYSTEM', displayName: '系统' }

function forbidden(message = '当前角色无权执行该操作') {
  return new ApiError(STATUS.FORBIDDEN, ERROR_CODES.FORBIDDEN, message)
}

function notFound(message = '订单或资源不存在') {
  return new ApiError(STATUS.NOT_FOUND, ERROR_CODES.NOT_FOUND, message)
}

function requireRole(actor, ...roles) {
  if (!roles.includes(actor.role)) throw forbidden()
}

function findOrder(orderId) {
  const order = db.orders.find((item) => item.id === orderId || item.orderNo === orderId)
  if (!order) throw notFound('订单不存在')
  return order
}

function requireAvailableSlot({ zoneId, slotDate, slotCode }, orderId) {
  const slot = db.slots.find(
    (item) => item.zoneId === zoneId && item.slotDate === slotDate && item.slotCode === slotCode,
  )
  if (!slot || slotOccupied(slot) >= slot.capacity) {
    throw new ApiError(
      STATUS.CONFLICT,
      ERROR_CODES.SLOT_FULL,
      `时段 ${slotCode}（${slotDate}）不存在或已满`,
      orderId ? { orderId } : {},
    )
  }
  return slot
}

function assertOwner(order, actor) {
  if (order.residentId !== actor.id) throw forbidden('只能访问本人的订单')
}

function assertAssigned(order, actor) {
  if (order.assignment?.collectorId !== actor.id) {
    throw forbidden('只能操作指派给本人的订单')
  }
}

function assertResidentOrAdmin(order, actor) {
  if (actor.role === 'ADMIN') return
  if (actor.role === 'RESIDENT' && order.residentId === actor.id) return
  throw forbidden('只有订单居民本人或管理员可以访问该资源')
}

function appendEvent(order, draft) {
  order.events.push({
    id: `evt-${crypto.randomUUID()}`,
    eventType: draft.eventType,
    fromStatus: draft.fromStatus,
    toStatus: draft.toStatus,
    actorId: draft.actorId,
    actorRole: draft.actorRole,
    actorName: draft.actorName,
    note: draft.note ?? null,
    createdAt: nowIso(),
  })
  order.updatedAt = nowIso()
}

function findUser(identifier) {
  if (!identifier) return null
  return (
    db.users.find((user) => user.id === identifier || user.username === identifier) ?? null
  )
}

function findCollector(identifier) {
  const user = findUser(identifier)
  if (!user || user.role !== 'COLLECTOR') {
    throw validationError('指定的回收员不存在或角色不正确')
  }
  return user
}

function orderForCertificate(order) {
  const zone = db.zones.find((item) => item.id === order.zoneId)
  const resident = db.users.find((item) => item.id === order.residentId)
  const collector = order.assignment
    ? db.users.find((item) => item.id === order.assignment.collectorId)
    : null
  return {
    ...order,
    phoneMasked: serializeOrder(order).phone,
    zone,
    resident,
    assignment: order.assignment
      ? { ...order.assignment, collectorName: collector?.displayName ?? '回收员' }
      : null,
  }
}

export function login(username, password) {
  const user = db.users.find((item) => item.username === username)
  if (!user || user.password !== password) {
    throw new ApiError(STATUS.BAD_REQUEST, ERROR_CODES.VALIDATION_ERROR, '用户名或密码错误')
  }
  return {
    token: newSession(user),
    userId: user.id,
    ...publicUser(user),
  }
}

export function updateZone(actor, id, payload = {}) {
  requireRole(actor, 'ADMIN')
  const zone = db.zones.find((item) => item.id === id)
  if (!zone) throw notFound('服务区不存在')
  if (typeof payload.enabled !== 'boolean') throw validationError('服务区状态无效')
  zone.enabled = payload.enabled
  return { ...zone }
}

export function getMeta(actor) {
  return metaView(actor?.role === 'ADMIN')
}

export function listOrders(actor, query = {}) {
  let orders = db.orders
  if (actor.role === 'RESIDENT') {
    orders = orders.filter((order) => order.residentId === actor.id)
  } else if (actor.role === 'COLLECTOR') {
    orders = orders.filter((order) => order.assignment?.collectorId === actor.id)
  } else if (actor.role === 'STATION') {
    const stationStatuses = new Set([
      ORDER_STATUS.COLLECTED,
      ORDER_STATUS.AT_STATION,
      ORDER_STATUS.OUTBOUND,
      ORDER_STATUS.RECEIVED_BY_RECYCLER,
      ORDER_STATUS.CERTIFIED,
    ])
    orders = orders.filter((order) => stationStatuses.has(order.status))
  } else if (actor.role === 'RECYCLER') {
    const recyclerStatuses = new Set([
      ORDER_STATUS.OUTBOUND,
      ORDER_STATUS.RECEIVED_BY_RECYCLER,
      ORDER_STATUS.CERTIFIED,
    ])
    orders = orders.filter((order) => recyclerStatuses.has(order.status))
  }

  if (query.status) {
    const wanted = new Set(
      String(query.status)
        .split(',')
        .map((status) => status.trim())
        .filter(Boolean),
    )
    orders = orders.filter((order) => wanted.has(order.status))
  }

  return [...orders]
    .sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime())
    .map((order) => serializeOrder(order))
}

export function getOrder(actor, orderId) {
  const order = findOrder(orderId)
  if (actor.role === 'ADMIN') {
    // 管理员可查看全部订单
  } else if (actor.role === 'RESIDENT') {
    assertOwner(order, actor)
  } else if (actor.role === 'COLLECTOR') {
    assertAssigned(order, actor)
  } else {
    throw forbidden('当前角色无权查看订单详情')
  }
  return serializeOrder(order, { withEvents: true })
}

export function createOrder(actor, payload = {}) {
  requireRole(actor, 'RESIDENT')

  const zone = db.zones.find((item) => item.id === payload.zoneId)
  if (!payload.zoneId || !zone || !zone.enabled) {
    throw new ApiError(
      STATUS.BAD_REQUEST,
      ERROR_CODES.OUT_OF_ZONE,
      '请选择有效的服务区，系统以所选服务区校验时段容量',
    )
  }

  if (!payload.slotDate || !payload.slotCode) {
    throw new ApiError(STATUS.BAD_REQUEST, ERROR_CODES.OUT_OF_ZONE, '请选择有效的预约日期与时段')
  }

  const slot = requireAvailableSlot(payload)

  const addressText = String(payload.addressText ?? '').trim()
  const phone = String(payload.phone ?? '').trim()
  if (!addressText) throw validationError('请填写上门地址')
  if (!/^1\d{10}$/.test(phone)) throw validationError('请填写 11 位手机号（演示数据）')

  if (!Array.isArray(payload.items) || payload.items.length === 0) {
    throw validationError('至少选择一个回收品类')
  }

  const merged = new Map()
  for (const rawItem of payload.items) {
    const quantity = Number(rawItem.quantity)
    if (!Number.isInteger(quantity) || quantity < 1) {
      throw validationError('品类数量必须为大于 0 的整数')
    }
    const category = db.categories.find((item) => item.id === rawItem.categoryId)
    if (!category) throw validationError('选择的品类不存在')
    if (category.riskLevel === 'FORBIDDEN') {
      throw new ApiError(
        STATUS.BAD_REQUEST,
        ERROR_CODES.FORBIDDEN_CATEGORY,
        `品类「${category.name}」属于禁收品类，不能创建预约`,
      )
    }
    if (!category.enabled) throw validationError(`品类「${category.name}」已停用`)
    merged.set(category.id, (merged.get(category.id) ?? 0) + quantity)
  }

  if (merged.size === 0) throw validationError('至少选择一个回收品类')

  const orderNo = nextOrderNo()
  const timestamp = nowIso()
  const order = {
    id: orderNo,
    orderNo,
    residentId: actor.id,
    zoneId: zone.id,
    slotDate: slot.slotDate,
    slotCode: slot.slotCode,
    addressText,
    phone,
    status: ORDER_STATUS.SCHEDULED,
    batchNo: null,
    rejectReasonCode: null,
    residentConfirmedAt: null,
    createdAt: timestamp,
    updatedAt: timestamp,
    items: [...merged.entries()].map(([categoryId, quantity]) => {
      const category = db.categories.find((item) => item.id === categoryId)
      return {
        id: `item-${crypto.randomUUID()}`,
        category,
        categoryId,
        quantity,
      }
    }),
    riskAck: null,
    assignment: null,
    certificate: null,
    events: [],
  }
  appendEvent(order, {
    eventType: 'ORDER_SCHEDULED',
    fromStatus: null,
    toStatus: ORDER_STATUS.SCHEDULED,
    actorId: actor.id,
    actorRole: actor.role,
    actorName: actor.displayName,
    note: `选择服务区「${zone.name}」，预约 ${slot.slotDate} ${slot.slotCode}`,
  })
  db.orders.push(order)
  return serializeOrder(order, { withEvents: true })
}

export function cancelOrder(actor, orderId, payload = {}) {
  requireRole(actor, 'RESIDENT')
  const order = findOrder(orderId)
  assertOwner(order, actor)
  if (order.status !== ORDER_STATUS.SCHEDULED) {
    throw illegalTransition(order, ORDER_STATUS.CANCELLED)
  }
  const draft = transitionOrder(order, ORDER_STATUS.CANCELLED, actor, riskGate, {
    note: payload.note || '居民取消预约，释放时段容量',
  })
  appendEvent(order, draft)
  return serializeOrder(order, { withEvents: true })
}

export function assignOrder(actor, orderId, payload = {}) {
  requireRole(actor, 'ADMIN')
  const order = findOrder(orderId)
  const collector = findCollector(payload.collectorId)
  if (order.status !== ORDER_STATUS.SCHEDULED) {
    throw illegalTransition(order, ORDER_STATUS.ASSIGNED)
  }
  const draft = transitionOrder(order, ORDER_STATUS.ASSIGNED, actor, riskGate, {
    note: `派单给回收员 ${collector.displayName}`,
  })
  order.assignment = {
    collectorId: collector.id,
    assignedAt: nowIso(),
    active: true,
  }
  appendEvent(order, draft)
  return serializeOrder(order, { withEvents: true })
}

export function acknowledgeRisk(actor, orderId, payload = {}) {
  requireRole(actor, 'RESIDENT')
  const order = findOrder(orderId)
  assertOwner(order, actor)

  if (![ORDER_STATUS.SCHEDULED, ORDER_STATUS.ASSIGNED].includes(order.status)) {
    throw new ApiError(
      STATUS.CONFLICT,
      ERROR_CODES.ILLEGAL_TRANSITION,
      `当前状态 ${order.status} 不允许进行风险知情确认`,
      { orderId: order.id },
    )
  }
  const hasHighRisk = order.items.some((item) => item.category?.riskLevel === 'HIGH')
  if (!hasHighRisk) return serializeOrder(order, { withEvents: true })
  if (order.riskAck) return serializeOrder(order, { withEvents: true })

  if (!ACK_METHODS.has(payload.method)) {
    throw validationError('请选择风险确认方式')
  }
  if (payload.textVersion !== 'v1.0') {
    throw validationError('风险告知文案版本必须为 v1.0')
  }

  order.riskAck = {
    method: payload.method,
    textVersion: 'v1.0',
    acknowledgedBy: actor.id,
    acknowledgedAt: nowIso(),
  }
  appendEvent(order, {
    eventType: 'RISK_ACKNOWLEDGED',
    fromStatus: order.status,
    toStatus: order.status,
    actorId: actor.id,
    actorRole: actor.role,
    actorName: actor.displayName,
    note: payload.method === 'SELF_WIPE_DECLARED' ? '居民声明已自行清除数据' : '居民请求到站后专业清除（教学演示）',
  })
  return serializeOrder(order, { withEvents: true })
}

export function confirmHandover(actor, orderId) {
  requireRole(actor, 'RESIDENT')
  const order = findOrder(orderId)
  assertOwner(order, actor)
  if (order.status !== ORDER_STATUS.ASSIGNED) {
    throw new ApiError(
      STATUS.CONFLICT,
      ERROR_CODES.ILLEGAL_TRANSITION,
      '只有已派单（Assigned）的订单可以确认现场交接',
      { orderId: order.id },
    )
  }
  if (!order.residentConfirmedAt) {
    order.residentConfirmedAt = nowIso()
    order.updatedAt = nowIso()
  }
  return serializeOrder(order, { withEvents: true })
}

export function collectOrder(actor, orderId, payload = {}) {
  requireRole(actor, 'COLLECTOR')
  const order = findOrder(orderId)
  assertAssigned(order, actor)

  if (order.status !== ORDER_STATUS.ASSIGNED) {
    throw illegalTransition(order, ORDER_STATUS.COLLECTED)
  }
  if (!order.residentConfirmedAt) {
    throw new ApiError(
      STATUS.CONFLICT,
      ERROR_CODES.NEED_RESIDENT_CONFIRM,
      '居民尚未完成现场交接确认，暂不能完成揽收',
      { orderId: order.id },
    )
  }

  // 由 OrderFSM 的 Assigned → Collected 迁移统一触发 RiskGate。
  // 门禁不通过时此处抛错，前面没有任何状态写入。
  const draft = transitionOrder(order, ORDER_STATUS.COLLECTED, actor, riskGate, {
    note: payload.note || '回收员完成现场核验并揽收',
  })
  appendEvent(order, draft)
  return serializeOrder(order, { withEvents: true })
}

export function rejectOrder(actor, orderId, payload = {}) {
  requireRole(actor, 'COLLECTOR')
  const order = findOrder(orderId)
  assertAssigned(order, actor)
  if (!payload.reasonCode) throw validationError('拒收必须填写原因码')
  if (order.status !== ORDER_STATUS.ASSIGNED) {
    throw illegalTransition(order, ORDER_STATUS.REJECTED)
  }
  const draft = transitionOrder(order, ORDER_STATUS.REJECTED, actor, riskGate, {
    note: `${payload.reasonCode}${payload.note ? `：${payload.note}` : ''}`,
  })
  order.rejectReasonCode = payload.reasonCode
  appendEvent(order, draft)
  return serializeOrder(order, { withEvents: true })
}

export function stationCheckIn(actor, orderId, payload = {}) {
  requireRole(actor, 'STATION')
  const order = findOrder(orderId)
  if (order.status !== ORDER_STATUS.COLLECTED) {
    throw illegalTransition(order, ORDER_STATUS.AT_STATION)
  }
  const draft = transitionOrder(order, ORDER_STATUS.AT_STATION, actor, riskGate, {
    note: payload.note || '站点完成入库核验',
  })
  appendEvent(order, draft)
  return serializeOrder(order, { withEvents: true })
}

export function stationOutbound(actor, orderId, payload = {}) {
  requireRole(actor, 'STATION')
  const order = findOrder(orderId)
  if (order.status !== ORDER_STATUS.AT_STATION) {
    throw illegalTransition(order, ORDER_STATUS.OUTBOUND)
  }
  const batchNo = String(payload.batchNo ?? '').trim()
  if (!batchNo) throw validationError('出站批次号不能为空')
  const draft = transitionOrder(order, ORDER_STATUS.OUTBOUND, actor, riskGate, {
    note: `批次 ${batchNo} 完成出站`,
  })
  order.batchNo = batchNo
  appendEvent(order, draft)
  return serializeOrder(order, { withEvents: true })
}

export function recyclerReceive(actor, orderId, payload = {}) {
  requireRole(actor, 'RECYCLER')
  const order = findOrder(orderId)
  if (order.status !== ORDER_STATUS.OUTBOUND) {
    throw illegalTransition(order, ORDER_STATUS.RECEIVED_BY_RECYCLER)
  }
  const draft = transitionOrder(order, ORDER_STATUS.RECEIVED_BY_RECYCLER, actor, riskGate, {
    note: payload.note || '处置方确认接收',
  })
  appendEvent(order, draft)
  return serializeOrder(order, { withEvents: true })
}

export function issueCertificate(actor, orderId) {
  const order = findOrder(orderId)
  assertResidentOrAdmin(order, actor)

  if (order.status === ORDER_STATUS.CERTIFIED && order.certificate) {
    return certificateResponse(order)
  }
  if (order.status !== ORDER_STATUS.RECEIVED_BY_RECYCLER) {
    throw illegalTransition(order, ORDER_STATUS.CERTIFIED)
  }

  const issuedAt = nowIso()
  const certNo = `CERT-${order.orderNo}`
  order.certificate = { certNo, issuedAt, html: '' }

  // 自动出具凭证的动作由 SYSTEM 触发状态迁移，符合设计允许 ADMIN/SYSTEM。
  const draft = transitionOrder(order, ORDER_STATUS.CERTIFIED, SYSTEM_ACTOR, riskGate, {
    note: '凭证出具后自动置为 Certified',
  })
  appendEvent(order, draft)
  order.certificate.html = renderCertificate(orderForCertificate(order))
  return certificateResponse(order)
}

export function getCertificate(actor, orderId) {
  const order = findOrder(orderId)
  assertResidentOrAdmin(order, actor)
  if (!order.certificate) throw notFound('该订单尚未出具回收凭证')
  return certificateResponse(order)
}

function certificateResponse(order) {
  return {
    orderId: order.id,
    orderNo: order.orderNo,
    certNo: order.certificate.certNo,
    issuedAt: order.certificate.issuedAt,
    html: order.certificate.html,
  }
}

export function markException(actor, orderId, payload = {}) {
  requireRole(actor, 'ADMIN')
  const order = findOrder(orderId)
  if (!SUSPENDABLE_STATUSES.has(order.status)) {
    throw illegalTransition(order, ORDER_STATUS.EXCEPTION)
  }
  if (!payload.note || !String(payload.note).trim()) {
    throw validationError('挂起异常必须填写原因备注')
  }
  const draft = transitionOrder(order, ORDER_STATUS.EXCEPTION, actor, riskGate, {
    note: String(payload.note).trim(),
  })
  appendEvent(order, draft)
  return serializeOrder(order, { withEvents: true })
}

export function resolveException(actor, orderId, payload = {}) {
  requireRole(actor, 'ADMIN')
  const order = findOrder(orderId)
  if (order.status !== ORDER_STATUS.EXCEPTION) {
    throw illegalTransition(
      order,
      payload.action === 'CANCEL' ? ORDER_STATUS.CANCELLED : ORDER_STATUS.ASSIGNED,
    )
  }
  if (!['RESUME', 'CANCEL'].includes(payload.action)) {
    throw validationError('请选择恢复派单或终止订单')
  }

  if (payload.action === 'CANCEL') {
    const draft = transitionOrder(order, ORDER_STATUS.CANCELLED, actor, riskGate, {
      note: payload.note || '管理员终止异常订单，释放时段容量',
    })
    appendEvent(order, draft)
    return serializeOrder(order, { withEvents: true })
  }

  let collector = null
  if (payload.collectorId) {
    collector = findCollector(payload.collectorId)
  } else if (!order.assignment) {
    throw validationError('恢复为 Assigned 时需要指定回收员')
  }
  requireAvailableSlot(order, order.id)
  const draft = transitionOrder(order, ORDER_STATUS.ASSIGNED, actor, riskGate, {
    note: collector
      ? `异常恢复并重新派单给 ${collector.displayName}`
      : payload.note || '异常恢复履约',
  })
  order.residentConfirmedAt = null
  order.batchNo = null
  if (collector) {
    order.assignment = {
      collectorId: collector.id,
      assignedAt: nowIso(),
      active: true,
    }
  }
  appendEvent(order, draft)
  return serializeOrder(order, { withEvents: true })
}

export function listCollectors(actor) {
  requireRole(actor, 'ADMIN')
  return db.users
    .filter((user) => user.role === 'COLLECTOR')
    .map((user) => ({
      id: user.id,
      username: user.username,
      displayName: user.displayName,
    }))
}

export function updateCategory(actor, categoryId, payload = {}) {
  requireRole(actor, 'ADMIN')
  const category = db.categories.find((item) => item.id === categoryId)
  if (!category) throw notFound('品类不存在')
  if (!RISK_LEVELS.has(payload.riskLevel)) throw validationError('风险等级只能是 LOW / HIGH / FORBIDDEN')
  if (typeof payload.enabled !== 'boolean') throw validationError('启用状态必须是布尔值')
  category.riskLevel = payload.riskLevel
  category.enabled = payload.enabled
  return { ...category }
}

export function updateSlot(actor, slotId, payload = {}) {
  requireRole(actor, 'ADMIN')
  const slot = db.slots.find((item) => item.id === slotId)
  if (!slot) throw notFound('时段不存在')
  const capacity = Number(payload.capacity)
  if (!Number.isInteger(capacity) || capacity < 0) {
    throw validationError('时段容量必须是非负整数')
  }
  if (capacity < slotOccupied(slot)) {
    throw validationError('时段容量不能小于当前已占用订单数')
  }
  slot.capacity = capacity
  slot.version += 1
  return { ...slot, occupied: slotOccupied(slot), remaining: Math.max(0, capacity - slotOccupied(slot)) }
}

export { OCCUPYING_STATUSES, TERMINAL_STATUSES }
