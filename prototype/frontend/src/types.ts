export type Role = 'RESIDENT' | 'COLLECTOR' | 'STATION' | 'RECYCLER' | 'ADMIN'

export type OrderStatus =
  | 'Scheduled'
  | 'Assigned'
  | 'Collected'
  | 'AtStation'
  | 'Outbound'
  | 'ReceivedByRecycler'
  | 'Certified'
  | 'Cancelled'
  | 'Rejected'
  | 'Exception'

export type RiskLevel = 'LOW' | 'HIGH' | 'FORBIDDEN'
export type AckMethod = 'SELF_WIPE_DECLARED' | 'STATION_WIPE_REQUESTED'

export interface AuthUser {
  token: string
  userId: string
  id: string
  username: string
  role: Role
  displayName: string
  maskedPhone: string
}

export interface Zone {
  enabled: boolean
  id: string
  code: string
  name: string
  description?: string
}

export interface Category {
  id: string
  code: string
  name: string
  riskLevel: RiskLevel
  enabled: boolean
}

export interface Slot {
  id: string
  zoneId: string
  slotDate: string
  slotCode: string
  startTime: string
  endTime: string
  capacity: number
  version: number
  occupied: number
  remaining: number
}

export interface Meta {
  zones: Zone[]
  categories: Category[]
  slots: Slot[]
}

export interface OrderItem {
  id: string
  categoryId: string
  categoryName: string
  categoryCode: string
  riskLevel: RiskLevel
  quantity: number
}

export interface RiskAck {
  method: AckMethod
  textVersion: string
  acknowledgedBy: string
  acknowledgedAt: string
}

export interface Assignment {
  collectorId: string
  collectorName: string
  assignedAt: string
  active: boolean
}

export interface CertificateInfo {
  certNo: string
  issuedAt: string
}

export interface CustodyEvent {
  id: string
  eventType: string
  fromStatus: OrderStatus | null
  toStatus: OrderStatus
  actorId: string
  actorRole: string
  actorName: string
  note?: string | null
  createdAt: string
}

export interface Order {
  id: string
  orderNo: string
  residentId: string
  residentName: string
  zoneId: string
  zoneName: string
  slotDate: string
  slotCode: string
  addressText: string
  phone: string
  status: OrderStatus
  batchNo?: string | null
  rejectReasonCode?: string | null
  residentConfirmedAt?: string | null
  createdAt: string
  updatedAt: string
  items: OrderItem[]
  riskAck?: RiskAck | null
  assignment?: Assignment | null
  certificate?: CertificateInfo | null
  events?: CustodyEvent[]
}

export interface CertificateDocument {
  orderId: string
  orderNo: string
  certNo: string
  issuedAt: string
  html: string
}

export interface CollectorOption {
  id: string
  username: string
  displayName: string
}

export interface ApiErrorInfo {
  code: string
  message: string
  status?: number
  orderId?: string
  method?: string
  path?: string
  at: number
}
