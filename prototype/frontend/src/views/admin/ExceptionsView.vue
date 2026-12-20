<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElTable, ElTableColumn as TableColumn } from 'element-plus'
import 'element-plus/es/components/table/style/css'
import { orderApi, userApi } from '@/api'
import StatusChip from '@/components/StatusChip.vue'
import type { CollectorOption, Order } from '@/types'
import { formatDateTime, isHighRiskOrder, RISK_LABELS } from '@/utils/format'

type DialogAction = 'SUSPEND' | 'RESUME' | 'CANCEL'

const ElTableColumn = TableColumn<Order>
const suspendable = ref<Order[]>([])
const exceptions = ref<Order[]>([])
const collectors = ref<CollectorOption[]>([])
const loading = ref(false)
const submitting = ref(false)
const dialogVisible = ref(false)
const dialogAction = ref<DialogAction>('SUSPEND')
const dialogTarget = ref<Order | null>(null)
const dialogNote = ref('')
const dialogCollectorId = ref('')

const dialogTitle = computed(() => {
  if (dialogAction.value === 'SUSPEND') return '挂起为异常'
  if (dialogAction.value === 'RESUME') return '恢复派单'
  return '终止异常订单'
})

const stats = computed(() => ({
  suspendable: suspendable.value.length,
  exceptions: exceptions.value.length,
  highRisk: exceptions.value.filter((order) => isHighRiskOrder(order.items)).length,
}))

async function loadData() {
  loading.value = true
  try {
    const [active, exceptionOrders, collectorList] = await Promise.all([
      orderApi.list({ status: 'Scheduled,Assigned,Collected,AtStation,Outbound' }),
      orderApi.list({ status: 'Exception' }),
      userApi.collectors(),
    ])
    suspendable.value = active
    exceptions.value = exceptionOrders
    collectors.value = collectorList
  } catch {
    suspendable.value = []
    exceptions.value = []
  } finally {
    loading.value = false
  }
}

function openDialog(order: Order, action: DialogAction) {
  dialogTarget.value = order
  dialogAction.value = action
  dialogNote.value = ''
  const currentCollector = order.assignment?.collectorId
  dialogCollectorId.value =
    currentCollector && collectors.value.some((item) => item.id === currentCollector)
      ? currentCollector
      : collectors.value[0]?.id ?? ''
  dialogVisible.value = true
}

async function submitDialog() {
  if (!dialogTarget.value) return
  if (dialogAction.value === 'SUSPEND' && !dialogNote.value.trim()) {
    ElMessage.warning('挂起异常必须填写原因备注')
    return
  }
  if (dialogAction.value === 'RESUME' && !dialogCollectorId.value) {
    ElMessage.warning('恢复派单必须指定回收员')
    return
  }
  submitting.value = true
  try {
    if (dialogAction.value === 'SUSPEND') {
      await orderApi.markException(dialogTarget.value.id, dialogNote.value.trim())
      ElMessage.success('订单已挂起为异常')
    } else if (dialogAction.value === 'RESUME') {
      await orderApi.resolveException(dialogTarget.value.id, {
        action: 'RESUME',
        collectorId: dialogCollectorId.value,
        note: dialogNote.value.trim() || '管理员恢复履约',
      })
      ElMessage.success('异常订单已恢复为 Assigned')
    } else {
      await orderApi.resolveException(dialogTarget.value.id, {
        action: 'CANCEL',
        note: dialogNote.value.trim() || '管理员终止异常订单，释放时段容量',
      })
      ElMessage.success('异常订单已终止为 Cancelled，容量已释放')
    }
    dialogVisible.value = false
    await loadData()
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  } finally {
    submitting.value = false
  }
}

function collectorName(order: Order) {
  return order.assignment?.collectorName ?? '未指派'
}

function exceptionItems(order: Order) {
  return order.items
    .map((item) => `${item.categoryName} [${RISK_LABELS[item.riskLevel]}]`)
    .join('、')
}

onMounted(() => {
  loadData().catch(() => undefined)
})
</script>

