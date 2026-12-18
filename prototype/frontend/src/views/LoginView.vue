<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { AxiosError } from 'axios'
import BrandLogo from '@/components/BrandLogo.vue'
import { DEMO_ACCOUNTS, useAuthStore, type DemoAccount } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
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

const mainAccounts = DEMO_ACCOUNTS.filter((account) => account.username !== 'resident2')
const resident2 = DEMO_ACCOUNTS.find((account) => account.username === 'resident2')

const expired = computed(() => route.query.expired === '1')

function fillAccount(account: DemoAccount) {
  username.value = account.username
  password.value = account.password
  selected.value = account.username
  loginError.value = ''
  loginErrorCode.value = ''
}

async function handleLogin() {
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
    <section class="story-panel">
      <div class="story-glow one"></div>
      <div class="story-glow two"></div>
      <div class="story-top">
        <BrandLogo size="large" light />
        <span class="story-tag">SE · 课程设计</span>
      </div>

      <div class="story-content">
        <p class="story-eyebrow">Chain of Custody · Risk Gate</p>
        <h1>让每一台电子废弃物的去向，<br /><em>都有据可查。</em></h1>
        <p class="story-lead">
          从居民预约、上门核验到站点出站与处置接收，ETrace 将关键交接节点沉淀为只追加的监管链，并对含数据设备施加真实的后端风险门禁。
        </p>

        <div class="chain-card">
          <div class="chain-head">
            <span class="chain-label">实时监管链</span>
            <span class="chain-id mono">E202612180001</span>
          </div>
          <div class="chain-steps">
            <div class="chain-step done">
              <span class="chain-node"><el-icon><Calendar /></el-icon></span>
              <span class="chain-copy"><strong>预约创建</strong><small>ORDER_SCHEDULED</small></span>
            </div>
            <div class="chain-step done">
              <span class="chain-node"><el-icon><Promotion /></el-icon></span>
              <span class="chain-copy"><strong>回收员派单</strong><small>ORDER_ASSIGNED</small></span>
            </div>
            <div class="chain-step active">
              <span class="chain-node"><el-icon><WarningFilled /></el-icon></span>
              <span class="chain-copy"><strong>高风险确认</strong><small>RISK_ACKNOWLEDGED</small></span>
            </div>
            <div class="chain-step">
              <span class="chain-node"><el-icon><Van /></el-icon></span>
              <span class="chain-copy"><strong>上门揽收</strong><small>COLLECTED</small></span>
            </div>
            <div class="chain-step">
              <span class="chain-node"><el-icon><Finished /></el-icon></span>
              <span class="chain-copy"><strong>站点 / 处置接收</strong><small>RECEIVED_BY_RECYCLER</small></span>
            </div>
          </div>
        </div>
      </div>

      <div class="story-footer">
        <div class="story-stat"><strong>5</strong><span>类业务角色</span></div>
        <div class="story-stat"><strong>16</strong><span>条合法状态迁移</span></div>
        <div class="story-stat"><strong>1</strong><span>条可审计事件账本</span></div>
      </div>
    </section>

    <section class="login-panel">
      <div class="login-card fade-up">
        <div class="login-head">
          <span class="login-kicker">WELCOME BACK</span>
          <h2>登录工作台</h2>
          <p>一个站点，五种角色，完整跑通六步主路径。</p>
        </div>

        <div v-if="expired && !loginError" class="session-note">
          <el-icon><Clock /></el-icon>
          登录已失效，请重新登录。
        </div>

        <div v-if="loginError" class="login-error" role="alert">
          <span class="login-error-code mono">[{{ loginErrorCode }}]</span>
          <span>{{ loginError }}</span>
        </div>

        <form class="login-form" @submit.prevent="handleLogin">
          <label class="field-label" for="login-username">账号</label>
          <el-input
            id="login-username"
            v-model="username"
            data-testid="login-username"
            size="large"
            placeholder="例如 resident1"
            autocomplete="username"
            clearable
          >
            <template #prefix><el-icon><User /></el-icon></template>
          </el-input>

          <label class="field-label" for="login-password">密码</label>
          <el-input
            id="login-password"
            v-model="password"
            data-testid="login-password"
            size="large"
            type="password"
            placeholder="请输入密码"
            show-password
            autocomplete="current-password"
          >
            <template #prefix><el-icon><Lock /></el-icon></template>
          </el-input>

          <el-button
            native-type="submit"
            type="primary"
            size="large"
            class="login-submit"
            :loading="auth.loggingIn"
            data-testid="login-submit"
          >
            进入 ETrace
            <el-icon class="el-icon--right"><Right /></el-icon>
          </el-button>
        </form>

        <div class="demo-block">
          <div class="demo-head">
            <div>
              <strong>演示账号</strong>
              <span>点击快捷填入，密码均为 123456</span>
            </div>
            <span class="demo-role-count">01 / 05</span>
          </div>
          <div class="demo-grid">
            <button
              v-for="(account, index) in mainAccounts"
              :key="account.username"
              type="button"
              class="demo-account"
              :class="{ active: selected === account.username }"
              :data-testid="`demo-${account.username}`"
              @click="fillAccount(account)"
            >
              <span class="demo-index mono">{{ String(index + 1).padStart(2, '0') }}</span>
              <span class="demo-account-copy">
                <strong>{{ ROLE_LABELS[account.role] }}</strong>
                <small class="mono">{{ account.username }}</small>
              </span>
              <el-icon class="demo-arrow"><Right /></el-icon>
            </button>
          </div>
          <button
            v-if="resident2"
            type="button"
            class="resident2-link"
            data-testid="demo-resident2"
            @click="fillAccount(resident2)"
          >
            <el-icon><View /></el-icon>
            <span>使用 <b class="mono">resident2</b> 验证跨居民访问返回 403</span>
          </button>
        </div>

        <p class="login-disclaimer">
          <el-icon><CircleCheck /></el-icon>
          教学演示系统 · 演示数据均为虚构 · 凭证不构成法定环保文书
        </p>
      </div>
    </section>
  </main>
</template>

<style scoped>
.login-page {
  display: grid;
  min-height: 100vh;
  grid-template-columns: minmax(0, 1.12fr) minmax(540px, 0.88fr);
  background: #f5faf8;
}

.story-panel {
  position: relative;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 40px 58px 32px;
  background:
    linear-gradient(145deg, rgba(9, 78, 72, 0.98), rgba(6, 48, 44, 1)),
    #073d38;
  color: #fff;
}

.story-panel::before {
  content: "";
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(255, 255, 255, 0.035) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, 0.035) 1px, transparent 1px);
  background-size: 54px 54px;
  mask-image: linear-gradient(to bottom, rgba(0, 0, 0, 0.75), transparent 80%);
  pointer-events: none;
}

