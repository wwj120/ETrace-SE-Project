<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { orderApi } from '@/api'
import RiskAckDialog from '@/components/RiskAckDialog.vue'
import StatusChip from '@/components/StatusChip.vue'
import { useAuthStore } from '@/stores/auth'
import type { CustodyEvent, Order } from '@/types'
import {
  ACK_LABELS,
  actorLabel,
  EVENT_ICONS,
  EVENT_LABELS,
  formatDateTime,
  isHighRiskOrder,
} from '@/utils/format'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const order = ref<Order | null>(null)
const loading = ref(false)
const riskDialogVisible = ref(false)

const events = computed<CustodyEvent[]>(() =>
  [...(order.value?.events ?? [])].sort(
    (a, b) => new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime(),
  ),
)
const highRisk = computed(() => (order.value ? isHighRiskOrder(order.value.items) : false))
const isResident = computed(() => auth.role === 'RESIDENT')
const isResidentOwner = computed(() => order.value && order.value.residentId === auth.user?.userId)

const canAck = computed(
  () =>
    isResident.value &&
    highRisk.value &&
    order.value?.status === 'Assigned' &&
    !order.value?.riskAck,
)
const canConfirmHandover = computed(
  () =>
    isResident.value &&
    order.value?.status === 'Assigned' &&
    !order.value?.residentConfirmedAt,
)
const canExport = computed(
  () =>
    isResidentOwner.value &&
    order.value &&
    ['ReceivedByRecycler', 'Certified'].includes(order.value.status),
)

async function loadOrder() {
  loading.value = true
  try {
    order.value = await orderApi.get(String(route.params.id))
  } catch {
    order.value = null
  } finally {
    loading.value = false
  }
}

async function openRiskDialog() {
  riskDialogVisible.value = true
}

function onRiskSubmitted(updated: Order) {
  order.value = updated
}

async function confirmHandover() {
  if (!order.value) return
  try {
    const updated = await orderApi.confirmHandover(order.value.id)
    order.value = updated
    ElMessage.success('现场交接已确认')
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  }
}

async function exportCertificate() {
  if (!order.value) return
  try {
    await orderApi.issueCertificate(order.value.id)
    await router.push({ name: 'order-certificate', params: { id: order.value.id } })
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  }
}

function eventTone(event: CustodyEvent) {
  if (event.eventType === 'RISK_ACKNOWLEDGED' || event.eventType === 'EXCEPTION') return 'warning'
  if (event.eventType === 'REJECTED' || event.eventType === 'CANCELLED') return 'danger'
  if (['COLLECTED', 'RECEIVED_BY_RECYCLER', 'CERTIFIED'].includes(event.eventType)) return 'success'
  return 'neutral'
}

function eventIcon(event: CustodyEvent) {
  return EVENT_ICONS[event.eventType] ?? 'Clock'
}

onMounted(() => {
  loadOrder().catch(() => undefined)
})
</script>

