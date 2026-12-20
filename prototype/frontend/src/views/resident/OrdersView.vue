<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, ElTable, ElTableColumn as TableColumn } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import 'element-plus/es/components/table/style/css'
import { orderApi } from '@/api'
import RiskAckDialog from '@/components/RiskAckDialog.vue'
import StatusChip from '@/components/StatusChip.vue'
import { useMetaStore } from '@/stores/meta'
import type { Order, OrderStatus } from '@/types'
import { isHighRiskOrder, RISK_LABELS } from '@/utils/format'
import type { RiskLevel } from '@/types'

const route = useRoute()
const router = useRouter()
const ElTableColumn = TableColumn<Order>
const metaStore = useMetaStore()

const FILTER_OPTIONS = [
  { key: 'all', label: '全部' },
  { key: 'active', label: '进行中' },
  { key: 'completed', label: '已完成' },
  { key: 'closed', label: '已关闭' },
] as const
type FilterKey = (typeof FILTER_OPTIONS)[number]['key']

const FILTER_STATUSES: Record<Exclude<FilterKey, 'all'>, OrderStatus[]> = {
  active: ['Scheduled', 'Assigned', 'Collected', 'AtStation', 'Outbound', 'Exception'],
  completed: ['ReceivedByRecycler', 'Certified'],
  closed: ['Cancelled', 'Rejected'],
}

const orders = ref<Order[]>([])
const loading = ref(true)
const loadFailed = ref(false)
const exportingId = ref<string | null>(null)
const filter = ref<FilterKey>('all')
const searchText = ref('')
const riskDialogVisible = ref(false)
const riskOrder = ref<Order | null>(null)

const createdNo = computed(() => orders.value.find(
  (order) => order.orderNo === route.query.created && order.status === 'Scheduled',
)?.orderNo)

const pickup = computed(() => orders.value
  .filter((order) => order.status === 'Scheduled' || order.status === 'Assigned')
  .sort((a, b) => a.slotDate.localeCompare(b.slotDate) || a.slotCode.localeCompare(b.slotCode))[0],
)

const stats = computed(() => ({
  scheduled: orders.value.filter((order) => order.status === 'Scheduled').length,
  handover: orders.value.filter(
    (order) => order.status === 'Assigned' && !order.residentConfirmedAt,
  ).length,
  riskPending: orders.value.filter(
    (order) =>
      ['Scheduled', 'Assigned'].includes(order.status) &&
      isHighRiskOrder(order.items) &&
      !order.riskAck,
  ).length,
  certificate: orders.value.filter((order) => order.status === 'ReceivedByRecycler').length,
}))

const searchTerms = computed(() =>
  searchText.value.normalize('NFKC').toLowerCase().split(/\s+/).filter(Boolean),
)
const matchingOrders = computed(() => {
  if (!searchTerms.value.length) return orders.value
  return orders.value.filter((order) => {
    const fields = [
      order.orderNo,
      order.zoneName,
      order.slotDate,
      ...order.items.map((item) => item.categoryName),
    ]
    const searchable = fields.join(' ').normalize('NFKC').toLowerCase()
    return searchTerms.value.every((term) => searchable.includes(term))
  })
})

const filterCounts = computed(() => ({
  all: matchingOrders.value.length,
  active: matchingOrders.value.filter((order) => FILTER_STATUSES.active.includes(order.status)).length,
  completed: matchingOrders.value.filter((order) => FILTER_STATUSES.completed.includes(order.status)).length,
  closed: matchingOrders.value.filter((order) => FILTER_STATUSES.closed.includes(order.status)).length,
}))

const filteredOrders = computed(() => {
  const selected = filter.value
  if (selected === 'all') return matchingOrders.value
  return matchingOrders.value.filter((order) => FILTER_STATUSES[selected].includes(order.status))
})

const filterIndex = computed(() => FILTER_OPTIONS.findIndex((option) => option.key === filter.value))
const hasFilters = computed(() => filter.value !== 'all' || searchTerms.value.length > 0)

function clearFilters() {
  filter.value = 'all'
  searchText.value = ''
}

function upsert(order: Order) {
  const index = orders.value.findIndex((item) => item.id === order.id)
  if (index >= 0) orders.value[index] = { ...orders.value[index], ...order }
  else orders.value.unshift(order)
}

async function loadOrders() {
  loading.value = true
  try {
    orders.value = await orderApi.list()
    loadFailed.value = false
  } catch {
    loadFailed.value = true
  } finally {
    loading.value = false
  }
}

