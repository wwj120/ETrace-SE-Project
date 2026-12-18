<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { orderApi, userApi } from '@/api'
import StatusChip from '@/components/StatusChip.vue'
import type { CollectorOption, Order } from '@/types'
import { formatDateTime } from '@/utils/format'

const orders = ref<Order[]>([])
const collectors = ref<CollectorOption[]>([])
const selections = reactive<Record<string, string>>({})
const loading = ref(false)
const assigningId = ref('')

const stats = computed(() => ({
  waiting: orders.value.length,
  collectors: collectors.value.length,
  highRisk: orders.value.filter((order) =>
    order.items.some((item) => item.riskLevel === 'HIGH'),
  ).length,
}))

async function loadData() {
  loading.value = true
  try {
    const [scheduled, collectorList] = await Promise.all([
      orderApi.list({ status: 'Scheduled' }),
      userApi.collectors(),
    ])
    orders.value = scheduled
    collectors.value = collectorList
    for (const order of scheduled) {
      if (!selections[order.id]) {
        selections[order.id] = collectorList[0]?.id ?? ''
      }
    }
  } catch {
    orders.value = []
  } finally {
    loading.value = false
  }
}

async function assign(order: Order) {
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

function containsHighRisk(order: Order) {
  return order.items.some((item) => item.riskLevel === 'HIGH')
}

onMounted(() => {
  loadData().catch(() => undefined)
})
</script>

<template>
  <div class="page-container fade-up">
    <div class="page-heading compact">
      <div>
        <span class="eyebrow">Admin · Dispatch</span>
        <h1 class="page-title">派单面板</h1>
        <p class="page-subtitle">
          对 Scheduled 订单选择回收员派单。派单成功后订单进入 Assigned，并追加 ORDER_ASSIGNED 事件。
        </p>
      </div>
      <div class="heading-actions">
        <el-button class="btn-soft" @click="loadData">
          <el-icon><Refresh /></el-icon>
          刷新
        </el-button>
      </div>
    </div>

    <div class="dispatch-stats">
      <div class="dispatch-stat">
        <span class="dispatch-stat-icon blue"><el-icon><Tickets /></el-icon></span>
        <div><small>待派单订单</small><strong>{{ stats.waiting }}</strong></div>
      </div>
      <div class="dispatch-stat">
        <span class="dispatch-stat-icon green"><el-icon><Van /></el-icon></span>
        <div><small>可用回收员</small><strong>{{ stats.collectors }}</strong></div>
      </div>
      <div class="dispatch-stat">
        <span class="dispatch-stat-icon amber"><el-icon><WarningFilled /></el-icon></span>
        <div><small>待派单中的高风险订单</small><strong>{{ stats.highRisk }}</strong></div>
      </div>
    </div>

    <section class="surface flush dispatch-card">
      <div class="table-toolbar">
        <div>
          <span class="section-kicker">Waiting for Assignment</span>
          <h2 class="section-title">Scheduled 订单</h2>
        </div>
        <span class="table-note">
          <el-icon><Lock /></el-icon>
          仅 ADMIN 可调用 POST /api/orders/{id}/assign
        </span>
      </div>

      <el-table v-loading="loading" :data="orders">
        <template #empty>
          <div class="empty-state">
            <span class="empty-icon"><el-icon><Promotion /></el-icon></span>
            <h3>暂无待派单订单</h3>
            <p>居民新建预约并进入 Scheduled 后，订单会出现在这里。</p>
          </div>
        </template>

        <el-table-column label="订单" min-width="220">
          <template #default="{ row }">
            <div class="dispatch-order">
              <span class="dispatch-order-no mono">{{ row.orderNo }}</span>
              <span class="dispatch-order-sub">{{ row.zoneName }} · {{ row.slotDate }} {{ row.slotCode }}</span>
              <span class="dispatch-order-sub">{{ row.residentName }} · {{ row.phone }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="品类明细" min-width="230">
          <template #default="{ row }">
            <div class="dispatch-items">
              <span v-for="item in row.items" :key="item.id">{{ item.categoryName }} ×{{ item.quantity }}</span>
              <span v-if="containsHighRisk(row)" class="risk-badge high">
                <el-icon><WarningFilled /></el-icon>含高风险
              </span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="100">
          <template #default="{ row }"><StatusChip :status="row.status" /></template>
        </el-table-column>

        <el-table-column label="创建时间" width="148">
          <template #default="{ row }">
            <span class="dispatch-time mono">{{ formatDateTime(row.createdAt) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="指派回收员" min-width="240">
          <template #default="{ row }">
            <el-select
              v-model="selections[row.id]"
              placeholder="选择回收员"
              size="default"
              data-testid="collector-select"
            >
              <el-option
                v-for="collector in collectors"
                :key="collector.id"
                :label="`${collector.displayName}（${collector.username}）`"
                :value="collector.id"
              />
            </el-select>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button
              type="primary"
              :loading="assigningId === row.id"
              data-testid="assign-button"
              @click="assign(row)"
            >
              <el-icon><Promotion /></el-icon>
              派单
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <div class="dispatch-note">
      <div class="note-icon"><el-icon><User /></el-icon></div>
      <div>
        <strong>当前回收员列表来自演示后端</strong>
        <p>
          核心接口契约没有列出用户列表接口，本原型通过 <b>GET /api/users?role=COLLECTOR</b> 补齐管理员派单所需的下拉数据；若真实后端暂未提供，前端回退到预置账号。
        </p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.dispatch-stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 13px;
  margin-bottom: 16px;
}

.dispatch-stat {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 13px 15px;
  border: 1px solid rgba(220, 232, 229, 0.8);
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.76);
}

.dispatch-stat-icon {
  display: grid;
  width: 33px;
  height: 33px;
  place-items: center;
  border-radius: 10px;
  font-size: 16px;
}

.dispatch-stat-icon.blue {
  background: #eaf3ff;
  color: #3273c9;
}

.dispatch-stat-icon.green {
  background: #e8f8f1;
  color: #1a8761;
}

.dispatch-stat-icon.amber {
  background: #fff4e4;
  color: #c4770d;
}

.dispatch-stat div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.dispatch-stat small {
  color: #859b96;
  font-size: 10px;
}

.dispatch-stat strong {
  color: var(--et-green-950);
  font-size: 19px;
  line-height: 1;
}

.dispatch-card {
  overflow: hidden;
}

.table-toolbar {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
  padding: 18px 20px 0;
}

.table-toolbar .section-title {
  margin-bottom: 0;
}

.table-note {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: #9aaDA9;
  font-size: 10px;
}

.table-note .el-icon {
  color: #85b6ad;
}

.dispatch-card :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.dispatch-card :deep(.el-table__cell:first-child .cell),
.dispatch-card :deep(th.el-table__cell:first-child .cell) {
  padding-left: 20px;
}

.dispatch-card :deep(.el-table__cell:last-child .cell),
.dispatch-card :deep(th.el-table__cell:last-child .cell) {
  padding-right: 20px;
}

.dispatch-card :deep(th.el-table__cell) {
  border-top: 1px solid var(--et-line-soft);
}

.dispatch-order {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.dispatch-order-no {
  color: #0f6058;
  font-size: 12px;
  font-weight: 700;
}

.dispatch-order-sub {
  color: #8fa39f;
  font-size: 10px;
}

.dispatch-items {
  display: flex;
  flex-wrap: wrap;
  gap: 5px 9px;
  color: #54726b;
  font-size: 10px;
}

.dispatch-items > span:not(.risk-badge) {
  display: inline-flex;
  align-items: center;
}

.dispatch-items .risk-badge {
  gap: 3px;
  padding: 1px 6px;
  font-size: 8px;
}

.dispatch-time {
  color: #7b938e;
  font-size: 10px;
}

.dispatch-note {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-top: 16px;
  padding: 14px 16px;
  border: 1px solid #e4edeb;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.65);
}

.note-icon {
  display: grid;
  flex: 0 0 auto;
  width: 30px;
  height: 30px;
  place-items: center;
  border-radius: 9px;
  background: #eef8f5;
  color: #4e8279;
  font-size: 15px;
}

.dispatch-note strong {
  display: block;
  margin-bottom: 3px;
  color: #4f6f68;
  font-size: 11px;
}

.dispatch-note p {
  margin: 0;
  color: #94a7a3;
  font-size: 10px;
  line-height: 1.6;
}

.dispatch-note p b {
  color: #64847d;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 9px;
}
</style>
