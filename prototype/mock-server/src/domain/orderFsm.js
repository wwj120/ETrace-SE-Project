import { ApiError, STATUS, ERROR_CODES } from '../errors.js'

export const ORDER_STATUS = Object.freeze({
  SCHEDULED: 'Scheduled',
  ASSIGNED: 'Assigned',
  COLLECTED: 'Collected',
  AT_STATION: 'AtStation',
  OUTBOUND: 'Outbound',
  RECEIVED_BY_RECYCLER: 'ReceivedByRecycler',
  CERTIFIED: 'Certified',
  CANCELLED: 'Cancelled',
  REJECTED: 'Rejected',
  EXCEPTION: 'Exception',
})

export const TERMINAL_STATUSES = new Set([
  ORDER_STATUS.CANCELLED,
  ORDER_STATUS.REJECTED,
  ORDER_STATUS.CERTIFIED,
])

export const SUSPENDABLE_STATUSES = new Set([
  ORDER_STATUS.SCHEDULED,
  ORDER_STATUS.ASSIGNED,
  ORDER_STATUS.COLLECTED,
  ORDER_STATUS.AT_STATION,
  ORDER_STATUS.OUTBOUND,
])

/**
 * 16 条合法迁移（与 03-概要设计说明书 §4.2 一致）。
 * precheck 由 RiskGate 负责的统一入口调用，确保任何 FSM 路径都不能绕过门禁。
 */
export const TRANSITIONS = [
  { from: null, to: ORDER_STATUS.SCHEDULED, roles: ['RESIDENT', 'SYSTEM'], event: 'ORDER_SCHEDULED' },
  { from: ORDER_STATUS.SCHEDULED, to: ORDER_STATUS.ASSIGNED, roles: ['ADMIN'], event: 'ORDER_ASSIGNED' },
  { from: ORDER_STATUS.SCHEDULED, to: ORDER_STATUS.CANCELLED, roles: ['RESIDENT'], event: 'CANCELLED' },
  { from: ORDER_STATUS.ASSIGNED, to: ORDER_STATUS.COLLECTED, roles: ['COLLECTOR'], event: 'COLLECTED' },
  { from: ORDER_STATUS.ASSIGNED, to: ORDER_STATUS.REJECTED, roles: ['COLLECTOR'], event: 'REJECTED' },
  { from: ORDER_STATUS.COLLECTED, to: ORDER_STATUS.AT_STATION, roles: ['STATION'], event: 'AT_STATION' },
  { from: ORDER_STATUS.AT_STATION, to: ORDER_STATUS.OUTBOUND, roles: ['STATION'], event: 'OUTBOUND' },
  { from: ORDER_STATUS.OUTBOUND, to: ORDER_STATUS.RECEIVED_BY_RECYCLER, roles: ['RECYCLER'], event: 'RECEIVED_BY_RECYCLER' },
  { from: ORDER_STATUS.RECEIVED_BY_RECYCLER, to: ORDER_STATUS.CERTIFIED, roles: ['ADMIN', 'SYSTEM'], event: 'CERTIFIED' },
  { from: ORDER_STATUS.SCHEDULED, to: ORDER_STATUS.EXCEPTION, roles: ['ADMIN'], event: 'EXCEPTION' },
  { from: ORDER_STATUS.ASSIGNED, to: ORDER_STATUS.EXCEPTION, roles: ['ADMIN'], event: 'EXCEPTION' },
  { from: ORDER_STATUS.COLLECTED, to: ORDER_STATUS.EXCEPTION, roles: ['ADMIN'], event: 'EXCEPTION' },
  { from: ORDER_STATUS.AT_STATION, to: ORDER_STATUS.EXCEPTION, roles: ['ADMIN'], event: 'EXCEPTION' },
  { from: ORDER_STATUS.OUTBOUND, to: ORDER_STATUS.EXCEPTION, roles: ['ADMIN'], event: 'EXCEPTION' },
  { from: ORDER_STATUS.EXCEPTION, to: ORDER_STATUS.ASSIGNED, roles: ['ADMIN'], event: 'EXCEPTION_RESOLVED' },
  { from: ORDER_STATUS.EXCEPTION, to: ORDER_STATUS.CANCELLED, roles: ['ADMIN'], event: 'CANCELLED' },
]

export function findTransition(from, to, role) {
  return TRANSITIONS.find((t) => t.from === from && t.to === to && t.roles.includes(role))
}

export function illegalTransition(order, to) {
  return new ApiError(
    STATUS.CONFLICT,
    ERROR_CODES.ILLEGAL_TRANSITION,
    `订单当前状态为 ${order.status}，不允许迁移到 ${to}`,
    { orderId: order.id },
  )
}

/**
 * OrderFSM.transition：先匹配迁移表，再执行 Collected 的 RiskGate 前置校验。
 * 任何失败都不会修改 order.status。
 */
export function transitionOrder(order, to, actor, riskGate, context = {}) {
  const edge = findTransition(order.status, to, actor.role)
  if (!edge) throw illegalTransition(order, to)
  if (to === ORDER_STATUS.COLLECTED) {
    riskGate.assertRiskAcked(order)
  }
  const from = order.status
  order.status = to
  return {
    eventType: edge.event,
    fromStatus: from,
    toStatus: to,
    actorId: actor.id,
    actorRole: actor.role,
    actorName: actor.displayName,
    note: context.note ?? null,
  }
}