function viewDetail(order: Order) {
  router.push({ name: 'order-detail', params: { id: order.id } })
}

function openRiskDialog(order: Order) {
  riskOrder.value = order
  riskDialogVisible.value = true
}

function onRiskSubmitted(order: Order) {
  upsert(order)
}

async function confirmHandover(order: Order) {
  try {
    const updated = await orderApi.confirmHandover(order.id)
    upsert(updated)
    ElMessage.success('现场交接已确认，等待回收员揽收')
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  }
}

async function cancelOrder(order: Order) {
  try {
    await ElMessageBox.confirm(
      `取消后订单 ${order.orderNo} 将释放 ${order.slotDate} ${order.slotCode} 的时段容量，且不可恢复。`,
      '取消预约',
      {
        confirmButtonText: '确认取消',
        cancelButtonText: '暂不取消',
        type: 'warning',
        confirmButtonClass: 'el-button--danger',
      },
    )
  } catch {
    return
  }
  try {
    const updated = await orderApi.cancel(order.id, '居民取消预约，释放时段容量')
    upsert(updated)
    await metaStore.load(true).catch(() => undefined)
    ElMessage.success('预约已取消，时段容量已释放')
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  }
}

async function exportCertificate(order: Order) {
  if (exportingId.value) return
  exportingId.value = order.id
  try {
    if (order.status === 'ReceivedByRecycler') {
      const { certNo, issuedAt } = await orderApi.issueCertificate(order.id)
      upsert({ ...order, status: 'Certified', certificate: { certNo, issuedAt } })
    }
    await router.push({ name: 'order-certificate', params: { id: order.id } })
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  } finally {
    exportingId.value = null
  }
}

function highRisk(order: Order) {
  return isHighRiskOrder(order.items)
}

function riskLabel(level: RiskLevel) {
  return RISK_LABELS[level]
}

onMounted(() => {
  loadOrders().catch(() => undefined)
})
</script>

