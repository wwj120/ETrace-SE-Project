<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { orderApi, userApi } from '@/api'
import type { CollectorOption, Order } from '@/types'
import { formatDate, isHighRiskOrder } from '@/utils/format'

const orders = ref<Order[]>([])
const collectors = ref<CollectorOption[]>([])
const selections = reactive<Record<string, string>>({})
const loading = ref(false)
const assigningId = ref('')

const activeSlot = ref('')
const loadFailed = ref(false)
const highRiskCount = computed(() => orders.value.filter((order) => isHighRiskOrder(order.items)).length)
const slotCounts = computed(() => {
  const counts = new Map<string, number>()
  for (const order of orders.value) {
    counts.set(order.slotCode, (counts.get(order.slotCode) ?? 0) + 1)
  }
  return [...counts.entries()].sort(([a], [b]) => a.localeCompare(b))
})
const visibleOrders = computed(() => activeSlot.value
  ? orders.value.filter((order) => order.slotCode === activeSlot.value)
  : orders.value,
)

async function loadData() {
  loading.value = true
  try {
    const [scheduled, collectorList] = await Promise.all([
      orderApi.list({ status: 'Scheduled' }),
      userApi.collectors(),
    ])
    loadFailed.value = false
    orders.value = scheduled.sort((a, b) =>
      a.slotDate.localeCompare(b.slotDate) || a.slotCode.localeCompare(b.slotCode),
    )
    if (!scheduled.some((order) => order.slotCode === activeSlot.value)) activeSlot.value = ''
    collectors.value = collectorList
    for (const order of scheduled) {
      if (!collectorList.some((collector) => collector.id === selections[order.id])) {
        selections[order.id] = collectorList[0]?.id ?? ''
      }
    }
  } catch {
    loadFailed.value = true
  } finally {
    loading.value = false
  }
}

async function assign(order: Order) {
  if (assigningId.value || loading.value) return
  const collectorId = selections[order.id]
  if (!collectorId) {
    ElMessage.warning('请选择要派单的回收员')
    return
  }
  assigningId.value = order.id
  try {
    await orderApi.assign(order.id, collectorId)
    ElMessage.success(`订单 ${order.orderNo} 已派给 ${collectorLabel(collectorId)}`)
    await loadData()
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  } finally {
    assigningId.value = ''
  }
}

function collectorLabel(collectorId: string) {
  const collector = collectors.value.find((item) => item.id === collectorId)
  return collector ? `${collector.displayName}（${collector.username}）` : collectorId
}

onMounted(() => {
  loadData().catch(() => undefined)
})
</script>

<template>
  <div class="page-container">
    <div class="page-heading compact dispatch-heading">
      <div>
        <h1 class="page-title">派单面板</h1>
      </div>
      <div class="heading-actions">
        <el-button class="btn-soft" :loading="loading" :disabled="!!assigningId" @click="loadData">
          <el-icon><Refresh /></el-icon>
          刷新
        </el-button>
      </div>
    </div>

    <section class="dispatch-overview surface" aria-label="派单概况">
      <div class="dispatch-count">
        <span>待派单</span>
        <strong>{{ orders.length }}</strong>
      </div>
      <dl class="dispatch-stats">
        <div><dt><el-icon><User /></el-icon>可用回收员</dt><dd>{{ collectors.length }}</dd></div>
        <div><dt><el-icon><Lock /></el-icon>高风险订单</dt><dd>{{ highRiskCount }}</dd></div>
      </dl>
      <div v-if="orders.length" class="slot-chart" role="group" aria-label="按上门时段筛选">
        <div class="slot-heading">
          <h2>按上门时段筛选</h2>
          <button type="button" :aria-pressed="!activeSlot" @click="activeSlot = ''">全部时段</button>
        </div>
        <button
          v-for="[slot, count] in slotCounts"
          :key="slot"
          type="button"
          class="slot-filter"
          :aria-pressed="activeSlot === slot"
          @click="activeSlot = activeSlot === slot ? '' : slot"
        >
          <span>{{ slot }}</span>
          <span class="slot-track" aria-hidden="true">
            <span :style="{ width: (count / orders.length) * 100 + '%' }"></span>
          </span>
          <span>{{ count }} 单</span>
        </button>
      </div>
    </section>

    <section class="surface flush dispatch-card" v-loading="loading" aria-label="待派单订单">
      <div class="table-toolbar">
        <h2 class="section-title">待派单订单</h2>
        <span v-if="visibleOrders.length">{{ activeSlot || '全部时段' }} · {{ visibleOrders.length }} 单</span>
      </div>

      <div v-if="loadFailed && !orders.length" class="empty-state">订单加载失败，请刷新重试。</div>
      <div v-else-if="!orders.length && !loading" class="empty-state">
        <span class="empty-icon"><el-icon><Promotion /></el-icon></span>
        <h3>暂无待派单订单</h3>
        <p>居民提交预约后，订单会出现在这里。</p>
      </div>
      <ul v-else class="dispatch-list">
        <li v-for="order in visibleOrders" :key="order.id">
          <div class="dispatch-slot">
            <strong>{{ order.slotCode }}</strong>
            <time :datetime="order.slotDate">{{ order.slotDate }}</time>
          </div>
          <div class="dispatch-order">
            <RouterLink class="mono" :to="{ name: 'order-detail', params: { id: order.id } }">
              {{ order.orderNo }}
            </RouterLink>
            <span>{{ order.zoneName }} · {{ order.residentName }} · {{ order.phone }}</span>
            <small>创建于 {{ formatDate(order.createdAt) }}</small>
          </div>
          <div class="dispatch-items">
            <span v-for="item in order.items" :key="item.id">{{ item.categoryName }} ×{{ item.quantity }}</span>
            <span v-if="isHighRiskOrder(order.items)" class="risk-badge high">
              <el-icon><WarningFilled /></el-icon>含高风险
            </span>
          </div>
          <div class="assign-controls">
            <el-select
              v-model="selections[order.id]"
              placeholder="选择回收员"
              :aria-label="`为 ${order.orderNo} 选择回收员`"
              :disabled="!!assigningId || loading"
              data-testid="collector-select"
            >
              <el-option
                v-for="collector in collectors"
                :key="collector.id"
                :label="collectorLabel(collector.id)"
                :value="collector.id"
              />
            </el-select>
            <el-button
              type="primary"
              :loading="assigningId === order.id"
              :disabled="!!assigningId || loading || !selections[order.id]"
              data-testid="assign-button"
              @click="assign(order)"
            >
              <el-icon><Promotion /></el-icon>
              派单
            </el-button>
          </div>
        </li>
      </ul>
    </section>
  </div>
