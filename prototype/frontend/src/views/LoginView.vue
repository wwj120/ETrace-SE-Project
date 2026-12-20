<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { AxiosError } from 'axios'
import BrandLogo from '@/components/BrandLogo.vue'
import { DEMO_ACCOUNTS, useAuthStore, type DemoAccount } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import { User, Van, House, Finished, Setting, UserFilled, Check } from '@element-plus/icons-vue'
import { ROLE_LABELS } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const meta = useMetaStore()

const username = ref('')
const password = ref('')
const selected = ref('')
const loginError = ref('')
const loginErrorCode = ref('')

const roleIcons = { RESIDENT: User, COLLECTOR: Van, STATION: House, RECYCLER: Finished, ADMIN: Setting }
const expired = computed(() => route.query.expired === '1')

function fillAccount(account: DemoAccount) {
  if (auth.loggingIn) return
  username.value = account.username
  password.value = account.password
  selected.value = account.username
  loginError.value = ''
  loginErrorCode.value = ''
}

async function handleLogin() {
  if (auth.loggingIn) return
  loginError.value = ''
  loginErrorCode.value = ''
  if (!username.value.trim() || !password.value) {
    loginError.value = '请输入用户名和密码'
    loginErrorCode.value = 'VALIDATION_ERROR'
    return
  }
  try {
    await auth.login(username.value.trim(), password.value)
    meta.reset()
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    await router.replace(redirect.startsWith('/') ? redirect : auth.homeRoute)
  } catch (error) {
    const axiosError = error as AxiosError<{ code?: string; message?: string }>
    loginErrorCode.value = axiosError.response?.data?.code ?? 'LOGIN_FAILED'
    loginError.value =
      axiosError.response?.data?.message ??
      (axiosError.response
        ? '登录失败，请检查账号密码'
        : '无法连接演示后端，请先运行 npm run dev 或 npm run demo')
  }
}
</script>

<template>
  <main class="login-page">
    <div class="login-workspace">
      <section class="login-cover" aria-label="ETrace 电子废弃物上门回收">
        <BrandLogo />
        <div class="cover-title">电子废弃物<br />上门回收</div>
        <img src="/pickup.webp" width="1536" height="1024" alt="" />
      </section>

      <section class="login-panel" aria-labelledby="login-title">
        <header class="login-title-row">
          <h1 id="login-title">登录回收工作台</h1>
          <span>教学演示</span>
        </header>
        <div class="demo-panel">
          <p>选择演示角色，自动填入账号和密码</p>
          <div class="demo-list" role="group" aria-label="演示账号">
            <button
              v-for="account in DEMO_ACCOUNTS"
              :key="account.username"
              type="button"
              class="demo-account"
              :disabled="auth.loggingIn"
              :aria-pressed="selected === account.username"
              :data-testid="`demo-${account.username}`"
              @click="fillAccount(account)"
            >
              <el-icon :size="18">
                <Check v-if="selected === account.username" />
                <UserFilled v-else-if="account.username === 'resident2'" />
                <component v-else :is="roleIcons[account.role]" />
              </el-icon>
              <span>
                {{ account.username === 'resident2' ? '居民权限测试' : ROLE_LABELS[account.role] }}
                <small class="mono">{{ account.username }}</small>
              </span>
            </button>
          </div>
        </div>
        <p v-if="expired && !loginError" class="login-notice">登录已失效，请重新登录。</p>
        <div v-if="loginError" class="login-notice login-error" role="alert">
          {{ loginError }}
          <small class="mono">{{ loginErrorCode }}</small>
        </div>

        <form class="login-form" :aria-busy="auth.loggingIn" @submit.prevent="handleLogin">
          <label for="login-username">账号</label>
          <el-input
            id="login-username"
            v-model="username"
            data-testid="login-username"
            size="large"
            placeholder="输入账号"
            autocomplete="username"
            :disabled="auth.loggingIn"
            clearable
            @input="selected = ''"
          />
          <label for="login-password">密码</label>
          <el-input
            id="login-password"
            v-model="password"
            data-testid="login-password"
            size="large"
            type="password"
            placeholder="输入密码"
            autocomplete="current-password"
            :disabled="auth.loggingIn"
            show-password
            @input="selected = ''"
          />
          <el-button
            native-type="submit"
            type="primary"
            size="large"
            class="login-submit"
            :loading="auth.loggingIn"
            data-testid="login-submit"
          >
            登录
          </el-button>
        </form>
      </section>

    </div>
  </main>