.story-glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(4px);
  pointer-events: none;
}

.story-glow.one {
  right: -100px;
  top: 100px;
  width: 420px;
  height: 420px;
  background: radial-gradient(circle, rgba(32, 169, 156, 0.27), transparent 62%);
}

.story-glow.two {
  left: 40%;
  bottom: -210px;
  width: 520px;
  height: 520px;
  background: radial-gradient(circle, rgba(245, 158, 11, 0.12), transparent 62%);
}

.story-top {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
}

.story-tag {
  padding: 6px 11px;
  border: 1px solid rgba(255, 255, 255, 0.2);
  border-radius: 999px;
  color: rgba(255, 255, 255, 0.66);
  font-size: 10px;
  font-weight: 650;
  letter-spacing: 0.1em;
  text-transform: uppercase;
}

.story-content {
  position: relative;
  z-index: 1;
  max-width: 700px;
  margin: auto 0;
  padding: 40px 0 22px;
}

.story-eyebrow {
  margin-bottom: 18px;
  color: #95dacf;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.18em;
  text-transform: uppercase;
}

.story-content h1 {
  margin-bottom: 22px;
  font-size: clamp(38px, 3.5vw, 56px);
  font-weight: 760;
  letter-spacing: -0.05em;
  line-height: 1.22;
}

.story-content h1 em {
  position: relative;
  color: #8ee3d7;
  font-style: normal;
}

.story-content h1 em::after {
  content: "";
  position: absolute;
  right: 0;
  bottom: 4px;
  left: 0;
  height: 5px;
  border-radius: 4px;
  background: rgba(142, 227, 215, 0.25);
}

.story-lead {
  max-width: 610px;
  margin-bottom: 32px;
  color: rgba(229, 247, 243, 0.67);
  font-size: 14px;
  line-height: 1.9;
}

.chain-card {
  max-width: 600px;
  border: 1px solid rgba(255, 255, 255, 0.13);
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.065);
  box-shadow: 0 22px 50px rgba(0, 0, 0, 0.13);
  padding: 17px 20px 14px;
  backdrop-filter: blur(10px);
}

.chain-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 13px;
}

.chain-label {
  color: rgba(230, 249, 245, 0.7);
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.12em;
  text-transform: uppercase;
}

.chain-id {
  color: rgba(199, 238, 232, 0.55);
  font-size: 10px;
}

.chain-steps {
  display: flex;
  flex-direction: column;
  gap: 0;
}

.chain-step {
  display: flex;
  align-items: center;
  gap: 11px;
  position: relative;
  padding: 0 0 10px;
}

.chain-step:last-child {
  padding-bottom: 0;
}

.chain-step::before {
  content: "";
  position: absolute;
  top: 26px;
  bottom: -7px;
  left: 11px;
  width: 1px;
  background: rgba(255, 255, 255, 0.13);
}

.chain-step:last-child::before {
  display: none;
}

.chain-node {
  display: grid;
  z-index: 1;
  width: 23px;
  height: 23px;
  place-items: center;
  border: 1px solid rgba(255, 255, 255, 0.18);
  border-radius: 50%;
  background: #0d514a;
  color: rgba(255, 255, 255, 0.37);
  font-size: 11px;
}

.chain-step.done .chain-node {
  border-color: rgba(124, 230, 210, 0.36);
  background: rgba(45, 176, 157, 0.24);
  color: #a2efe2;
}

