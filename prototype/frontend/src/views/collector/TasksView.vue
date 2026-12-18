<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { orderApi } from '@/api'
import StatusChip from '@/components/StatusChip.vue'
import type { Order } from '@/types'
import {
  formatDateTime,
  isHighRiskOrder,
  REJECT_REASON_LABELS,
  RISK_LABELS,
} from '@/utils/format'

const router = useRouter()

const orders = ref<Order[]>([])
const loading = ref(false)
const collectingId = ref('')
const rejectDialogVisible = ref(false)
const rejectTarget = ref<Order | null>(null)
const rejectReason = ref('')
const rejectNote = ref('')
const rejectSubmitting = ref(false)
const successResult = ref<Order | null>(null)
const successKind = ref<'collect' | 'reject'>('collect')

const stats = computed(() => ({
  unconfirmed: orders.value.filter((order) => !order.residentConfirmedAt).length,
  highPending: orders.value.filter(
    (order) => isHighRiskOrder(order.items) && !order.riskAck,
  ).length,
  ready: orders.value.filter(
    (order) =>
      order.residentConfirmedAt &&
      (!isHighRiskOrder(order.items) ||
        (order.residentConfirmedAt && order.riskAck)),
  ).length,
}))

async function loadTasks() {
  loading.value = true
  try {
    orders.value = await orderApi.list({ status: 'Assigned' })
  } catch {
    orders.value = []
  } finally {
    loading.value = false
  }
}

async function collect(order: Order) {
  collectingId.value = order.id
  try {
    const updated = await orderApi.collect(order.id, '回收员完成现场核验并揽收')
    orders.value = orders.value.filter((item) => item.id !== order.id)
    successResult.value = updated
    successKind.value = 'collect'
    ElMessage.success(`订单 ${order.orderNo} 已揽收，状态进入 Collected`)
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示；订单保持 Assigned
  } finally {
    collectingId.value = ''
  }
}

function openReject(order: Order) {
  rejectTarget.value = order
  rejectReason.value = ''
  rejectNote.value = ''
  rejectDialogVisible.value = true
}

async function submitReject() {
  if (!rejectTarget.value) return
  if (!rejectReason.value) {
    ElMessage.warning('请选择拒收原因码')
    return
  }
  rejectSubmitting.value = true
  try {
    const updated = await orderApi.reject(
      rejectTarget.value.id,
      rejectReason.value,
      rejectNote.value.trim(),
    )
    orders.value = orders.value.filter((item) => item.id !== updated.id)
    successResult.value = updated
    successKind.value = 'reject'
    rejectDialogVisible.value = false
    ElMessage.success('订单已拒收，状态进入 Rejected')
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  } finally {
    rejectSubmitting.value = false
  }
}

function isHigh(order: Order) {
  return isHighRiskOrder(order.items)
}

function gateText(order: Order) {
  if (!isHigh(order)) return '无需确认'
  return order.riskAck ? '已完成' : '未完成'
}

onMounted(() => {
  loadTasks().catch(() => undefined)
})
</script>

