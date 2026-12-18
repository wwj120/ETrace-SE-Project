import type { AuthUser } from '@/types'

export const AUTH_STORAGE_KEY = 'etrace.auth.v1'

export function readStoredAuth(): AuthUser | null {
  try {
    const raw = localStorage.getItem(AUTH_STORAGE_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as Partial<AuthUser>
    if (!parsed.token || !parsed.role || !parsed.displayName || !parsed.userId) return null
    return {
      token: parsed.token,
      userId: parsed.userId,
      id: parsed.id ?? parsed.userId,
      username: parsed.username ?? '',
      role: parsed.role,
      displayName: parsed.displayName,
      maskedPhone: parsed.maskedPhone ?? '',
    }
  } catch {
    return null
  }
}

export function writeStoredAuth(user: AuthUser | null): void {
  if (!user) {
    localStorage.removeItem(AUTH_STORAGE_KEY)
    return
  }
  localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(user))
}

export function readStoredToken(): string | null {
  try {
    const raw = localStorage.getItem(AUTH_STORAGE_KEY)
    if (!raw) return null
    return (JSON.parse(raw) as { token?: string }).token ?? null
  } catch {
    return null
  }
}
