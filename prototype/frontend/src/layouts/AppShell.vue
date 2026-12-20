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
        { to: '/resident/orders', label: '我的订单', icon: 'Tickets' },
        { to: '/resident/create', label: '新建预约', icon: 'Plus' },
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
  <div class="app-frame" :class="{ 'has-dock': navItems.length > 1 }">
    <header class="topbar">
      <div class="topbar-inner">
        <RouterLink to="/" class="brand-link" aria-label="ETrace 首页">
          <BrandLogo />
        </RouterLink>

        <nav class="main-nav" :class="{ single: navItems.length === 1 }" aria-label="主导航">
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
  border-bottom: 1px solid var(--et-line);
  background: var(--et-white);
}

.topbar-inner {
  display: flex;
  width: min(1376px, calc(100% - 64px));
  height: 68px;
  margin: 0 auto;
  align-items: center;
  gap: clamp(18px, 4vw, 64px);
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
  border-radius: 0;
  color: var(--et-muted);
  font-size: 13px;
  font-weight: 650;
  transition: color 0.18s ease, background 0.18s ease;
  white-space: nowrap;
}

.nav-link:hover {
  color: var(--et-brand-700);
  background: var(--et-brand-50);
}

.nav-link.router-link-active {
  color: var(--et-brand-800);
}

.nav-link.router-link-active::after {
  content: "";
  position: absolute;
  right: 14px;
  bottom: 0;
  left: 14px;
  height: 3px;
  border-radius: 4px 4px 0 0;
  background: var(--et-brand-600);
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
  color: var(--et-muted);
  font-size: 12px;
  white-space: nowrap;
}

.switch-trigger {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 7px 10px;
  border: 1px solid var(--et-line);
  border-radius: 999px;
  background: #fff;
  color: var(--et-ink-soft);
  cursor: pointer;
  font-size: 12px;
  transition: all 0.18s ease;
  white-space: nowrap;
}

.switch-trigger:hover {
  border-color: var(--et-brand-200);
  color: var(--et-brand-700);
  background: var(--et-brand-50);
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
  color: var(--et-brand-950);
  font-size: 13px;
}

.switch-menu-head span {
  color: var(--et-muted);
  font-size: 11px;
}

.switch-label {
  color: var(--et-ink);
  font-size: 12px;
  font-weight: 650;
}

.switch-hint {
  margin-left: auto;
  padding-left: 14px;
  color: var(--et-muted);
  font-family: var(--et-font-mono);
  font-size: 10px;
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 8px 4px 5px;
  border-radius: 10px;

}

.avatar {
  display: grid;
  width: 30px;
  height: 30px;
  place-items: center;
  border-radius: 50%;
  background: var(--et-sky);
  color: var(--et-ink-soft);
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
  color: var(--et-muted);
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
  color: var(--et-muted);
  cursor: pointer;
  transition: all 0.18s ease;
}

.logout-btn:hover {
  border-color: #f4d4cf;
  background: #fff7f6;
  color: var(--et-red);
}

.app-main {
  flex: 1;
  padding: 26px 0 36px;
}

@media (max-width: 980px) {
  .topbar-inner {
    width: calc(100% - 40px);
    gap: 12px;
  }

  .demo-badge,
  .brand-link :deep(.brand-sub) {
    display: none;
  }
}

@media (max-width: 840px) {
  .topbar-inner {
    height: 60px;
    width: calc(100% - 28px);
    gap: 6px;
  }

  .topbar-actions {
    gap: 6px;
  }

  .switch-trigger,
  .logout-btn {
    min-height: 40px;
  }

  .main-nav.single {
    display: none;
  }

  .has-dock {
    --dock-height: calc(68px + env(safe-area-inset-bottom));
    padding-bottom: var(--dock-height);
  }

  .main-nav {
    position: fixed;
    inset: auto 0 0;
    height: var(--dock-height);
    padding: 6px 12px calc(6px + env(safe-area-inset-bottom));
    border-top: 1px solid var(--et-line);
    background: var(--et-white);
    box-shadow: 0 -4px 16px #15254d06;
  }

  .nav-link {
    flex: 1;
    flex-direction: column;
    justify-content: center;
    gap: 3px;
    padding: 0;
    font-size: 12px;
    border-radius: 15px;
  }

  .nav-link .el-icon {
    font-size: 20px !important;
  }

  .nav-link.router-link-active {
    background: var(--et-brand-100);
    color: var(--et-brand-950);
  }

  .nav-link.router-link-active::after {
    display: none;
  }

  .app-main {
    padding: 18px 0 24px;
  }
}

@media (max-width: 520px) {
  .user-chip {
    display: none;
  }

  .brand-link :deep(.brand-symbol) {
    width: 34px;
    height: 34px;
    border-radius: 11px;
  }
}
</style>