<template>
  <div class="page-container fade-up">
    <div class="page-heading compact">
      <div>
        <span class="eyebrow">Collector · Today</span>
        <h1 class="page-title">今日任务核验</h1>
        <p class="page-subtitle">
          现场核验居民交接确认与高风险知情确认。<b>揽收完成按钮始终可点击</b>，由后端 OrderFSM + RiskGate 做最终校验。
        </p>
      </div>
      <div class="heading-actions">
        <el-button class="btn-soft" @click="loadTasks">
          <el-icon><Refresh /></el-icon>
          刷新任务
        </el-button>
      </div>
    </div>

    <div v-if="successResult" class="success-panel" :class="successKind">
      <div class="success-icon">
        <el-icon><CircleCheckFilled v-if="successKind === 'collect'" /><CircleCloseFilled v-else /></el-icon>
      </div>
      <div class="success-copy">
        <strong>{{ successKind === 'collect' ? '揽收成功' : '已拒收订单' }}</strong>
        <p>
          订单 <b class="mono">{{ successResult.orderNo }}</b>
          {{
            successKind === 'collect'
              ? '状态已迁移至 Collected，并追加 COLLECTED 事件。'
              : '状态已迁移至 Rejected，并追加 REJECTED 事件。'
          }}
        </p>
      </div>
      <StatusChip :status="successResult.status" />
    </div>

    <div class="task-stats">
      <div class="task-stat">
        <span class="task-stat-icon blue"><el-icon><Tickets /></el-icon></span>
        <div><small>待揽收任务</small><strong>{{ orders.length }}</strong></div>
      </div>
      <div class="task-stat">
        <span class="task-stat-icon amber"><el-icon><Timer /></el-icon></span>
        <div><small>等待居民交接确认</small><strong>{{ stats.unconfirmed }}</strong></div>
      </div>
      <div class="task-stat">
        <span class="task-stat-icon red"><el-icon><WarningFilled /></el-icon></span>
        <div><small>高风险待确认</small><strong>{{ stats.highPending }}</strong></div>
      </div>
      <div class="task-stat">
        <span class="task-stat-icon green"><el-icon><CircleCheckFilled /></el-icon></span>
        <div><small>门禁条件已满足</small><strong>{{ stats.ready }}</strong></div>
      </div>
    </div>

    <div v-loading="loading" class="task-area">
      <div v-if="orders.length === 0 && !loading" class="surface empty-state">
        <span class="empty-icon"><el-icon><Van /></el-icon></span>
        <h3>暂无待揽收任务</h3>
        <p>当管理员派单到当前回收员账号后，Assigned 订单会出现在这里。</p>
      </div>

      <article v-for="order in orders" :key="order.id" class="surface task-card">
        <div class="task-card-head">
          <div class="task-identity">
            <span class="task-index">TASK</span>
            <button type="button" class="task-order-no mono" @click="router.push({ name: 'order-detail', params: { id: order.id } })">
              {{ order.orderNo }}
            </button>
            <StatusChip :status="order.status" />
          </div>
          <div class="task-meta">
            <span><el-icon><Location /></el-icon>{{ order.zoneName }}</span>
            <span><el-icon><Clock /></el-icon>{{ order.slotDate }} {{ order.slotCode }}</span>
            <span><el-icon><User /></el-icon>{{ order.residentName }}</span>
          </div>
        </div>

        <div class="task-body">
          <div class="task-detail">
            <div class="task-address">
              <span class="detail-label">上门地址</span>
              <strong>{{ order.addressText }}</strong>
            </div>
            <div class="task-contact">
              <span class="detail-label">联系电话（脱敏）</span>
              <strong class="mono">{{ order.phone }}</strong>
            </div>
            <div class="task-items">
              <span class="detail-label">回收品类</span>
              <div class="task-items-list">
                <span v-for="item in order.items" :key="item.id" class="task-item">
                  {{ item.categoryName }}
                  <span class="risk-badge" :class="item.riskLevel.toLowerCase()">
                    {{ RISK_LABELS[item.riskLevel] }}
                  </span>
                  <b class="mono">×{{ item.quantity }}</b>
                </span>
              </div>
            </div>
          </div>

          <div class="verify-panel">
            <div class="verify-tile" :class="order.residentConfirmedAt ? 'ok' : 'pending'">
              <span class="verify-icon">
                <el-icon><Finished /></el-icon>
              </span>
              <span class="verify-copy">
                <small>居民交接确认</small>
                <strong>{{ order.residentConfirmedAt ? '已确认' : '未确认' }}</strong>
              </span>
              <span class="verify-state">{{ order.residentConfirmedAt ? 'OK' : 'WAIT' }}</span>
            </div>
            <div
              class="verify-tile"
              :class="!isHigh(order) ? 'none' : order.riskAck ? 'ok' : 'pending'"
            >
              <span class="verify-icon">
                <el-icon><WarningFilled /></el-icon>
              </span>
              <span class="verify-copy">
                <small>高风险确认</small>
                <strong>{{ gateText(order) }}</strong>
              </span>
              <span class="verify-state">
                {{ !isHigh(order) ? 'LOW' : order.riskAck ? 'OK' : 'GATE' }}
              </span>
            </div>
            <div class="verify-note">
              <el-icon><InfoFilled /></el-icon>
              <span>
                {{ isHigh(order) && !order.riskAck
                  ? '后端 RiskGate 将在揽收迁移前校验；前端不会禁用按钮。'
                  : '条件满足后，后端仍会按 OrderFSM 迁移表再次校验。' }}
              </span>
            </div>
          </div>
        </div>

        <div class="task-card-foot">
          <div class="task-time">
            <span>派单时间</span>
            <strong class="mono">{{ formatDateTime(order.assignment?.assignedAt) }}</strong>
          </div>
          <div class="task-actions">
            <el-button class="btn-soft" @click="router.push({ name: 'order-detail', params: { id: order.id } })">
              <el-icon><View /></el-icon>
              查看详情
            </el-button>
            <el-button class="btn-danger-soft" data-testid="reject-button" @click="openReject(order)">
              <el-icon><CircleClose /></el-icon>
              拒收
            </el-button>
            <el-button
              type="primary"
              :loading="collectingId === order.id"
              data-testid="collect-button"
              @click="collect(order)"
            >
              <el-icon><Van /></el-icon>
              揽收完成
            </el-button>
          </div>
        </div>
      </article>
    </div>

    <el-dialog v-model="rejectDialogVisible" title="拒收订单" width="520px" align-center append-to-body>
      <div class="reject-target">
        <span class="detail-label">订单号</span>
        <strong class="mono">{{ rejectTarget?.orderNo }}</strong>
      </div>
      <div class="reject-field">
        <label>拒收原因码 <span>*</span></label>
        <el-select v-model="rejectReason" size="large" placeholder="请选择原因码" data-testid="reject-reason">
          <el-option
            v-for="(label, code) in REJECT_REASON_LABELS"
            :key="code"
            :label="`${code} · ${label}`"
            :value="code"
          />
        </el-select>
      </div>
      <div class="reject-field">
        <label>补充备注</label>
        <el-input
          v-model="rejectNote"
          type="textarea"
          :rows="3"
          maxlength="200"
          show-word-limit
          placeholder="例如：现场实际品类与预约不符"
        />
      </div>
      <template #footer>
        <el-button :disabled="rejectSubmitting" @click="rejectDialogVisible = false">取消</el-button>
        <el-button type="danger" :loading="rejectSubmitting" data-testid="reject-submit" @click="submitReject">
          确认拒收
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-heading .page-subtitle b {
  color: #516f69;
}