</template>

<style scoped>
.dispatch-heading,
.table-toolbar,
.dispatch-stats div,
.slot-heading,
.assign-controls {
  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.dispatch-overview {
  display: grid;
  grid-template-columns: 0.65fr 1fr minmax(320px, 2fr);
  gap: clamp(20px, 4vw, 56px);
  align-items: center;
  margin-bottom: 20px;
  padding: 24px 28px;
}

.dispatch-overview:not(:has(.slot-chart)) {
  grid-template-columns: 1fr 1.7fr;
}

.dispatch-count strong {
  display: block;
  margin-top: 4px;
  font-size: 64px;
  font-weight: 500;
  letter-spacing: -0.06em;
  line-height: 1;
}

.dispatch-stats {
  margin: 0;
}

.dispatch-stats div {
  padding: 10px 0;
}

.dispatch-stats div + div {
  border-top: 1px solid var(--et-line-soft);
}

.dispatch-stats dt {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--et-muted);
}

.dispatch-stats dd {
  margin: 0;
  font-size: 19px;
  font-weight: 600;
}

.slot-chart {
  border-left: 1px solid var(--et-line-soft);
  padding-left: clamp(20px, 4vw, 56px);
}

.slot-heading h2 {
  margin: 0;
  font-size: 14px;
}

.slot-chart button {
  border: 0;
  padding: 6px 8px;
  border-radius: 10px;
  background: transparent;
  font-size: 13px;
  color: var(--et-muted);
  cursor: pointer;
}

.slot-chart button:hover {
  background: var(--et-surface-muted);
}

.slot-chart button[aria-pressed="true"] {
  color: var(--et-brand-800);
  background: var(--et-brand-50);
  font-weight: 600;
}

.slot-filter {
  display: grid;
  grid-template-columns: 85px 1fr auto;
  align-items: center;
  gap: 16px;
  width: 100%;
  margin-top: 4px;
  font-variant-numeric: tabular-nums;
  text-align: left;
}

.slot-track,
.slot-track span {
  display: block;
  height: 10px;
  border-radius: 999px;
  background: var(--et-data-muted);
}

.slot-track span {
  background: var(--et-ink);
  transition: width var(--et-motion-panel) var(--et-motion-ease);
}

.slot-filter[aria-pressed="true"] .slot-track span {
  background: var(--et-brand-600);
}

.table-toolbar {
  padding: 20px 24px;
  color: var(--et-muted);
  font-size: 13px;
}

.dispatch-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.dispatch-list li {
  display: grid;
  grid-template-columns: 126px 1.2fr 1fr minmax(290px, 1.15fr);
  gap: 20px;
  align-items: center;
  padding: 18px 24px;
  border-top: 1px solid var(--et-line-soft);
}

.dispatch-slot,
.dispatch-order {
  display: grid;
  gap: 4px;
  color: var(--et-muted);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}

.dispatch-slot strong {
  color: var(--et-ink);
  font-size: 17px;
}

.dispatch-order .mono {
  width: fit-content;
  color: var(--et-brand-700);
  font-weight: 650;
  font-size: 14px;
}

.dispatch-order .mono:hover {
  text-decoration: underline;
}

.dispatch-order small {
  font-size: 12px;
}

.dispatch-items {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px 12px;
  font-size: 13px;
}

.assign-controls :deep(.el-select__wrapper) {
  min-height: 40px;
}

@media (max-width: 980px) {
  .dispatch-list li {
    grid-template-columns: 1fr 1.25fr;
    gap: 12px;
  }
}

@media (max-width: 760px) {
  .dispatch-overview {
    padding: 16px;
    grid-template-columns: 1fr 1.7fr;
    gap: 12px;
    margin-bottom: 12px;
  }

  .dispatch-count strong {
    font-size: 46px;
  }

  .slot-chart {
    grid-column: 1 / -1;
    border: 0;
    padding: 0;
  }

  .slot-chart button {
    min-height: 40px;
  }

  .dispatch-list li {
    grid-template-columns: minmax(0, 1fr);
    padding: 16px;
  }

  .dispatch-slot {
    display: flex;
    align-items: center;
    gap: 10px;
  }

  .table-toolbar {
    padding: 16px;
  }

  .table-toolbar .section-title {
    font-size: 15px;
  }

  .assign-controls {
    min-width: 0;
    gap: 8px;
  }
}
</style>