<template>
  <div class="page-container fade-up">
    <div class="page-heading compact detail-heading">
      <div>
        <span class="eyebrow">Chain of Custody · W4</span>
        <div class="title-line">
          <h1 class="page-title">订单 {{ order?.orderNo ?? '详情' }}</h1>
          <StatusChip v-if="order" :status="order.status" />
        </div>
        <p class="page-subtitle">
          从预约创建到凭证出具的每一次交接，都以只追加事件沉淀在监管链中。
        </p>
      </div>
      <div class="heading-actions">
        <el-button class="btn-soft" @click="router.back()">
          <el-icon><Back /></el-icon>
          返回
        </el-button>
        <el-button v-if="isResident && canAck" type="primary" @click="openRiskDialog">
          <el-icon><WarningFilled /></el-icon>
          风险确认
        </el-button>
        <el-button v-if="isResident && canConfirmHandover" class="btn-soft" @click="confirmHandover">
          <el-icon><CircleCheck /></el-icon>
          确认现场交接
        </el-button>
        <el-button v-if="canExport" type="primary" @click="exportCertificate">
          <el-icon><DocumentChecked /></el-icon>
          {{ order?.status === 'Certified' ? '查看凭证' : '导出凭证' }}
        </el-button>
      </div>
    </div>

    <div v-loading="loading" class="detail-body">
      <template v-if="order">
        <section class="surface overview-card">
          <div class="overview-main">
            <div class="overview-top">
              <div class="order-identity">
                <span class="field-label">订单号</span>
                <span class="order-number mono">{{ order.orderNo }}</span>
              </div>
              <div class="overview-pills">
                <span class="soft-pill"><el-icon><Location /></el-icon>{{ order.zoneName }}</span>
                <span class="soft-pill"><el-icon><Clock /></el-icon>{{ order.slotDate }} {{ order.slotCode }}</span>
                <span class="soft-pill"><el-icon><User /></el-icon>{{ order.residentName }}</span>
              </div>
            </div>

            <div class="info-grid">
              <div class="info-item">
                <span>联系电话（脱敏）</span>
                <strong class="mono">{{ order.phone }}</strong>
              </div>
              <div class="info-item">
                <span>上门地址</span>
                <strong>{{ order.addressText }}</strong>
              </div>
              <div class="info-item">
                <span>回收员</span>
                <strong>{{ order.assignment?.collectorName ?? '尚未派单' }}</strong>
              </div>
              <div class="info-item">
                <span>下单时间</span>
                <strong>{{ formatDateTime(order.createdAt) }}</strong>
              </div>
              <div class="info-item">
                <span>批次号</span>
                <strong class="mono">{{ order.batchNo ?? '—' }}</strong>
              </div>
              <div class="info-item">
                <span>凭证编号</span>
                <strong class="mono">{{ order.certificate?.certNo ?? '—' }}</strong>
              </div>
            </div>

            <div class="item-strip">
              <div v-for="item in order.items" :key="item.id" class="item-card">
                <span class="item-card-icon">
                  <el-icon><Box /></el-icon>
                </span>
                <span class="item-card-copy">
                  <strong>{{ item.categoryName }}</strong>
                  <small class="mono">{{ item.categoryCode }} · ×{{ item.quantity }}</small>
                </span>
                <span class="risk-badge" :class="item.riskLevel.toLowerCase()">
                  {{ item.riskLevel === 'HIGH' ? '高风险' : item.riskLevel === 'LOW' ? '低风险' : '禁收' }}
                </span>
              </div>
            </div>
          </div>

          <div class="evidence-panel">
            <div class="evidence-card risk-evidence" :class="{ done: order.riskAck, pending: order.riskAck === null && highRisk, none: !highRisk }">
              <div class="evidence-head">
                <span class="evidence-icon"><el-icon><WarningFilled /></el-icon></span>
                <div>
                  <span class="evidence-label">高风险知情确认</span>
                  <strong>{{
                    !highRisk ? '无需确认' : order.riskAck ? '已完成' : '待确认'
                  }}</strong>
                </div>
                <span class="evidence-state">
                  {{ !highRisk ? 'LOW' : order.riskAck ? 'PASS' : 'GATE' }}
                </span>
              </div>
              <div v-if="order.riskAck" class="evidence-detail">
                <span>{{ ACK_LABELS[order.riskAck.method] }}</span>
                <span>文案版本 {{ order.riskAck.textVersion }}</span>
                <span>{{ formatDateTime(order.riskAck.acknowledgedAt) }}</span>
              </div>
              <p v-else-if="highRisk" class="evidence-note">
                居民完成确认前，后端 <b>RiskGate</b> 会拦截揽收并返回 <b>409</b>。
              </p>
              <p v-else class="evidence-note">订单仅包含低风险品类，不触发风险门禁。</p>
            </div>

            <div class="evidence-card handover-evidence" :class="{ done: order.residentConfirmedAt }">
              <div class="evidence-head">
                <span class="evidence-icon"><el-icon><Finished /></el-icon></span>
                <div>
                  <span class="evidence-label">居民现场交接确认</span>
                  <strong>{{ order.residentConfirmedAt ? '已确认' : '未确认' }}</strong>
                </div>
                <span class="evidence-state">{{ order.residentConfirmedAt ? 'TIME' : 'WAIT' }}</span>
              </div>
              <div class="evidence-detail">
                <span v-if="order.residentConfirmedAt" class="mono">{{ formatDateTime(order.residentConfirmedAt) }}</span>
                <span v-else>确认时间戳写入 <b>resident_confirmed_at</b></span>
              </div>
            </div>
          </div>
        </section>

        <section class="surface timeline-card">
          <div class="timeline-head">
            <div class="timeline-head-copy">
              <span class="section-kicker">Append-only Ledger</span>
              <h2 class="section-title">监管链时间线 <span class="count-pill">{{ events.length }} 条事件</span></h2>
              <p class="section-note">按时间升序排列，包含状态迁移与风险确认审计事件；历史事件不可修改、不可删除。</p>
            </div>
            <div class="timeline-legend">
              <span><i class="legend-dot transition"></i>状态迁移</span>
              <span><i class="legend-dot audit"></i>审计事件</span>
              <span class="chain-lock"><el-icon><Lock /></el-icon>只追加</span>
            </div>
          </div>

          <el-timeline class="custody-timeline">
            <el-timeline-item
              v-for="(event, index) in events"
              :key="event.id"
              hide-timestamp
            >
              <template #dot>
                <span class="event-dot" :class="eventTone(event)">
                  <el-icon :size="13"><component :is="eventIcon(event)" /></el-icon>
                </span>
              </template>
              <div class="event-row">
                <span class="event-index mono">{{ String(index + 1).padStart(2, '0') }}</span>
                <div class="event-main">
                  <div class="event-title-line">
                    <strong>{{ EVENT_LABELS[event.eventType] ?? event.eventType }}</strong>
                    <span class="event-code mono">{{ event.eventType }}</span>
                    <span class="event-transition">
                      <span>{{ event.fromStatus ?? '—' }}</span>
                      <el-icon><Right /></el-icon>
                      <span>{{ event.toStatus }}</span>
                    </span>
                  </div>
                  <div class="event-meta">
                    <span
                      ><el-icon><User /></el-icon>{{ event.actorName }} · {{ actorLabel(event.actorRole) }}</span
                    >
                    <span v-if="event.note">{{ event.note }}</span>
                  </div>
                </div>
                <span class="event-time mono">{{ formatDateTime(event.createdAt) }}</span>
              </div>
            </el-timeline-item>
          </el-timeline>

          <div v-if="events.length === 0" class="empty-state">
            <span class="empty-icon"><el-icon><Clock /></el-icon></span>
            <h3>暂无监管链事件</h3>
            <p>订单创建后应至少包含一条 ORDER_SCHEDULED 事件。</p>
          </div>
        </section>
      </template>

      <div v-else-if="!loading" class="surface empty-state">
        <span class="empty-icon"><el-icon><DocumentDelete /></el-icon></span>
        <h3>无法读取订单</h3>
        <p>订单不存在，或当前账号没有查看权限。</p>
        <el-button type="primary" @click="router.back()">返回</el-button>
      </div>
    </div>

    <RiskAckDialog
      v-if="order"
      v-model="riskDialogVisible"
      :order-id="order.id"
      :order-no="order.orderNo"
      @submitted="onRiskSubmitted"
    />
  </div>
