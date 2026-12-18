import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import '@/styles/base.css'
import App from './App.vue'
import router from './router'
import { useAuthStore } from '@/stores/auth'
import { useUiStore } from '@/stores/ui'
import type { ApiErrorInfo } from '@/types'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)
app.use(router)
app.use(ElementPlus, { locale: zhCn })

for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}

const uiStore = useUiStore()
const authStore = useAuthStore()

window.addEventListener('etrace:api-error', (event) => {
  const detail = (event as CustomEvent<ApiErrorInfo>).detail
  if (detail) uiStore.setApiError(detail)
})

window.addEventListener('etrace:auth-expired', () => {
  authStore.logout()
  if (router.currentRoute.value.name !== 'login') {
    router.replace({ name: 'login', query: { expired: '1' } })
  }
})

app.mount('#app')