</template>

<style scoped>
.login-page {
  display: grid;
  min-height: 100svh;
  place-items: center;
  padding: 36px 24px;
}

.login-workspace {
  display: grid;
  grid-template-columns: 0.94fr 1.06fr;
  width: min(100%, 1020px);
  padding: 10px;
  border: 1px solid var(--et-line);
  border-radius: 34px;
  background: white;
  box-shadow: 0 18px 60px #31426112, 0 2px 5px #26335808;
}

.login-cover {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 16px;
  justify-content: space-between;
  padding: 34px 36px;
  background: var(--et-sky);
  border-radius: 25px;
}

.login-cover :deep(.brand-sub) {
  display: none;
}

.cover-title {
  font-size: clamp(40px, 4.6vw, 56px);
  line-height: 1.21;
  letter-spacing: -0.055em;
  font-weight: 800;
}

.login-cover img {
  display: block;
  width: 110%;
  margin-left: -5%;
  height: auto;
}

.login-panel {
  padding: clamp(28px, 4.5vw, 56px);
}

.login-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.login-title-row h1 {
  margin: 0;
  font-size: 28px;
  line-height: 1.3;
  letter-spacing: -0.04em;
}

.login-title-row span {
  color: var(--et-muted);
  font-size: 12px;
}

.demo-panel {
  margin: 24px 0;
}

.demo-panel p,
.login-notice {
  margin: 0 0 14px;
  color: var(--et-muted);
  font-size: 14px;
}

.login-error {
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--et-red-soft);
  color: var(--et-red);
}

.login-error small {
  display: block;
}

.login-form {
  display: grid;
  gap: 8px;
}

.login-form label {
  font-weight: 600;
}

.login-form .el-input + label {
  margin-top: 10px;
}

.login-form :deep(.el-input__wrapper) {
  min-height: 46px;
}

.login-submit {
  width: 100%;
  min-height: 48px;
  margin-top: 16px;
}

.demo-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 9px;
}

.demo-account {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 60px;
  padding: 8px 14px;
  border: 1px solid transparent;
  border-radius: 14px;
  background: var(--et-surface-muted);
  color: var(--et-ink);
  font-size: 14px;
  font-weight: 600;
  text-align: left;
  cursor: pointer;
  transition: background var(--et-motion-fast), border-color var(--et-motion-fast);
}

.demo-account:hover {
  border-color: var(--et-brand-200);
}

.demo-account[aria-pressed="true"] {
  background: var(--et-brand-100);
  color: var(--et-brand-800);
  border-color: var(--et-brand-600);
}

.demo-account:disabled {
  cursor: wait;
}

.demo-account .mono {
  display: block;
  color: var(--et-muted);
  font-size: 12px;
  font-weight: 450;
}

@media (max-width: 820px) {
  .login-page {
    padding: 12px;
    background: white;
  }

  .login-workspace {
    grid-template-columns: 1fr;
    width: min(100%, 480px);
    padding: 0;
    border: 0;
    box-shadow: none;
  }

  .login-cover {
    padding: 18px;
    gap: 20px;
    border-radius: 20px;
  }

  .login-cover :deep(.brand-symbol) {
    width: 30px;
    height: 30px;
    border-radius: 10px;
  }

  .cover-title {
    font-size: clamp(23px, 7vw, 32px);
  }

  .login-cover img {
    position: absolute;
    width: 49%;
    max-height: 88%;
    object-fit: contain;
    right: 2%;
    bottom: 7%;
  }

  .login-panel {
    padding: 22px 8px 16px;
  }

  .login-title-row h1 {
    font-size: 23px;
  }

  .demo-panel {
    margin: 12px 0 18px;
  }

  .demo-account {
    gap: 8px;
    min-height: 55px;
    padding: 7px 10px;
    font-size: 13px;
  }

  .login-form :deep(input) {
    font-size: 16px;
  }
}
</style>