</template>

<style scoped>
.detail-heading {
  margin-bottom: 15px;
}

.title-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}

.title-line .page-title {
  margin: 0;
}

.title-line .status-chip {
  margin-top: 4px;
  font-size: 11px;
}

.detail-body {
  min-height: 240px;
}

.overview-card {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 340px;
  gap: 22px;
  margin-bottom: 16px;
  padding: 18px 20px 16px;
}

.overview-main {
  min-width: 0;
}

.overview-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 9px;
}

.order-identity {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.field-label {
  color: #8aa09b;
  font-size: 10px;
}

.order-number {
  color: #0c554f;
  font-size: 17px;
  font-weight: 700;
  letter-spacing: -0.02em;
}

.overview-pills {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 6px;
}

.soft-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 7px;
  border-radius: 6px;
  background: #f4f8f7;
  color: #66827c;
  font-size: 10px;
  white-space: nowrap;
}

.soft-pill .el-icon {
  font-size: 11px;
}

.info-grid {
  display: grid;
  grid-template-columns: 1.05fr 1.5fr 1fr;
  gap: 8px 15px;
}

.info-item {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 4px;
  padding: 7px 0;
  border-bottom: 1px dashed var(--et-line-soft);
}

.info-item span {
  color: #8ca29d;
  font-size: 10px;
}

.info-item strong {
  overflow: hidden;
  color: #375650;
  font-size: 11px;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
  margin-top: 10px;
}

.item-card {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 160px;
  padding: 8px 9px;
  border: 1px solid var(--et-line-soft);
  border-radius: 9px;
  background: #fbfdfc;
}

.item-card-icon {
  display: grid;
  width: 24px;
  height: 24px;
  place-items: center;
  border-radius: 7px;
  background: #eef8f5;
  color: #5f8b83;
  font-size: 12px;
}

