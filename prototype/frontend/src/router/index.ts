import { createRouter, createWebHistory } from 'vue-router'
import type { Role } from '@/types'
import { useAuthStore } from '@/stores/auth'
import { useUiStore } from '@/stores/ui'

declare module 'vue-router' {
  interface RouteMeta {
    public?: boolean
    roles?: Role[]
    title?: string
  }
}

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/LoginView.vue'),
      meta: { public: true, title: '登录' },
    },
    {
      path: '/',
      component: () => import('@/layouts/AppShell.vue'),
      children: [
        {
          path: '',
          redirect: () => {
            const auth = useAuthStore()
            return auth.homeRoute
          },
        },
        {
          path: 'resident/create',
          name: 'resident-create',
          component: () => import('@/views/resident/CreateOrderView.vue'),
          meta: { roles: ['RESIDENT'], title: '新建预约' },
        },
        {
          path: 'resident/orders',
          name: 'resident-orders',
          component: () => import('@/views/resident/OrdersView.vue'),
          meta: { roles: ['RESIDENT'], title: '我的订单' },
        },
        {
          path: 'orders/:id',
          name: 'order-detail',
          component: () => import('@/views/OrderDetailView.vue'),
          meta: { roles: ['RESIDENT', 'ADMIN', 'COLLECTOR'], title: '订单详情' },
        },
        {
          path: 'orders/:id/certificate',
          name: 'order-certificate',
          component: () => import('@/views/CertificateView.vue'),
          meta: { roles: ['RESIDENT', 'ADMIN'], title: '回收凭证' },
        },
        {
          path: 'collector/tasks',
          name: 'collector-tasks',
          component: () => import('@/views/collector/TasksView.vue'),
          meta: { roles: ['COLLECTOR'], title: '今日任务' },
        },
        {
          path: 'station',
          name: 'station',
          component: () => import('@/views/station/StationView.vue'),
          meta: { roles: ['STATION'], title: '站点作业' },
        },
        {
          path: 'recycler',
          name: 'recycler',
          component: () => import('@/views/recycler/RecyclerView.vue'),
          meta: { roles: ['RECYCLER'], title: '待接收' },
        },
        {
          path: 'admin/dispatch',
          name: 'admin-dispatch',
          component: () => import('@/views/admin/DispatchView.vue'),
          meta: { roles: ['ADMIN'], title: '派单面板' },
        },
        {
          path: 'admin/exceptions',
          name: 'admin-exceptions',
          component: () => import('@/views/admin/ExceptionsView.vue'),
          meta: { roles: ['ADMIN'], title: '异常处置' },
        },
        {
          path: 'admin/config',
          name: 'admin-config',
          component: () => import('@/views/admin/ConfigView.vue'),
          meta: { roles: ['ADMIN'], title: '基础配置' },
        },
      ],
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/',
    },
  ],
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    if (to.name === 'login' && auth.isLoggedIn) return auth.homeRoute
    return true
  }
  if (!auth.isLoggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.meta.roles && (!auth.user || !to.meta.roles.includes(auth.user.role))) {
    return auth.homeRoute
  }
  return true
})

router.afterEach((to) => {
  document.title = `${to.meta.title ?? 'ETrace'} · ETrace`
  useUiStore().clearApiError()
})

export default router
