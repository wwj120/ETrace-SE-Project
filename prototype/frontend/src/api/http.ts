import axios, { AxiosError } from 'axios'
import { readStoredToken } from '@/utils/storage'
import type { ApiErrorInfo } from '@/types'

declare module 'axios' {
  interface AxiosRequestConfig {
    etraceSilent?: boolean
  }
}

const baseURL = import.meta.env.VITE_API_BASE_URL || '/api'

export const http = axios.create({
  baseURL,
  timeout: 20000,
})

http.interceptors.request.use((config) => {
  const token = readStoredToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

function pathOf(config?: { baseURL?: string; url?: string }): string | undefined {
  if (!config?.url) return undefined
  const raw = `${config.baseURL ?? ''}${config.url}`
  try {
    return new URL(raw, window.location.origin).pathname
  } catch {
    return raw
  }
}

http.interceptors.response.use(
  (response) => response,
  (error: AxiosError<{ code?: string; message?: string; orderId?: string }>) => {
    const status = error.response?.status
    const data = error.response?.data
    const method = error.config?.method?.toUpperCase()
    const isLogin = error.config?.url === '/auth/login'

    if (status === 401 && !isLogin) {
      window.dispatchEvent(new CustomEvent('etrace:auth-expired'))
      return Promise.reject(error)
    }

    if (!isLogin && !error.config?.etraceSilent) {
      const info: ApiErrorInfo = {
        code: data?.code ?? (status ? `HTTP_${status}` : 'NETWORK_ERROR'),
        message:
          data?.message ??
          (status
            ? `请求失败（HTTP ${status}）`
            : '无法连接演示后端，请确认服务已启动（npm run dev 或 npm run demo）'),
        status,
        orderId: data?.orderId,
        method,
        path: pathOf(error.config),
        at: Date.now(),
      }
      window.dispatchEvent(new CustomEvent<ApiErrorInfo>('etrace:api-error', { detail: info }))
    }
    return Promise.reject(error)
  },
)

export function dispatchLocalError(info: Omit<ApiErrorInfo, 'at'>): void {
  window.dispatchEvent(
    new CustomEvent<ApiErrorInfo>('etrace:api-error', {
      detail: { ...info, at: Date.now() },
    }),
  )
}