.item-card-copy {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.item-card-copy strong {
  color: var(--et-ink);
  font-size: 10px;
}

.item-card-copy small {
  color: #99aba7;
  font-size: 8px;
}

.item-card .risk-badge {
  margin-left: auto;
  padding: 1px 5px;
  font-size: 8px;
}

.evidence-panel {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding-left: 3px;
}

.evidence-card {
  padding: 11px 12px;
  border: 1px solid var(--et-line-soft);
  border-radius: 11px;
  background: #fbfdfc;
}

.evidence-card.risk-evidence.pending {
  border-color: #f3d2ab;
  background: #fffbf4;
}

.evidence-card.risk-evidence.done,
.evidence-card.handover-evidence.done {
  border-color: #c9e9df;
  background: #f8fffc;
}

.evidence-head {
  display: flex;
  align-items: center;
  gap: 8px;
}

.evidence-icon {
  display: grid;
  width: 27px;
  height: 27px;
  place-items: center;
  border-radius: 8px;
  background: #eef8f5;
  color: #5f8f86;
  font-size: 13px;
}

.risk-evidence.pending .evidence-icon {
  background: #ffefd7;
  color: #c3770b;
}

.risk-evidence.done .evidence-icon,
.handover-evidence.done .evidence-icon {
  background: #def4ea;
  color: #17835e;
}

.evidence-head > div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.evidence-label {
  color: #90a5a0;
  font-size: 9px;
}

.evidence-head strong {
  color: var(--et-ink);
  font-size: 12px;
}

.evidence-state {
  margin-left: auto;
  color: #8ba29d;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 8px;
  font-weight: 700;
  letter-spacing: 0.06em;
}

.risk-evidence.pending .evidence-state {
  color: #bd7109;
}

.risk-evidence.done .evidence-state,
.handover-evidence.done .evidence-state {
  color: #1b8362;
}

.evidence-detail {
  display: flex;
  flex-direction: column;
  gap: 3px;
  margin: 8px 0 0 35px;
  color: #839995;
  font-size: 9px;
  line-height: 1.5;
}

.evidence-note {
  margin: 7px 0 0 35px;
  color: #90a4a0;
  font-size: 9px;
  line-height: 1.55;
}

.risk-evidence.pending .evidence-note {
  color: #a26b2d;
}

.evidence-note b {
  color: #755738;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 8px;
}

.timeline-card {
  padding: 18px 22px 10px;
}

.timeline-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 9px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--et-line-soft);
}

.timeline-head-copy .section-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 5px;
}

.count-pill {
  padding: 2px 7px;
  border-radius: 999px;
  background: #eef8f5;
  color: #198574;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 9px;
  font-weight: 600;
}

.timeline-head-copy .section-note {
  margin: 0;
  font-size: 10px;
}

.timeline-legend {
  display: flex;
  align-items: center;
  gap: 13px;
  flex: 0 0 auto;
  color: #8ca29d;
  font-size: 9px;
  white-space: nowrap;
}

.timeline-legend > span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.legend-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

.legend-dot.transition {
  background: #7c9a95;
}

.legend-dot.audit {
  background: #d38a23;
}

.chain-lock {
  padding: 3px 7px;
  border-radius: 6px;
  background: #f4f8f7;
  color: #65827c;
}

.custody-timeline {
  padding: 3px 0 0;
}

.custody-timeline :deep(.el-timeline-item) {
  padding-bottom: 11px;
}

.custody-timeline :deep(.el-timeline-item:last-child) {
  padding-bottom: 0;
}

.custody-timeline :deep(.el-timeline-item__tail) {
  left: 7px;
  border-left: 1px solid #d9e8e5;
}

.custody-timeline :deep(.el-timeline-item__node) {
  background: transparent;
  width: auto;
  height: auto;
}

.custody-timeline :deep(.el-timeline-item__wrapper) {
  top: 0;
  padding-left: 26px;
}

.event-dot {
  display: grid;
  width: 15px;
  height: 15px;
  place-items: center;
  border-radius: 50%;
  color: #fff;
  box-shadow: 0 0 0 3px #f1f9f7;
}

.event-dot.neutral {
  background: #7c9a95;
}

.event-dot.success {
  background: #1a8c67;
}

.event-dot.warning {
  background: #d5942e;
}

.event-dot.danger {
  background: #ca463b;
}

.event-row {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 30px;
}

.event-index {
  flex: 0 0 auto;
  color: #afbfbc;
  font-size: 9px;
}

.event-main {
  flex: 1;
  min-width: 0;
}

.event-title-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  line-height: 1.4;
}

.event-title-line strong {
  color: #23443e;
  font-size: 11px;
  font-weight: 700;
}

.event-code {
  padding: 1px 5px;
  border-radius: 4px;
  background: #f2f8f7;
  color: #6c8983;
  font-size: 8px;
}

.event-transition {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  color: #97aaa6;
  font-size: 9px;
}

.event-transition .el-icon {
  color: #b5c6c2;
  font-size: 8px;
}

.event-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin-top: 3px;
  color: #9aaeaa;
  font-size: 9px;
  line-height: 1.45;
}

.event-meta > span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.event-meta .el-icon {
  font-size: 9px;
}

.event-meta > span:last-child:not(:first-child) {
  overflow: hidden;
  max-width: 720px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.event-time {
  flex: 0 0 auto;
  color: #8aa09b;
  font-size: 9px;
}

@media (max-width: 1280px) {
  .overview-card {
    grid-template-columns: minmax(0, 1fr) 300px;
  }
  .overview-pills {
    display: none;
  }
}
</style>
