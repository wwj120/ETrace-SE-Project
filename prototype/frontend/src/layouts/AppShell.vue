<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import BrandLogo from '@/components/BrandLogo.vue'
import ErrorBanner from '@/components/ErrorBanner.vue'
import { DEMO_ACCOUNTS, useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import type { Role } from '@/types'
import { ROLE_HOME, ROLE_LABELS } from '@/utils/format'

const router = useRouter()
const auth = useAuthStore()
const meta = useMetaStore()

const navItems = computed(() => {
  switch (auth.role) {
    case 'RESIDENT':
      return [
        { to: '/resident/create', label: '新建预约', icon: 'EditPen' },
        { to: '/resident/orders', label: '我的订单', icon: 'Tickets' },
      ]
    case 'COLLECTOR':
      return [{ to: '/collector/tasks', label: '今日任务', icon: 'Van' }]
    case 'STATION':
      return [{ to: '/station', label: '站点作业', icon: 'House' }]
    case 'RECYCLER':
      return [{ to: '/recycler', label: '待接收', icon: 'Finished' }]
    case 'ADMIN':
      return [
        { to: '/admin/dispatch', label: '派单面板', icon: 'Promotion' },
        { to: '/admin/exceptions', label: '异常处置', icon: 'WarnTriangleFilled' },
        { to: '/admin/config', label: '基础配置', icon: 'Setting' },
      ]
    default:
      return []
  }
})

const switchAccounts = computed(() =>
  DEMO_ACCOUNTS.filter((account) => account.username !== 'resident2'),
)

const roleLabel = computed(() => (auth.role ? ROLE_LABELS[auth.role] : ''))
const initial = computed(() => auth.user?.displayName?.slice(0, 1) ?? 'E')

async function switchRole(role: Role) {
  if (auth.loggingIn || role === auth.role) return
  try {
    await auth.switchRole(role)
    router.replace(ROLE_HOME[role])
  } catch {
    ElMessage.error('角色切换失败，请确认演示后端已启动')
  }
}

function logout() {
  auth.logout()
  meta.reset()
  router.replace({ name: 'login' })
}
</script>

<template>
  <div class="app-frame">
    <header class="topbar">
      <div class="topbar-inner">
        <RouterLink to="/" class="brand-link" aria-label="ETrace 首页">
          <BrandLogo />
        </RouterLink>

        <nav class="main-nav" aria-label="主导航">
          <RouterLink v-for="item in navItems" :key="item.to" :to="item.to" class="nav-link">
            <el-icon :size="16"><component :is="item.icon" /></el-icon>
            <span>{{ item.label }}</span>
          </RouterLink>
        </nav>

        <div class="topbar-spacer"></div>

        <div class="topbar-actions">
          <span class="demo-badge">教学演示</span>
          <el-dropdown trigger="click" @command="switchRole">
            <button type="button" class="switch-trigger" :disabled="auth.loggingIn">
              <el-icon :size="15"><Refresh /></el-icon>
              切换角色
              <el-icon :size="12"><ArrowDown /></el-icon>
            </button>
            <template #dropdown>
              <div class="switch-menu-head">
                <strong>快速切换演示账号</strong>
                <span>所有账号密码均为 123456</span>
              </div>
              <el-dropdown-menu>
                <el-dropdown-item
                  v-for="account in switchAccounts"
                  :key="account.username"
                  :command="account.role"
                  :disabled="account.role === auth.role"
                >
                  <span class="role-dot" :class="account.role"></span>
                  <span class="switch-label">{{ account.label }}</span>
                  <span class="switch-hint">{{ account.username }}</span>
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>

          <div class="user-chip">
            <span class="avatar">{{ initial }}</span>
            <span class="user-copy">
              <span class="user-name">{{ auth.user?.displayName }}</span>
              <span class="user-role">{{ roleLabel }} · {{ auth.user?.username }}</span>
            </span>
          </div>

          <button type="button" class="logout-btn" title="退出登录" @click="logout">
            <el-icon :size="17"><SwitchButton /></el-icon>
          </button>
        </div>
      </div>
    </header>

    <ErrorBanner />

    <main class="app-main">
      <RouterView v-slot="{ Component }">
        <component :is="Component" />
      </RouterView>
    </main>

    <footer class="app-footer">
      <div class="footer-inner">
        <span><strong>ETrace</strong> · 面向居民电子废弃物的上门回收预约与全链路溯源系统</span>
        <span>教学演示原型 · 不构成法定环保文书</span>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.app-frame {
  display: flex;
  min-height: 100vh;
  flex-direction: column;
}

.topbar {
  position: sticky;
  z-index: 1000;
  top: 0;
  border-bottom: 1px solid rgba(220, 232, 229, 0.82);
  background: rgba(255, 255, 255, 0.93);
  backdrop-filter: blur(16px);
}

.topbar-inner {
  display: flex;
  width: min(1560px, calc(100% - 48px));
  height: 68px;
  margin: 0 auto;
  align-items: center;
  gap: 24px;
}

.brand-link {
  display: inline-flex;
  flex: 0 0 auto;
}

.main-nav {
  display: flex;
  align-items: center;
  gap: 4px;
  height: 100%;
}

.nav-link {
  display: inline-flex;
  position: relative;
  align-items: center;
  gap: 7px;
  height: 100%;
  padding: 0 14px;
  border-radius: 10px;
  color: #5e7772;
  font-size: 13px;
  font-weight: 650;
  transition: color 0.18s ease, background 0.18s ease;
  white-space: nowrap;
}

.nav-link:hover {
  color: var(--et-green-700);
  background: #f2f9f7;
}

.nav-link.router-link-active {
  color: var(--et-green-700);
  background: #eaf7f4;
}

.nav-link.router-link-active::after {
  content: "";
  position: absolute;
  right: 14px;
  bottom: 0;
  left: 14px;
  height: 3px;
  border-radius: 4px 4px 0 0;
  background: var(--et-green-600);
}

.topbar-spacer {
  flex: 1;
}

.topbar-actions {
  display: flex;
  align-items: center;
  gap: 11px;
  min-width: 0;
}

.demo-badge {
  padding: 4px 9px;
  border: 1px solid #cbe8e1;
  border-radius: 999px;
  background: #f2fbf8;
  color: #188374;
  font-size: 10px;
  font-weight: 750;
  letter-spacing: 0.06em;
  white-space: nowrap;
}

.switch-trigger {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 7px 10px;
  border: 1px solid var(--et-line);
  border-radius: 9px;
  background: #fff;
  color: #4c6660;
  cursor: pointer;
  font-size: 12px;
  transition: all 0.18s ease;
  white-space: nowrap;
}

.switch-trigger:hover {
  border-color: #aad5cf;
  color: var(--et-green-700);
  background: #f5fbfa;
}

.switch-trigger:disabled {
  cursor: wait;
  opacity: 0.6;
}

.switch-menu-head {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 13px 16px 8px;
  min-width: 280px;
}

.switch-menu-head strong {
  color: var(--et-green-950);
  font-size: 13px;
}

.switch-menu-head span {
  color: var(--et-muted);
  font-size: 11px;
}

.role-dot {
  width: 8px;
  height: 8px;
  margin-right: 7px;
  border-radius: 50%;
  background: var(--et-green-600);
}

.role-dot.COLLECTOR {
  background: #e0702b;
}

.role-dot.STATION {
  background: #7c5cd6;
}

.role-dot.RECYCLER {
  background: #2c8a55;
}

.role-dot.ADMIN {
  background: #c2413b;
}

.role-dot.RESIDENT {
  background: #1978b9;
}

.switch-label {
  color: var(--et-ink);
  font-size: 12px;
  font-weight: 650;
}

.switch-hint {
  margin-left: auto;
  padding-left: 14px;
  color: #9aada9;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 10px;
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 8px 4px 5px;
  border-radius: 10px;
  background: #f7fbfa;
}

.avatar {
  display: grid;
  width: 30px;
  height: 30px;
  place-items: center;
  border-radius: 9px;
  background: linear-gradient(145deg, #dff4ef, #c4e9e3);
  color: #0b5c55;
  font-size: 13px;
  font-weight: 800;
}

.user-copy {
  display: flex;
  flex-direction: column;
  gap: 2px;
  line-height: 1.1;
}

.user-name {
  max-width: 110px;
  overflow: hidden;
  color: var(--et-ink);
  font-size: 12px;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user-role {
  color: #8ca09c;
  font-size: 10px;
  white-space: nowrap;
}

.logout-btn {
  display: grid;
  width: 32px;
  height: 32px;
  place-items: center;
  border: 1px solid transparent;
  border-radius: 9px;
  background: transparent;
  color: #809590;
  cursor: pointer;
  transition: all 0.18s ease;
}

.logout-btn:hover {
  border-color: #f4d4cf;
  background: #fff7f6;
  color: #b42318;
}

.app-main {
  flex: 1;
  padding: 26px 0 36px;
}

.app-footer {
  border-top: 1px solid rgba(220, 232, 229, 0.85);
  background: rgba(255, 255, 255, 0.55);
  color: #90a4a0;
  font-size: 11px;
}

.footer-inner {
  display: flex;
  width: min(1520px, calc(100% - 64px));
  margin: 0 auto;
  padding: 14px 0 16px;
  justify-content: space-between;
  gap: 20px;
}

.footer-inner strong {
  color: #59736e;
}
</style>