.chain-step.active .chain-node {
  border-color: #f5b453;
  background: rgba(245, 158, 11, 0.22);
  color: #ffd28d;
  box-shadow: 0 0 0 4px rgba(245, 158, 11, 0.08);
}

.chain-copy {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  flex: 1;
  gap: 14px;
}

.chain-copy strong {
  color: rgba(247, 255, 253, 0.88);
  font-size: 12px;
  font-weight: 600;
}

.chain-copy small {
  color: rgba(190, 233, 226, 0.4);
  font-size: 9px;
}

.chain-step.active .chain-copy strong {
  color: #ffe0b0;
}

.story-footer {
  position: relative;
  z-index: 1;
  display: flex;
  gap: 28px;
  padding-top: 15px;
  border-top: 1px solid rgba(255, 255, 255, 0.1);
}

.story-stat {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.story-stat strong {
  color: #b7f4e9;
  font-size: 19px;
  font-weight: 760;
}

.story-stat span {
  color: rgba(225, 245, 241, 0.5);
  font-size: 10px;
}

.login-panel {
  display: grid;
  place-items: center;
  padding: 34px 56px;
  background:
    radial-gradient(circle at 80% 20%, rgba(32, 169, 156, 0.08), transparent 21rem),
    #f5faf8;
}

.login-card {
  width: min(520px, 100%);
  border: 1px solid rgba(220, 232, 229, 0.86);
  border-radius: 24px;
  background: #fff;
  box-shadow: 0 22px 70px rgba(7, 61, 56, 0.1);
  padding: 34px 36px 26px;
}

.login-head {
  margin-bottom: 22px;
}

.login-kicker {
  color: var(--et-green-700);
  font-size: 10px;
  font-weight: 750;
  letter-spacing: 0.16em;
}

.login-head h2 {
  margin: 8px 0 8px;
  color: var(--et-green-950);
  font-size: 27px;
  font-weight: 800;
  letter-spacing: -0.045em;
}

.login-head p {
  margin: 0;
  color: var(--et-muted);
  font-size: 13px;
}

.session-note {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 14px;
  padding: 10px 12px;
  border: 1px solid #f2d8aa;
  border-radius: 10px;
  background: #fffaf1;
  color: #a15c08;
  font-size: 12px;
}

.login-error {
  display: flex;
  flex-direction: column;
  gap: 3px;
  margin-bottom: 14px;
  padding: 10px 13px;
  border-left: 3px solid #d92d20;
  border-radius: 8px;
  background: #fff4f2;
  color: #8d1f17;
  font-size: 12px;
  line-height: 1.5;
}

.login-error-code {
  color: #b42318;
  font-size: 10px;
  font-weight: 700;
}

.login-form {
  display: flex;
  flex-direction: column;
}

.field-label {
  margin: 0 0 7px;
  color: var(--et-ink-soft);
  font-size: 12px;
  font-weight: 650;
}

.field-label:not(:first-child) {
  margin-top: 14px;
}

.login-submit {
  width: 100%;
  margin-top: 21px;
  font-size: 14px;
}

.demo-block {
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px solid var(--et-line-soft);
}

.demo-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 11px;
}

.demo-head > div {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.demo-head strong {
  color: var(--et-ink);
  font-size: 12px;
}

.demo-head span {
  color: #92a5a1;
  font-size: 10px;
}

.demo-head .demo-role-count {
  font-family: "Cascadia Code", Consolas, monospace;
}

.demo-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.demo-account {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  padding: 9px 10px;
  border: 1px solid var(--et-line-soft);
  border-radius: 10px;
  background: #fbfdfc;
  color: var(--et-ink);
  cursor: pointer;
  text-align: left;
  transition: all 0.18s ease;
}

.demo-account:hover,
.demo-account.active {
  border-color: #a7d8d1;
  background: #f0faf7;
  box-shadow: 0 4px 14px rgba(15, 118, 110, 0.06);
}

.demo-index {
  color: #a4b8b4;
  font-size: 9px;
}

.demo-account-copy {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 2px;
}

.demo-account-copy strong {
  font-size: 11px;
  font-weight: 700;
}

.demo-account-copy small {
  color: #8da29e;
  font-size: 9px;
}

.demo-arrow {
  color: #acbfbb;
  font-size: 11px;
}

.demo-account:hover .demo-arrow,
.demo-account.active .demo-arrow {
  color: var(--et-green-600);
}

.resident2-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  align-self: flex-start;
  margin-top: 11px;
  padding: 0;
  border: 0;
  background: transparent;
  color: #9baca8;
  cursor: pointer;
  font-size: 10px;
}

.resident2-link:hover {
  color: var(--et-green-700);
}

.resident2-link b {
  font-weight: 600;
}

.login-disclaimer {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin: 20px 0 0;
  color: #a4b4b1;
  font-size: 10px;
  line-height: 1.6;
}

.login-disclaimer .el-icon {
  flex: 0 0 auto;
  margin-top: 2px;
  color: #83bdb3;
}

@media (max-width: 1250px) {
  .login-page {
    grid-template-columns: 1fr 540px;
  }
  .story-panel {
    padding: 34px 40px 26px;
  }
  .login-panel {
    padding: 28px;
  }
}
</style>