<template>
  <div class="page-container">
    <div class="page-heading compact">
      <div>
        <h1 class="page-title">异常处置</h1>
        <p class="page-subtitle">
          暂停需要人工处理的订单。恢复履约时可以重新选择回收员。
        </p>
      </div>
      <div class="heading-actions">
        <el-button class="btn-soft" @click="loadData">
          <el-icon><Refresh /></el-icon>
          刷新
        </el-button>
      </div>
    </div>

    <dl class="status-summary" aria-label="异常订单概况">
      <div><dt>可挂起订单</dt><dd>{{ stats.suspendable }}</dd></div>
      <div><dt>当前异常订单</dt><dd>{{ stats.exceptions }}</dd></div>
      <div><dt>异常中的高风险订单</dt><dd>{{ stats.highRisk }}</dd></div>
    </dl>

    <div class="exception-grid">
      <section class="surface flush exception-card">
        <div class="card-head">
          <div>
            <h2 class="section-title">可挂起订单 <span class="count-pill">{{ suspendable.length }}</span></h2>
          </div>
        </div>

        <el-table v-loading="loading" :data="suspendable">
          <template #empty>
            <div class="empty-state compact-empty">
              <span class="empty-icon"><el-icon><WarnTriangleFilled /></el-icon></span>
              <h3>暂无可挂起订单</h3>
              <p>订单进入履约主路径后，可在此挂起为异常。</p>
            </div>
          </template>
          <el-table-column label="订单" min-width="180">
            <template #default="{ row }">
              <div class="exception-order">
                <span class="mono order-no">{{ row.orderNo }}</span>
                <small>{{ row.residentName }} · {{ row.zoneName }}</small>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }"><StatusChip :status="row.status" /></template>
          </el-table-column>
          <el-table-column label="回收员" width="100">
            <template #default="{ row }"><span class="muted-text">{{ collectorName(row) }}</span></template>
          </el-table-column>
          <el-table-column label="操作" width="110">
            <template #default="{ row }">
              <el-button class="btn-danger-soft" size="small" @click="openDialog(row, 'SUSPEND')">
                挂起异常
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>

      <section class="surface flush exception-card">
        <div class="card-head">
          <div>
            <h2 class="section-title">异常订单 <span class="count-pill">{{ exceptions.length }}</span></h2>
          </div>
        </div>

        <el-table v-loading="loading" :data="exceptions">
          <template #empty>
            <div class="empty-state compact-empty">
              <span class="empty-icon"><el-icon><CircleCheck /></el-icon></span>
              <h3>没有异常订单</h3>
              <p>异常队列为空，履约链路运行正常。</p>
            </div>
          </template>
          <el-table-column label="订单" min-width="170">
            <template #default="{ row }">
              <div class="exception-order">
                <span class="mono order-no">{{ row.orderNo }}</span>
                <small>{{ exceptionItems(row) }}</small>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="当前回收员" width="120">
            <template #default="{ row }">
              <span class="muted-text">{{ collectorName(row) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="异常时间" width="140">
            <template #default="{ row }">
              <span class="mono time-text">{{ formatDateTime(row.updatedAt) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="190">
            <template #default="{ row }">
              <div class="exception-actions">
                <el-button type="primary" size="small" @click="openDialog(row, 'RESUME')">
                  恢复派单
                </el-button>
                <el-button class="btn-danger-soft" size="small" @click="openDialog(row, 'CANCEL')">
                  终止
                </el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </section>
    </div>

    <div class="br12-note">
      <el-icon><InfoFilled /></el-icon>
      <p>
        BR-12：<b>Exception → Assigned</b> 写入事件 <b>EXCEPTION_RESOLVED</b>；<b>Exception → Cancelled</b>
        写入事件 <b>CANCELLED</b> 并释放时段容量。两个出口只能由 ADMIN 操作。
      </p>
    </div>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="520px" align-center append-to-body>
      <div class="dialog-order">
        <div>
          <span>目标订单</span>
          <strong class="mono">{{ dialogTarget?.orderNo }}</strong>
        </div>
        <StatusChip v-if="dialogTarget" :status="dialogTarget.status" />
      </div>
      <div v-if="dialogAction === 'RESUME'" class="dialog-field">
        <label>重新指派回收员 <span>*</span></label>
        <el-select v-model="dialogCollectorId" size="large" placeholder="选择回收员" class="full-width">
          <el-option
            v-for="collector in collectors"
            :key="collector.id"
            :label="`${collector.displayName}（${collector.username}）`"
            :value="collector.id"
          />
        </el-select>
      </div>
      <div class="dialog-field">
        <label>
          {{ dialogAction === 'SUSPEND' ? '异常原因备注' : '处理备注' }}
          <span v-if="dialogAction === 'SUSPEND'">*</span>
        </label>
        <el-input
          v-model="dialogNote"
          type="textarea"
          :rows="3"
          maxlength="200"
          show-word-limit
          :placeholder="
            dialogAction === 'SUSPEND'
              ? '例如：居民联系不上，需人工核实'
              : dialogAction === 'RESUME'
                ? '可选：恢复原因或补充说明'
                : '可选：终止原因'
          "
        />
      </div>
      <div v-if="dialogAction === 'CANCEL'" class="cancel-warning">
        <el-icon><WarningFilled /></el-icon>
        终止会释放时段容量，且订单进入终态 <b>Cancelled</b>，不可恢复。
      </div>
      <template #footer>
        <el-button :disabled="submitting" @click="dialogVisible = false">取消</el-button>
        <el-button
          :type="dialogAction === 'CANCEL' ? 'danger' : 'primary'"
          :loading="submitting"
          @click="submitDialog"
        >
          {{ dialogAction === 'SUSPEND' ? '确认挂起' : dialogAction === 'RESUME' ? '确认恢复' : '确认终止' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.exception-grid {
  display: grid;
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.1fr);
  gap: 18px;
  align-items: start;
}

.exception-card {
  overflow: hidden;
}

.card-head {
  padding: 18px 20px 12px;
}

.card-head .section-title {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 4px;
}

.count-pill {
  display: inline-grid;
  min-width: 20px;
  height: 20px;
  place-items: center;
  border-radius: 999px;
  background: var(--et-brand-50);
  color: var(--et-brand-700);
  font-family: var(--et-font-mono);
  font-size: 10px;
}

.card-head .section-note {
  margin: 0;
  font-size: 10px;
}

.exception-card :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.exception-card :deep(th.el-table__cell) {
  border-top: 1px solid var(--et-line-soft);
}

.exception-order {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.exception-order .order-no {
  color: var(--et-brand-700);
  font-size: 11px;
  font-weight: 700;
}

.exception-order small {
  overflow: hidden;
  color: var(--et-muted);
  font-size: 9px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.muted-text {
  color: var(--et-muted);
  font-size: 10px;
}

.time-text {
  color: var(--et-muted);
  font-size: 9px;
}

.exception-actions {
  display: flex;
  align-items: center;
  gap: 5px;
}

.exception-actions .el-button {
  margin-left: 0;
}

.compact-empty {
  padding: 30px 12px;
}

.br12-note {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin-top: 16px;
  padding: 12px 14px;
  border: 1px solid var(--et-line-soft);
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.6);
  color: var(--et-muted);
  font-size: 10px;
  line-height: 1.65;
}

.br12-note .el-icon {
  flex: 0 0 auto;
  margin-top: 2px;
  color: var(--et-muted);
}

.br12-note p {
  margin: 0;
}

.br12-note b {
  color: var(--et-muted);
  font-family: var(--et-font-mono);
  font-size: 9px;
}

.dialog-order {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 15px;
  padding: 11px 12px;
  border-radius: 10px;
  background: var(--et-surface-muted);
}

.dialog-order > div {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.dialog-order span {
  color: var(--et-muted);
  font-size: 9px;
}

.dialog-order strong {
  color: var(--et-ink-soft);
  font-size: 12px;
}

.dialog-field {
  margin-bottom: 14px;
}

.dialog-field label {
  display: block;
  margin-bottom: 6px;
  color: var(--et-ink-soft);
  font-size: 12px;
  font-weight: 650;
}

.dialog-field label span {
  color: var(--et-red);
}

.full-width {
  width: 100%;
}

.cancel-warning {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  padding: 10px 11px;
  border: 1px solid #f3d0cb;
  border-radius: 9px;
  background: #fff8f7;
  color: #a14439;
  font-size: 10px;
  line-height: 1.55;
}

.cancel-warning .el-icon {
  flex: 0 0 auto;
  margin-top: 2px;
}

.cancel-warning b {
  font-family: var(--et-font-mono);
  font-size: 9px;
}

@media (max-width: 1280px) {
  .exception-grid {
    grid-template-columns: 1fr;
  }
}
</style>