.success-panel {
  display: flex;
  align-items: center;
  gap: 13px;
  margin-bottom: 16px;
  padding: 14px 16px;
  border: 1px solid #bfe6d8;
  border-radius: 14px;
  background: linear-gradient(135deg, #f7fffc, #eefbf7);
}

.success-panel.reject {
  border-color: #f3d2cc;
  background: #fff9f8;
}

.success-icon {
  display: grid;
  width: 38px;
  height: 38px;
  place-items: center;
  border-radius: 11px;
  background: #d5f2e7;
  color: #19865f;
  font-size: 20px;
}

.success-panel.reject .success-icon {
  background: #fee9e6;
  color: #bd3a2e;
}

.success-copy {
  flex: 1;
}

.success-copy strong {
  display: block;
  margin-bottom: 2px;
  color: #145a47;
  font-size: 13px;
}

.success-panel.reject .success-copy strong {
  color: #8d2d23;
}

.success-copy p {
  margin: 0;
  color: #708d86;
  font-size: 11px;
}

.success-copy p b {
  color: #365f56;
}

.task-stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 13px;
  margin-bottom: 16px;
}

.task-stat {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 13px 15px;
  border: 1px solid rgba(220, 232, 229, 0.8);
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.75);
}

.task-stat-icon {
  display: grid;
  width: 33px;
  height: 33px;
  place-items: center;
  border-radius: 10px;
  font-size: 16px;
}

.task-stat-icon.blue {
  background: #eaf3ff;
  color: #3273c9;
}

.task-stat-icon.amber {
  background: #fff4e4;
  color: #c4770d;
}

.task-stat-icon.red {
  background: #fff0ee;
  color: #cb3d31;
}

.task-stat-icon.green {
  background: #e8f8f1;
  color: #1a8761;
}

.task-stat div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.task-stat small {
  color: #859b96;
  font-size: 10px;
}

.task-stat strong {
  color: var(--et-green-950);
  font-size: 19px;
  line-height: 1;
}

.task-area {
  display: flex;
  flex-direction: column;
  gap: 15px;
  min-height: 180px;
}

.task-card {
  overflow: hidden;
  padding: 18px 20px 16px;
}

.task-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--et-line-soft);
}

.task-identity {
  display: flex;
  align-items: center;
  gap: 9px;
  min-width: 0;
}

.task-index {
  padding: 2px 6px;
  border-radius: 5px;
  background: #eef8f5;
  color: #258e7c;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 8px;
  font-weight: 700;
  letter-spacing: 0.06em;
}

