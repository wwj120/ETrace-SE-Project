import { createApp } from 'vue'
import { createPinia } from 'pinia'
import {
  ElButton,
  ElConfigProvider,
  ElDialog,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
  ElIcon,
  ElInput,
  ElInputNumber,
  ElLoading,
  ElOption,
  ElSelect,
  ElSwitch,
  ElTag,
} from 'element-plus'
import {
  ArrowDown, Back, Box, Calendar, CircleCheck, CircleCheckFilled, CircleClose,
  CircleCloseFilled, Clock, Cpu, Delete, DocumentChecked, DocumentDelete, EditPen,
  Files, Finished, House, InfoFilled, Iphone, Location, Lock, MagicStick, Plus,
  PriceTag, Printer, Promotion, Refresh, RefreshRight, RemoveFilled, Right, Setting,
  Sort, SwitchButton, Tickets, Timer, Tools, User, Van, View, WarningFilled,
  WarnTriangleFilled,
} from '@element-plus/icons-vue'
import 'element-plus/es/components/button/style/css'
import 'element-plus/es/components/dialog/style/css'
import 'element-plus/es/components/dropdown/style/css'
import 'element-plus/es/components/input/style/css'
import 'element-plus/es/components/input-number/style/css'
import 'element-plus/es/components/loading/style/css'
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'
import 'element-plus/es/components/select/style/css'
import 'element-plus/es/components/switch/style/css'
import 'element-plus/es/components/tag/style/css'
import '@fontsource-variable/inter'
import '@fontsource-variable/geist-mono'
import '@fontsource-variable/noto-sans-sc'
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
app.use(ElLoading)

for (const component of [
  ElButton, ElConfigProvider, ElDialog, ElDropdown, ElDropdownItem, ElDropdownMenu,
  ElIcon, ElInput, ElInputNumber, ElOption, ElSelect, ElSwitch, ElTag,
]) {
  app.use(component)
}

for (const [name, component] of Object.entries({
  ArrowDown, Back, Box, Calendar, CircleCheck, CircleCheckFilled, CircleClose,
  CircleCloseFilled, Clock, Cpu, Delete, DocumentChecked, DocumentDelete, EditPen,
  Files, Finished, House, InfoFilled, Iphone, Location, Lock, MagicStick, Plus,
  PriceTag, Printer, Promotion, Refresh, RefreshRight, RemoveFilled, Right, Setting,
  Sort, SwitchButton, Tickets, Timer, Tools, User, Van, View, WarningFilled,
  WarnTriangleFilled,
})) {
  app.component(name, component)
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