<template>
  <div class="page-container">
    <div class="page-heading compact orders-heading">
      <div>
        <h1 class="page-title">我的回收订单</h1>
      </div>
      <div class="heading-actions">
        <el-button class="btn-soft refresh" aria-label="刷新订单" :loading="loading" @click="loadOrders">
          <el-icon><Refresh /></el-icon>
          <span class="refresh-text">刷新</span>
        </el-button>
        <el-button v-if="orders.length" type="primary" @click="router.push({ name: 'resident-create' })">
          <el-icon><Plus /></el-icon>
          新建预约
        </el-button>
      </div>
    </div>

    <div v-if="createdNo" class="created-banner" role="status">
      <div class="created-icon" aria-hidden="true"><el-icon><CircleCheckFilled /></el-icon></div>
      <div>
        <strong>预约创建成功</strong>
        <p>
          订单 <b class="mono">{{ createdNo }}</b> 等待管理员派单。
        </p>
      </div>
    </div>

    <div v-if="orders.length" class="order-overview" :class="{ 'with-pickup': pickup }">
      <section v-if="pickup" class="pickup-panel">
        <div>
          <h2>待上门 · {{ pickup.zoneName }}</h2>
          <strong>{{ pickup.slotCode }}</strong>
          <time :datetime="pickup.slotDate">{{ pickup.slotDate }}</time>
          <button class="pickup-link" type="button" @click="viewDetail(pickup)">
            查看预约 <el-icon><Right /></el-icon>
          </button>
        </div>
        <img src="/pickup.webp" alt="" width="1536" height="1024" />
      </section>
      <dl class="status-summary" aria-label="订单进度">
        <div><dt><el-icon><Calendar /></el-icon>待派单</dt><dd>{{ stats.scheduled }}</dd></div>
        <div><dt><el-icon><Van /></el-icon>待现场交接</dt><dd>{{ stats.handover }}</dd></div>
        <div :class="{ attention: stats.riskPending }">
          <dt><el-icon><Lock /></el-icon>高风险待确认</dt><dd>{{ stats.riskPending }}</dd>
        </div>
        <div><dt><el-icon><DocumentChecked /></el-icon>待出具凭证</dt><dd>{{ stats.certificate }}</dd></div>
      </dl>
    </div>

    <div v-if="!orders.length && !loading && !loadFailed" class="first-booking">
      <section class="pickup-panel">
        <div>
          <h2>还没有回收预约</h2>
          <p>手机、电脑和小家电都可以预约上门回收。</p>
          <el-button size="large" type="primary" @click="router.push({ name: 'resident-create' })">
            新建第一单 <el-icon class="el-icon--right"><Right /></el-icon>
          </el-button>
        </div>
        <img src="/pickup.webp" alt="" width="1536" height="1024" />
      </section>
      <section class="surface surface-pad pickup-guide">
        <h2 class="section-title">回收流程</h2>
        <ol>
          <li>
            <el-icon><Calendar /></el-icon>
            <div><strong>预约上门</strong><p>选择服务区、时段和回收品类，填写地址。</p></div>
          </li>
          <li>
            <el-icon><Van /></el-icon>
            <div><strong>现场交接</strong><p>回收员到达后确认交接。手机等含数据设备还需完成风险确认。</p></div>
          </li>
          <li>
            <el-icon><DocumentChecked /></el-icon>
            <div><strong>查看凭证</strong><p>在订单详情跟踪去向，处置方接收后可导出凭证。</p></div>
          </li>
        </ol>
      </section>
    </div>
    <div v-else-if="!orders.length" class="surface empty-state" role="status">
      {{ loading ? '正在读取订单…' : '订单加载失败，请刷新重试。' }}
    </div>
    <section v-else class="surface flush order-table-card" aria-label="订单列表" :aria-busy="loading">
      <div class="table-toolbar">
        <div
          class="filter-tabs"
          role="group"
          aria-label="按订单状态筛选"
          :style="{
            '--active-filter': filterIndex,
            '--active-column': filterIndex % 2,
            '--active-row': Math.floor(filterIndex / 2),
          }"
        >
          <button
            v-for="item in FILTER_OPTIONS"
            :key="item.key"
            type="button"
            class="filter-tab"
            :aria-pressed="filter === item.key"
            @click="filter = item.key"
          >
            {{ item.label }}
            <span>{{ filterCounts[item.key] }}</span>
          </button>
        </div>
        <div class="search-tools">
          <el-input
            v-model="searchText"
            clearable
            class="order-search"
            aria-label="搜索订单"
            placeholder="订单号、服务区、品类"
          >
            <template #prefix><el-icon><Search /></el-icon></template>
          </el-input>
          <button v-if="hasFilters" type="button" class="reset-filters" @click="clearFilters">
            重置
          </button>
          <span v-if="hasFilters" class="filter-result" role="status">
            {{ filteredOrders.length }} 笔
          </span>
        </div>
      </div>

      <el-table v-loading="loading" :data="filteredOrders" class="order-table">
        <template #empty>
          <div class="empty-state">
            <h3>没有符合条件的订单</h3>
            <p>试试其他关键词或切换订单状态。</p>
          </div>
        </template>

        <el-table-column label="订单 / 服务区" min-width="220">
          <template #default="{ row }">
            <div class="order-id-cell">
              <button type="button" class="order-no mono" @click="viewDetail(row)">
                {{ row.orderNo }}
              </button>
              <div class="order-sub">
                <span>{{ row.zoneName }}</span>
                <span class="dot">·</span>
                <span>{{ row.slotDate }} {{ row.slotCode }}</span>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="品类明细" min-width="184">
          <template #default="{ row }">
            <div class="order-items">
              <div v-for="item in row.items" :key="item.id" class="order-item-line">
                <span class="item-name">{{ item.categoryName }}</span>
                <span class="risk-badge" :class="String(item.riskLevel).toLowerCase()">
                  {{ riskLabel(item.riskLevel) }}
                </span>
                <span class="item-qty mono">×{{ item.quantity }}</span>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="联系电话" width="128">
          <template #default="{ row }">
            <span class="phone-cell mono">{{ row.phone }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="132">
          <template #default="{ row }">
            <div class="status-cell">
              <StatusChip :status="row.status" />
              <span v-if="row.status === 'Assigned' && row.assignment" class="status-sub">
                {{ row.assignment.collectorName }}
              </span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="核验进度" width="166">
          <template #default="{ row }">
            <div class="check-cell">
              <div class="check-line" :class="{ done: row.residentConfirmedAt }">
                <el-icon>
                  <CircleCheckFilled v-if="row.residentConfirmedAt" />
                  <Clock v-else />
                </el-icon>
                现场交接：{{ row.residentConfirmedAt ? '已确认' : '未确认' }}
              </div>
              <div class="check-line" :class="{ done: !highRisk(row) || row.riskAck }">
                <el-icon>
                  <CircleCheckFilled v-if="!highRisk(row) || row.riskAck" />
                  <WarningFilled v-else />
                </el-icon>
                {{ !highRisk(row) ? '低风险：无需确认' : row.riskAck ? '风险确认：已完成' : '风险确认：待完成' }}
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="258" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button size="small" class="btn-soft" @click="viewDetail(row)">详情</el-button>
              <template v-if="row.status === 'Scheduled'">
                <el-button
                  size="small"
                  class="btn-danger-soft"
                  data-testid="cancel-order"
                  @click="cancelOrder(row)"
                >
                  取消预约
                </el-button>
              </template>
              <template v-if="row.status === 'Assigned'">
                <el-button
                  v-if="highRisk(row) && !row.riskAck"
                  size="small"
                  type="primary"
                  data-testid="risk-ack-button"
                  @click="openRiskDialog(row)"
                >
                  风险确认
                </el-button>
                <el-button
                  v-if="!row.residentConfirmedAt"
                  size="small"
                  class="btn-soft"
                  data-testid="confirm-handover"
                  @click="confirmHandover(row)"
                >
                  确认现场交接
                </el-button>
              </template>
              <template v-if="row.status === 'ReceivedByRecycler' || row.status === 'Certified'">
                <el-button
                  size="small"
                  type="primary"
                  data-testid="export-certificate"
                  :loading="exportingId === row.id"
                  :disabled="exportingId !== null && exportingId !== row.id"
                  @click="exportCertificate(row)"
                >
                  {{ row.status === 'ReceivedByRecycler' ? '导出凭证' : '查看凭证' }}
                </el-button>
              </template>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <RiskAckDialog
      v-if="riskOrder"
      v-model="riskDialogVisible"
      :order-id="riskOrder.id"
      :order-no="riskOrder.orderNo"
      @submitted="onRiskSubmitted"
    />
  </div>
</template>

<style scoped>
.orders-heading {
  flex-direction: row;
  align-items: center;
  gap: 8px;
}

.heading-actions .el-button {
  margin: 0;
}

.order-overview,
.first-booking {
  display: grid;
  gap: 18px;
  margin-bottom: 20px;
}

.with-pickup {
  grid-template-columns: minmax(0, 1.18fr) minmax(360px, 1fr);
}

.first-booking {
  grid-template-columns: minmax(0, 1.7fr) minmax(350px, 1fr);
}

.pickup-panel {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: clamp(20px, 2.1vw, 32px);
  border-radius: var(--et-radius);
  background: var(--et-sky);
  font-variant-numeric: tabular-nums;
}

.pickup-panel h2 {
  margin: 0 0 6px;
  font-size: 14px;
  font-weight: 550;
}

.pickup-panel strong {
  display: block;
  font-size: clamp(24px, 2.6vw, 38px);
  letter-spacing: -0.045em;
  line-height: 1.2;
}

.pickup-link {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 14px;
  margin-top: 15px;
  border: 0;
  border-radius: 999px;
  background: var(--et-ink);
  color: white;
  cursor: pointer;
  font-size: 13px;
  min-height: 36px;
}

.pickup-link:hover {
  background: var(--et-brand-700);
}

.pickup-panel img {
  width: 47%;
  height: auto;
  max-height: 160px;
  object-fit: contain;
}

.first-booking .pickup-panel h2 {
  font-size: clamp(22px, 2vw, 30px);
  font-weight: 720;
  letter-spacing: -0.035em;
}

.first-booking .pickup-panel p {
  margin-bottom: 24px;
  max-width: 19em;
}

.first-booking img {
  max-height: 260px;
  width: 50%;
}

.pickup-guide ol {
  display: grid;
  gap: 22px;
  margin: 22px 0 0;
  padding: 0;
  list-style: none;
}

.pickup-guide li {
  display: flex;
  gap: 14px;
}

.pickup-guide .el-icon {
  flex: none;
  width: 38px;
  height: 38px;
  font-size: 19px;
  border-radius: 50%;
  background: var(--et-brand-100);
}

.pickup-guide li:nth-child(2) .el-icon {
  background: var(--et-warning-soft);
}

.pickup-guide p {
  margin: 3px 0 0;
  font-size: 13px;
  color: var(--et-muted);
}

.order-overview .status-summary {
  margin: 0;
  align-items: center;
}

.status-summary dt {
  display: flex;
  align-items: center;
  gap: 6px;
}

.status-summary .el-icon {
  font-size: 16px;
}

.with-pickup .status-summary {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.with-pickup .status-summary div:nth-child(odd) {
  border: 0;
}

.attention dt {
  color: var(--et-warning);
}

.attention .el-icon {
  color: #cf5900;
}

@media (max-width: 840px) {
  .first-booking,
  .with-pickup {
    grid-template-columns: 1fr;
    gap: 12px;
    margin-bottom: 12px;
  }

  .with-pickup .status-summary {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }

  .with-pickup .status-summary div {
    padding: 0 4px;
    border: 0;
    text-align: center;
  }

  .with-pickup dt {
    flex-direction: column;
    gap: 4px;
    font-size: 11px;
  }

  .pickup-panel {
    padding: 18px;
  }

  .pickup-panel strong {
    font-size: 23px;
  }

  .pickup-panel h2,
  .pickup-panel p {
    font-size: 13px;
  }

  .first-booking .pickup-panel {
    gap: 2px;
  }

  .first-booking .pickup-panel p {
    margin-bottom: 16px;
  }

  .first-booking .pickup-panel h2 {
    font-size: 19px;
  }

  .first-booking img {
    width: 44%;
  }
}

@media (max-width: 580px) {
  .refresh-text,
  .heading-actions .el-button--primary {
    display: none;
  }

  .heading-actions .refresh {
    padding: 0;
    width: 38px;
  }

  .orders-heading .page-title {
    font-size: 21px;
  }
}

@media (max-width: 365px) {
  .pickup-panel strong {
    font-size: 19px;
    white-space: nowrap;
  }

  .pickup-panel img {
    width: 41%;
  }

  .with-pickup .status-summary {
    grid-template-columns: repeat(2, 1fr);
  }

  .with-pickup dt {
    flex-direction: row;
    justify-content: center;
  }
}

.created-banner {
  display: flex;
  align-items: center;
  gap: 13px;
  margin-bottom: 18px;
  padding: 14px 16px;
  border: 1px solid var(--et-success-line);
  border-radius: 14px;
  background: var(--et-success-soft);
}

.created-icon {
  display: grid;
  flex: 0 0 auto;
  width: 36px;
  height: 36px;
  place-items: center;
  border-radius: 11px;
  background: var(--et-success-tint);
  color: var(--et-success);
  font-size: 19px;
}

.created-banner strong {
  display: block;
  margin-bottom: 2px;
  color: var(--et-success);
  font-size: 13px;
}

.created-banner p {
  margin: 0;
  color: var(--et-muted);
  font-size: 12px;
}

.created-banner p b {
  color: var(--et-ink-soft);
}

.order-table-card {
  overflow: hidden;
}

.table-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px 16px;
  padding: 16px 20px;
  border-bottom: 1px solid var(--et-data-line);
}

.filter-tabs {
  position: relative;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  width: min(100%, 380px);
  padding: 4px;
  border-radius: 999px;
  box-shadow: var(--et-inset);
  background: var(--et-data-muted);
}

.filter-tabs::before {
  content: "";
  position: absolute;
  top: 4px;
  left: 4px;
  width: calc((100% - 8px) / 4);
  height: calc(100% - 8px);
  border: 1px solid var(--et-line);
  border-radius: 999px;
  box-shadow: var(--et-raised);
  background: var(--et-white);
  transform: translateX(calc(var(--active-filter) * 100%));
  transition: transform var(--et-motion-panel) var(--et-motion-ease);
  pointer-events: none;
}

.filter-tab {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  min-height: 32px;
  padding: 4px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--et-muted);
  cursor: pointer;
  font-size: 13px;
  font-weight: 500;
  white-space: nowrap;
  transition: color var(--et-motion-fast) var(--et-motion-ease);
}