.task-order-no {
  padding: 0;
  border: 0;
  background: transparent;
  color: #0f665d;
  cursor: pointer;
  font-size: 15px;
  font-weight: 700;
}

.task-order-no:hover {
  text-decoration: underline;
}

.task-meta {
  display: flex;
  align-items: center;
  gap: 16px;
  color: #7d9590;
  font-size: 10px;
}

.task-meta span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.task-meta .el-icon {
  color: #93aca6;
  font-size: 11px;
}

.task-body {
  display: grid;
  grid-template-columns: minmax(0, 1.4fr) minmax(310px, 0.72fr);
  gap: 18px;
  padding: 14px 0 12px;
}

.task-detail {
  display: grid;
  grid-template-columns: 1.25fr 0.8fr;
  gap: 12px 18px;
}

.detail-label {
  display: block;
  margin-bottom: 4px;
  color: #90a5a0;
  font-size: 9px;
}

.task-address,
.task-contact {
  min-width: 0;
}

.task-address strong,
.task-contact strong {
  color: #365650;
  font-size: 11px;
  font-weight: 650;
  line-height: 1.5;
}

.task-items {
  grid-column: 1 / -1;
  padding-top: 3px;
}

.task-items-list {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}

.task-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 7px;
  border: 1px solid var(--et-line-soft);
  border-radius: 7px;
  background: #fafdfc;
  color: #41615a;
  font-size: 10px;
}

.task-item .risk-badge {
  padding: 0 5px;
  font-size: 8px;
}

.task-item b {
  color: #809792;
  font-size: 9px;
}

.verify-panel {
  display: flex;
  flex-direction: column;
  gap: 7px;
  padding-left: 2px;
}

.verify-tile {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 9px 11px;
  border: 1px solid var(--et-line-soft);
  border-radius: 10px;
  background: #fbfdfc;
}

.verify-tile.pending {
  border-color: #f2d5b3;
  background: #fffbf4;
}

.verify-tile.ok {
  border-color: #c8e8df;
  background: #f8fffc;
}

.verify-icon {
  display: grid;
  width: 28px;
  height: 28px;
  place-items: center;
  border-radius: 8px;
  background: #eef7f5;
  color: #6a9189;
  font-size: 14px;
}

.verify-tile.pending .verify-icon {
  background: #ffefd9;
  color: #c47a10;
}

.verify-tile.ok .verify-icon {
  background: #def4ea;
  color: #17835d;
}

.verify-copy {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 2px;
}

.verify-copy small {
  color: #91a6a1;
  font-size: 9px;
}

.verify-copy strong {
  color: #2c5048;
  font-size: 11px;
}

.verify-state {
  color: #8da39e;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 8px;
  font-weight: 700;
}

.verify-tile.pending .verify-state {
  color: #b87514;
}

.verify-tile.ok .verify-state {
  color: #1e8464;
}

.verify-note {
  display: flex;
  align-items: flex-start;
  gap: 5px;
  padding: 7px 8px;
  color: #98aaa7;
  font-size: 9px;
  line-height: 1.5;
}

.verify-note .el-icon {
  flex: 0 0 auto;
  margin-top: 1px;
  color: #84b9b0;
}

.task-card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  padding-top: 11px;
  border-top: 1px solid var(--et-line-soft);
}

.task-time {
  display: flex;
  align-items: baseline;
  gap: 7px;
  color: #91a5a1;
  font-size: 9px;
}

.task-time strong {
  color: #6c8983;
  font-size: 10px;
  font-weight: 600;
}

.task-actions {
  display: flex;
  align-items: center;
  gap: 7px;
}

.task-actions .el-button {
  margin-left: 0;
}

.reject-target {
  display: flex;
  align-items: baseline;
  gap: 9px;
  margin-bottom: 15px;
  padding: 10px 12px;
  border-radius: 9px;
  background: #f6faf9;
}

.reject-target .detail-label {
  margin: 0;
}

.reject-target strong {
  color: #2c544d;
  font-size: 12px;
}

.reject-field {
  margin-bottom: 14px;
}

.reject-field label {
  display: block;
  margin-bottom: 6px;
  color: var(--et-ink-soft);
  font-size: 12px;
  font-weight: 650;
}

.reject-field label span {
  color: #d92d20;
}

.reject-field .el-select {
  width: 100%;
}

@media (max-width: 1280px) {
  .task-body {
    grid-template-columns: minmax(0, 1fr) 300px;
  }
}
</style>
