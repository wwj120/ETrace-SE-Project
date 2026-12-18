import type { AckMethod, OrderStatus, RiskLevel, Role } from '@/types'

export const ROLE_LABELS: Record<Role, string> = {
  RESIDENT: '居民',
  COLLECTOR: '回收员',
  STATION: '站点仓管',
  RECYCLER: '处置方',
  ADMIN: '管理员',
}

export const ROLE_HOME: Record<Role, string> = {
  RESIDENT: '/resident/orders',
  COLLECTOR: '/collector/tasks',
  STATION: '/station',
  RECYCLER: '/recycler',
  ADMIN: '/admin/dispatch',
}

export const STATUS_LABELS: Record<OrderStatus, string> = {
  Scheduled: '待派单',
  Assigned: '已派单',
  Collected: '已揽收',
  AtStation: '已入库',
  Outbound: '已出站',
  ReceivedByRecycler: '处置方已接收',
  Certified: '已出证',
  Cancelled: '已取消',
  Rejected: '已拒收',
  Exception: '异常',
}

export const STATUS_TYPES: Record<OrderStatus, 'primary' | 'success' | 'warning' | 'info' | 'danger'> = {
  Scheduled: 'info',
  Assigned: 'primary',
  Collected: 'warning',
  AtStation: 'warning',
  Outbound: 'primary',
  ReceivedByRecycler: 'success',
  Certified: 'success',
  Cancelled: 'info',
  Rejected: 'danger',
  Exception: 'danger',
}

export const RISK_LABELS: Record<RiskLevel, string> = {
  LOW: '低风险',
  HIGH: '高风险',
  FORBIDDEN: '禁收',
}

export const ACK_LABELS: Record<AckMethod, string> = {
  SELF_WIPE_DECLARED: '自行清除并声明',
  STATION_WIPE_REQUESTED: '到站专业清除（教学演示）',
}

export const EVENT_LABELS: Record<string, string> = {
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

export const EVENT_ICONS: Record<string, string> = {
  ORDER_SCHEDULED: 'Calendar',
  ORDER_ASSIGNED: 'Promotion',
  RISK_ACKNOWLEDGED: 'WarningFilled',
  COLLECTED: 'Van',
  REJECTED: 'CircleCloseFilled',
  AT_STATION: 'House',
  OUTBOUND: 'Sort',
  RECEIVED_BY_RECYCLER: 'Finished',
  CERTIFIED: 'DocumentChecked',
  EXCEPTION: 'WarnTriangleFilled',
  EXCEPTION_RESOLVED: 'RefreshRight',
  CANCELLED: 'RemoveFilled',
}

export const REJECT_REASON_LABELS: Record<string, string> = {
  ITEM_MISMATCH: '品类与预约不符',
  RESIDENT_ABSENT: '居民不在现场',
  UNSAFE_ITEM: '现场物品存在安全隐患',
  HIGH_RISK_NO_ACK: '高风险设备未确认',
  OTHER: '其他原因',
}

export const TERMINAL_STATUSES: OrderStatus[] = ['Cancelled', 'Rejected', 'Certified']
export const SUSPENDABLE_STATUSES: OrderStatus[] = [
  'Scheduled',
  'Assigned',
  'Collected',
  'AtStation',
  'Outbound',
]

const dateTimeFormatter = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
  hour12: false,
})

const dateFormatter = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
})

export function formatDateTime(value?: string | null): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return dateTimeFormatter.format(date).replaceAll('/', '-')
}

export function formatDate(value?: string | null): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return dateFormatter.format(date).replaceAll('/', '-')
}

export function shortOrderNo(orderNo: string): string {
  return orderNo.length > 12 ? `${orderNo.slice(0, 6)}…${orderNo.slice(-4)}` : orderNo
}

export function isHighRiskOrder(items: { riskLevel: RiskLevel }[]): boolean {
  return items.some((item) => item.riskLevel === 'HIGH')
}

export function isTerminal(status: OrderStatus): boolean {
  return TERMINAL_STATUSES.includes(status)
}

export function isSuspendable(status: OrderStatus): boolean {
  return SUSPENDABLE_STATUSES.includes(status)
}

export function actorLabel(role: string): string {
  return ROLE_LABELS[role as Role] ?? role
}

export function escapeHtml(value: string): string {
  return value
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#039;')
}
