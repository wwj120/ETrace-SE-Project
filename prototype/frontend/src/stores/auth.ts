import { defineStore } from 'pinia'
import { authApi } from '@/api'
import type { Role } from '@/types'
import { ROLE_HOME } from '@/utils/format'
import { readStoredAuth, writeStoredAuth } from '@/utils/storage'

export interface DemoAccount {
  username: string
  password: string
  role: Role
  label: string
  hint: string
}

export const DEMO_ACCOUNTS: DemoAccount[] = [
  {
    username: 'resident1',
    password: '123456',
    role: 'RESIDENT',
    label: '林晓雨 · 居民',
    hint: '下单 / 风险确认 / 时间线 / 凭证',
  },
  {
    username: 'collector1',
    password: '123456',
    role: 'COLLECTOR',
    label: '陈致远 · 回收员',
    hint: '现场核验 / 揽收 / 拒收',
  },
  {
    username: 'station1',
    password: '123456',
    role: 'STATION',
    label: '泉城回收站 · 仓管',
    hint: '入库 / 批次出站',
  },
  {
    username: 'recycler1',
    password: '123456',
    role: 'RECYCLER',
    label: '绿源处置中心 · 处置方',
    hint: '接收确认（Mock）',
  },
  {
    username: 'admin1',
    password: '123456',
    role: 'ADMIN',
    label: '周宁 · 管理员',
    hint: '派单 / 异常 / 配置',
  },
  {
    username: 'resident2',
    password: '123456',
    role: 'RESIDENT',
    label: '赵明远 · 居民（越权测试）',
    hint: '访问他人订单应返回 403',
  },
]

export const useAuthStore = defineStore('auth', {
  state: () => ({
    user: readStoredAuth(),
    loggingIn: false,
  }),
  getters: {
    isLoggedIn: (state) => Boolean(state.user?.token),
    role: (state) => state.user?.role,
    homeRoute: (state) => (state.user ? ROLE_HOME[state.user.role] : '/login'),
  },
  actions: {
    async login(username: string, password: string) {
      this.loggingIn = true
      try {
        const user = await authApi.login(username, password)
        this.user = user
        writeStoredAuth(user)
        return user
      } finally {
        this.loggingIn = false
      }
    },
    async switchRole(role: Role) {
      const account = DEMO_ACCOUNTS.find((item) => item.role === role)
      if (!account) return null
      const user = await this.login(account.username, account.password)
      return user
    },
    logout() {
      this.user = null
      writeStoredAuth(null)
    },
  },
})