.filter-tab span {
  min-width: 1ch;
  font-size: 11px;
  font-variant-numeric: tabular-nums;
}

.filter-tab:hover,
.filter-tab[aria-pressed="true"] {
  color: var(--et-brand-700);
}

.filter-tab[aria-pressed="true"] {
  font-weight: 650;
}

.search-tools {
  display: flex;
  flex: 1 1 260px;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  min-width: 0;
}

.order-search {
  width: min(100%, 244px);
  min-width: 0;
}

.reset-filters {
  padding: 4px 0;
  border: 0;
  background: transparent;
  color: var(--et-brand-700);
  cursor: pointer;
  font-size: 13px;
  white-space: nowrap;
}

.reset-filters:hover {
  text-decoration: underline;
}

.filter-result {
  color: var(--et-muted);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.order-table :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.order-table :deep(.el-table__cell:first-child .cell),
.order-table :deep(th.el-table__cell:first-child .cell) {
  padding-left: 20px;
}

.order-table :deep(.el-table__cell:last-child .cell),
.order-table :deep(th.el-table__cell:last-child .cell) {
  padding-right: 20px;
}

.order-table :deep(th.el-table__cell) {
  border-top: 1px solid var(--et-line-soft);
  border-bottom: 1px solid var(--et-line-soft);
}

.order-id-cell {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.order-no {
  align-self: flex-start;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--et-brand-700);
  cursor: pointer;
  font-size: 14px;
  font-weight: 700;
  text-align: left;
}

.order-no:hover {
  text-decoration: underline;
}

.order-sub {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
  color: var(--et-muted);
  font-size: 12px;
}

.dot {
  color: var(--et-muted);
}

.order-items {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.order-item-line {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
}

.item-name {
  color: var(--et-ink-soft);
  font-weight: 600;
}

.item-qty {
  color: var(--et-muted);
  font-size: 12px;
}

.risk-badge {
  padding: 1px 6px;
  font-size: 11px;
}

.phone-cell {
  color: var(--et-muted);
  font-size: 12px;
}

.status-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
  align-items: flex-start;
}

.status-sub {
  color: var(--et-muted);
  font-size: 12px;
}

.check-cell {
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.check-line {
  display: flex;
  align-items: center;
  gap: 5px;
  color: var(--et-warning);
  font-size: 12px;
  line-height: 1.3;
}

.check-line .el-icon {
  flex: 0 0 auto;
  font-size: 12px;
}

.check-line.done {
  color: var(--et-success);
}

.row-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.row-actions .el-button {
  margin-left: 0;
}

@media (max-width: 1128px) {
  .table-toolbar {
    padding: 12px;
  }

  .filter-tabs {
    width: 100%;
  }

  .search-tools {
    justify-content: flex-start;
  }

  .order-search :deep(.el-input__wrapper) {
    min-height: 40px;
  }

  .order-search {
    flex: 1;
    width: auto;
  }

  .order-table :deep(.el-table__header-wrapper),
  .order-table :deep(.el-table__body colgroup) {
    display: none;
  }

  .order-table :deep(.el-table__body),
  .order-table :deep(.el-table__body tbody),
  .order-table :deep(.el-table__row) {
    display: block;
    width: 100% !important;
  }

  .order-table :deep(.el-table__row) {
    display: grid;
    grid-template-columns: minmax(0, 1fr) auto;
    padding: 10px 0;
    border-top: 1px solid var(--et-line);
  }

  .order-table :deep(.el-table__row .el-table__cell .cell) {
    padding-inline: 16px;
  }

  .order-table :deep(.el-table__cell) {
    display: block;
    grid-column: 1 / -1;
    padding: 4px 0;
    border-bottom: 0;
  }

  .order-table :deep(.el-table__cell:nth-child(1) .cell) {
    padding-right: 0;
  }

  .order-table :deep(.el-table__cell:nth-child(4) .cell) {
    padding-left: 6px;
  }

  .order-table :deep(.el-table__cell:nth-child(1)) {
    grid-column: 1;
    grid-row: 1;
  }

  .order-table :deep(.el-table__cell:nth-child(4)) {
    grid-column: 2;
    grid-row: 1;
  }

  .order-table :deep(.el-table-fixed-column--right) {
    position: static !important;
  }

  .order-table :deep(.el-table-fixed-column--right::before) {
    display: none;
  }

  .order-table :deep(.el-table__empty-block) {
    width: 100% !important;
  }

  .order-id-cell .order-no {
    overflow-wrap: anywhere;
  }

  .order-sub {
    gap: 2px 6px;
  }

  .order-sub .dot {
    display: none;
  }

  .row-actions .el-button {
    min-height: 40px;
  }
}

@media (max-width: 360px) {
  .filter-tabs {
    border-radius: 18px;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .filter-tabs::before {
    width: calc((100% - 8px) / 2);
    height: calc((100% - 8px) / 2);
    transform: translate(calc(var(--active-column) * 100%), calc(var(--active-row) * 100%));
  }
}

@media (prefers-reduced-motion: reduce) {
  .filter-tabs::before,
  .filter-tab {
    transition: none;
  }
}

</style>
