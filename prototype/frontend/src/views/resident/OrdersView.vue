<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { orderApi } from '@/api'
import RiskAckDialog from '@/components/RiskAckDialog.vue'
import StatusChip from '@/components/StatusChip.vue'
import { useMetaStore } from '@/stores/meta'
import type { Order, OrderStatus } from '@/types'
import { isHighRiskOrder, RISK_LABELS } from '@/utils/format'
import type { RiskLevel } from '@/types'

const route = useRoute()
const router = useRouter()
const metaStore = useMetaStore()

const orders = ref<Order[]>([])
const loading = ref(false)
const filter = ref<'all' | 'active' | 'completed' | 'closed'>('all')
const riskDialogVisible = ref(false)
const riskOrder = ref<Order | null>(null)

const createdNo = computed(() =>
  typeof route.query.created === 'string' ? route.query.created : '',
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

const filterCounts = computed(() => ({
  all: orders.value.length,
  active: orders.value.filter((order) => ACTIVE_STATUSES.includes(order.status)).length,
  completed: orders.value.filter((order) => COMPLETED_STATUSES.includes(order.status)).length,
  closed: orders.value.filter((order) => CLOSED_STATUSES.includes(order.status)).length,
}))

const filteredOrders = computed(() => {
  if (filter.value === 'all') return orders.value
  if (filter.value === 'active') {
    return orders.value.filter((order) => ACTIVE_STATUSES.includes(order.status))
  }
  if (filter.value === 'completed') {
    return orders.value.filter((order) => COMPLETED_STATUSES.includes(order.status))
  }
  return orders.value.filter((order) => CLOSED_STATUSES.includes(order.status))
})

const ACTIVE_STATUSES: OrderStatus[] = [
  'Scheduled',
  'Assigned',
  'Collected',
  'AtStation',
  'Outbound',
  'Exception',
]
const COMPLETED_STATUSES: OrderStatus[] = ['ReceivedByRecycler', 'Certified']
const CLOSED_STATUSES: OrderStatus[] = ['Cancelled', 'Rejected']

function upsert(order: Order) {
  const index = orders.value.findIndex((item) => item.id === order.id)
  if (index >= 0) orders.value[index] = { ...orders.value[index], ...order }
  else orders.value.unshift(order)
}

async function loadOrders() {
  loading.value = true
  try {
    orders.value = await orderApi.list()
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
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
  try {
    await orderApi.issueCertificate(order.id)
    await router.push({ name: 'order-certificate', params: { id: order.id } })
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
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
  <div class="page-container fade-up">
    <div class="page-heading compact">
      <div>
        <span class="eyebrow">Resident · My Orders</span>
        <h1 class="page-title">我的回收订单</h1>
        <p class="page-subtitle">
          查看预约状态与监管链，完成居民交接确认、风险知情确认并导出回收凭证。
        </p>
      </div>
      <div class="heading-actions">
        <el-button class="btn-soft" @click="loadOrders">
          <el-icon><Refresh /></el-icon>
          刷新
        </el-button>
        <el-button type="primary" @click="router.push({ name: 'resident-create' })">
          <el-icon><Plus /></el-icon>
          新建预约
        </el-button>
      </div>
    </div>

    <div v-if="createdNo" class="created-banner">
      <div class="created-icon"><el-icon><CircleCheckFilled /></el-icon></div>
      <div>
        <strong>预约创建成功</strong>
        <p>
          订单 <b class="mono">{{ createdNo }}</b> 已进入 <b>Scheduled</b>，等待管理员派单。
        </p>
      </div>
      <el-tag type="success" effect="light">已写入 ORDER_SCHEDULED</el-tag>
    </div>

    <div class="stat-grid">
      <div class="stat-card">
        <span class="stat-icon blue"><el-icon><Tickets /></el-icon></span>
        <span class="stat-copy"><small>待派单</small><strong>{{ stats.scheduled }}</strong></span>
      </div>
      <div class="stat-card">
        <span class="stat-icon amber"><el-icon><Timer /></el-icon></span>
        <span class="stat-copy"><small>待现场交接</small><strong>{{ stats.handover }}</strong></span>
      </div>
      <div class="stat-card">
        <span class="stat-icon red"><el-icon><WarningFilled /></el-icon></span>
        <span class="stat-copy"><small>高风险待确认</small><strong>{{ stats.riskPending }}</strong></span>
      </div>
      <div class="stat-card">
        <span class="stat-icon green"><el-icon><DocumentChecked /></el-icon></span>
        <span class="stat-copy"><small>可导出凭证</small><strong>{{ stats.certificate }}</strong></span>
      </div>
    </div>

    <section class="surface flush order-table-card">
      <div class="table-toolbar">
        <div class="filter-tabs">
          <button
            v-for="item in [
              { key: 'all', label: '全部' },
              { key: 'active', label: '进行中' },
              { key: 'completed', label: '已完成' },
              { key: 'closed', label: '已关闭' },
            ]"
            :key="item.key"
            type="button"
            class="filter-tab"
            :class="{ active: filter === item.key }"
            @click="filter = item.key as typeof filter"
          >
            {{ item.label }}
            <span>{{ filterCounts[item.key as keyof typeof filterCounts] }}</span>
          </button>
        </div>
        <span class="table-note">手机号已脱敏 · 事件只追加 · 状态不可回退</span>
      </div>

      <el-table v-loading="loading" :data="filteredOrders" class="order-table">
        <template #empty>
          <div class="empty-state">
            <span class="empty-icon"><el-icon><Van /></el-icon></span>
            <h3>还没有回收预约</h3>
            <p>先创建一单，体验从预约到凭证的完整监管链。</p>
            <el-button type="primary" @click="router.push({ name: 'resident-create' })">
              新建第一单
            </el-button>
          </div>
        </template>

        <el-table-column label="订单 / 服务区" min-width="240">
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

        <el-table-column label="品类明细" min-width="260">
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

        <el-table-column label="联系电话" width="140">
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

        <el-table-column label="核验进度" width="196">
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

        <el-table-column label="操作" width="320" fixed="right">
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

    <p class="list-footnote">
      当前列表展示的是订单摘要；点击订单号进入 W4 详情页，可查看按时间升序排列的完整
      <b>Chain of Custody</b> 事件与风险确认摘要。
    </p>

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
.created-banner {
  display: flex;
  align-items: center;
  gap: 13px;
  margin-bottom: 18px;
  padding: 14px 16px;
  border: 1px solid #bfe6d8;
  border-radius: 14px;
  background: linear-gradient(135deg, #f7fffc, #eefbf7);
}

.created-icon {
  display: grid;
  width: 36px;
  height: 36px;
  place-items: center;
  border-radius: 11px;
  background: #d5f2e7;
  color: #168560;
  font-size: 19px;
}

.created-banner strong {
  display: block;
  margin-bottom: 2px;
  color: #135845;
  font-size: 13px;
}

.created-banner p {
  margin: 0;
  color: #6d8b84;
  font-size: 11px;
}

.created-banner p b {
  color: #2d5f54;
}

.created-banner .el-tag {
  margin-left: auto;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 18px;
}

.stat-card {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 14px 16px;
  border: 1px solid rgba(220, 232, 229, 0.8);
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.8);
  box-shadow: 0 7px 18px rgba(7, 61, 56, 0.035);
}

.stat-icon {
  display: grid;
  width: 34px;
  height: 34px;
  place-items: center;
  border-radius: 10px;
  font-size: 16px;
}

.stat-icon.blue {
  background: #eaf3ff;
  color: #3273c9;
}

.stat-icon.amber {
  background: #fff4e4;
  color: #c4770d;
}

.stat-icon.red {
  background: #fff0ee;
  color: #cb3d31;
}

.stat-icon.green {
  background: #e8f8f1;
  color: #1a8761;
}

.stat-copy {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.stat-copy small {
  color: #859b96;
  font-size: 10px;
}

.stat-copy strong {
  color: var(--et-green-950);
  font-size: 20px;
  font-weight: 760;
  line-height: 1;
}

.order-table-card {
  overflow: hidden;
}

.table-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 18px 20px 0;
}

.filter-tabs {
  display: flex;
  align-items: center;
  gap: 4px;
}

.filter-tab {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 7px 11px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: #829793;
  cursor: pointer;
  font-size: 12px;
  font-weight: 650;
  white-space: nowrap;
}

.filter-tab span {
  display: inline-grid;
  min-width: 17px;
  height: 17px;
  place-items: center;
  border-radius: 999px;
  background: #f0f5f4;
  color: #9aada9;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 9px;
}

.filter-tab:hover {
  color: var(--et-green-700);
  background: #f3faf8;
}

.filter-tab.active {
  background: #eaf7f4;
  color: var(--et-green-700);
}

.filter-tab.active span {
  background: #d5efea;
  color: #0f766e;
}

.table-note {
  color: #a2b4b0;
  font-size: 10px;
}

.order-table {
  margin-top: 10px;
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
  color: var(--et-green-700);
  cursor: pointer;
  font-size: 12px;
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
  color: #839a95;
  font-size: 10px;
}

.dot {
  color: #c3d1ce;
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
  font-size: 11px;
}

.item-name {
  color: #31524c;
  font-weight: 600;
}

.item-qty {
  color: #9aada9;
  font-size: 10px;
}

.risk-badge {
  padding: 1px 6px;
  font-size: 9px;
}

.phone-cell {
  color: #58736d;
  font-size: 11px;
}

.status-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
  align-items: flex-start;
}

.status-sub {
  color: #97aaa6;
  font-size: 10px;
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
  color: #b17338;
  font-size: 10px;
  line-height: 1.3;
}

.check-line .el-icon {
  flex: 0 0 auto;
  font-size: 12px;
}

.check-line.done {
  color: #19805d;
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

.list-footnote {
  margin: 14px 2px 0;
  color: #98aaa7;
  font-size: 10px;
  line-height: 1.6;
}

.list-footnote b {
  color: #65827c;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 9px;
}
</style>
