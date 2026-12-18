import { http } from './http'
import type {
  AuthUser,
  Category,
  CertificateDocument,
  CollectorOption,
  Meta,
  Order,
  RiskLevel,
  Role,
  Slot,
} from '@/types'

interface LoginResponse {
  token: string
  userId: string
  id?: string
  username?: string
  role: Role
  displayName: string
  maskedPhone?: string
}

function normalizeLogin(data: LoginResponse): AuthUser {
  return {
    token: data.token,
    userId: data.userId ?? data.id ?? '',
    id: data.id ?? data.userId ?? '',
    username: data.username ?? '',
    role: data.role,
    displayName: data.displayName,
    maskedPhone: data.maskedPhone ?? '',
  }
}

export interface CreateOrderPayload {
  zoneId: string
  slotDate: string
  slotCode: string
  addressText: string
  phone: string
  items: { categoryId: string; quantity: number }[]
}

export const authApi = {
  async login(username: string, password: string): Promise<AuthUser> {
    const { data } = await http.post<LoginResponse>('/auth/login', { username, password })
    return normalizeLogin(data)
  },
}

export const metaApi = {
  async get(): Promise<Meta> {
    const { data } = await http.get<Meta>('/meta/init')
    return data
  },
}

export const orderApi = {
  async list(params?: { status?: string }): Promise<Order[]> {
    const { data } = await http.get<Order[]>('/orders', { params })
    return data
  },
  async get(orderId: string): Promise<Order> {
    const { data } = await http.get<Order>(`/orders/${encodeURIComponent(orderId)}`)
    return data
  },
  async create(payload: CreateOrderPayload): Promise<Order> {
    const { data } = await http.post<Order>('/orders', payload)
    return data
  },
  async cancel(orderId: string, note = ''): Promise<Order> {
    const { data } = await http.post<Order>(`/orders/${encodeURIComponent(orderId)}/cancel`, { note })
    return data
  },
  async assign(orderId: string, collectorId: string): Promise<Order> {
    const { data } = await http.post<Order>(`/orders/${encodeURIComponent(orderId)}/assign`, {
      collectorId,
    })
    return data
  },
  async riskAck(orderId: string, method: string, textVersion = 'v1.0'): Promise<Order> {
    const { data } = await http.post<Order>(`/orders/${encodeURIComponent(orderId)}/risk-ack`, {
      method,
      textVersion,
    })
    return data
  },
  async confirmHandover(orderId: string): Promise<Order> {
    const { data } = await http.post<Order>(
      `/orders/${encodeURIComponent(orderId)}/confirm-handover`,
      {},
    )
    return data
  },
  async collect(orderId: string, note = ''): Promise<Order> {
    const { data } = await http.post<Order>(`/orders/${encodeURIComponent(orderId)}/collect`, {
      note,
    })
    return data
  },
  async reject(orderId: string, reasonCode: string, note = ''): Promise<Order> {
    const { data } = await http.post<Order>(`/orders/${encodeURIComponent(orderId)}/reject`, {
      reasonCode,
      note,
    })
    return data
  },
  async checkInStation(orderId: string, note = ''): Promise<Order> {
    const { data } = await http.post<Order>(
      `/orders/${encodeURIComponent(orderId)}/station/check-in`,
      { note },
    )
    return data
  },
  async outboundStation(orderId: string, batchNo: string, note = ''): Promise<Order> {
    const { data } = await http.post<Order>(
      `/orders/${encodeURIComponent(orderId)}/station/outbound`,
      { batchNo, note },
    )
    return data
  },
  async receiveRecycler(orderId: string, note = ''): Promise<Order> {
    const { data } = await http.post<Order>(
      `/orders/${encodeURIComponent(orderId)}/recycler/receive`,
      { note },
    )
    return data
  },
  async issueCertificate(orderId: string): Promise<CertificateDocument> {
    const { data } = await http.post<CertificateDocument>(
      `/orders/${encodeURIComponent(orderId)}/certificate`,
      {},
    )
    return data
  },
  async getCertificate(orderId: string): Promise<CertificateDocument> {
    const { data } = await http.get<CertificateDocument>(
      `/orders/${encodeURIComponent(orderId)}/certificate`,
    )
    return data
  },
  async markException(orderId: string, note: string): Promise<Order> {
    const { data } = await http.post<Order>(`/orders/${encodeURIComponent(orderId)}/exception`, {
      note,
    })
    return data
  },
  async resolveException(
    orderId: string,
    payload: { action: 'RESUME' | 'CANCEL'; collectorId?: string; note?: string },
  ): Promise<Order> {
    const { data } = await http.post<Order>(
      `/orders/${encodeURIComponent(orderId)}/exception/resolve`,
      payload,
    )
    return data
  },
}

export const userApi = {
  async collectors(): Promise<CollectorOption[]> {
    try {
      const { data } = await http.get<CollectorOption[]>('/users', {
        params: { role: 'COLLECTOR' },
        etraceSilent: true,
      })
      return data
    } catch {
      // 核心契约没有用户列表接口；真实后端若暂未补齐，先回退到预置演示账号。
      return [{ id: 'collector1', username: 'collector1', displayName: '陈致远' }]
    }
  },
}

export const adminApi = {
  async updateCategory(
    categoryId: string,
    payload: { riskLevel: RiskLevel; enabled: boolean },
  ): Promise<Category> {
    const { data } = await http.patch<Category>(
      `/admin/categories/${encodeURIComponent(categoryId)}`,
      payload,
    )
    return data
  },
  async updateSlot(slotId: string, capacity: number): Promise<Slot> {
    const { data } = await http.patch<Slot>(`/admin/slots/${encodeURIComponent(slotId)}`, {
      capacity,
    })
    return data
  },
}

export const demoApi = {
  async reset(): Promise<void> {
    await http.post('/demo/reset', {})
  },
}
