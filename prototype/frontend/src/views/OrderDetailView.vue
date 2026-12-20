<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElTimeline, ElTimelineItem } from 'element-plus'
import 'element-plus/es/components/timeline/style/css'
import 'element-plus/es/components/timeline-item/style/css'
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
  STATUS_LABELS,
} from '@/utils/format'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const order = ref<Order | null>(null)
const loading = ref(false)
const exporting = ref(false)
const riskDialogVisible = ref(false)
const showEventCodes = ref(false)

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
    (isResidentOwner.value || auth.role === 'ADMIN') &&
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
  const current = order.value
  if (!current || exporting.value) return
  exporting.value = true
  try {
    if (current.status === 'ReceivedByRecycler') {
      const { certNo, issuedAt } = await orderApi.issueCertificate(current.id)
      order.value = { ...current, status: 'Certified', certificate: { certNo, issuedAt } }
    }
    await router.push({ name: 'order-certificate', params: { id: current.id } })
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  } finally {
    exporting.value = false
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
  <div class="page-container">
    <div class="page-heading compact detail-heading">
      <div>
        <div class="title-line">
          <h1 class="page-title">订单 {{ order?.orderNo ?? '详情' }}</h1>
          <StatusChip v-if="order" :status="order.status" />
        </div>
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
        <el-button v-if="canExport" type="primary" :loading="exporting" @click="exportCertificate">
          <el-icon><DocumentChecked /></el-icon>
          {{ order?.status === 'Certified' ? '查看凭证' : '导出凭证' }}
        </el-button>
      </div>
    </div>

    <div v-loading="loading" class="detail-body">
      <template v-if="order">
        <section class="surface overview-card">
          <div class="overview-main">
            <h2 class="section-title">预约信息</h2>
            <dl class="info-grid">
              <div class="info-item">
                <dt>服务区</dt><dd>{{ order.zoneName }}</dd>
              </div>
              <div class="info-item">
                <dt>预约时段</dt><dd>{{ order.slotDate }} {{ order.slotCode }}</dd>
              </div>
              <div class="info-item">
                <dt>上门地址</dt><dd>{{ order.addressText }}</dd>
              </div>
              <div class="info-item">
                <dt>居民</dt><dd>{{ order.residentName }}</dd>
              </div>
              <div class="info-item">
                <dt>联系电话</dt><dd class="mono">{{ order.phone }}</dd>
              </div>
              <div class="info-item">
                <dt>回收员</dt><dd>{{ order.assignment?.collectorName ?? '尚未派单' }}</dd>
              </div>
              <div class="info-item">
                <dt>下单时间</dt><dd>{{ formatDateTime(order.createdAt) }}</dd>
              </div>
              <div class="info-item">
                <dt>批次号</dt><dd class="mono">{{ order.batchNo ?? '—' }}</dd>
              </div>
              <div class="info-item">
                <dt>凭证编号</dt><dd class="mono">{{ order.certificate?.certNo ?? '—' }}</dd>
              </div>
            </dl>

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
            <div class="evidence-card risk-evidence" :class="{ done: order.riskAck, pending: highRisk && !order.riskAck }">
              <div class="evidence-head">
                <span class="evidence-icon"><el-icon><WarningFilled /></el-icon></span>
                <div>
                  <span class="evidence-label">高风险知情确认</span>
                  <strong>{{
                    !highRisk ? '无需确认' : order.riskAck ? '已完成' : '待确认'
                  }}</strong>
                </div>
              </div>
              <div v-if="order.riskAck" class="evidence-detail">
                <span>{{ ACK_LABELS[order.riskAck.method] }}</span>
                <span>文案版本 {{ order.riskAck.textVersion }}</span>
                <span>{{ formatDateTime(order.riskAck.acknowledgedAt) }}</span>
              </div>
              <p v-else-if="highRisk" class="evidence-note">
                居民完成风险确认后，回收员才能揽收。
              </p>
            </div>

            <div class="evidence-card handover-evidence" :class="{ done: order.residentConfirmedAt }">
              <div class="evidence-head">
                <span class="evidence-icon"><el-icon><Finished /></el-icon></span>
                <div>
                  <span class="evidence-label">居民现场交接确认</span>
                  <strong>{{ order.residentConfirmedAt ? '已确认' : '未确认' }}</strong>
                </div>
              </div>
              <div class="evidence-detail">
                <span v-if="order.residentConfirmedAt" class="mono">{{ formatDateTime(order.residentConfirmedAt) }}</span>
                <span v-else>等待居民确认现场交接</span>
              </div>
            </div>
          </div>
        </section>

        <section class="surface timeline-card">
          <div class="timeline-head">
            <div class="timeline-heading">
              <h2 class="section-title">监管链记录</h2>
              <span class="timeline-count">{{ events.length }} 条</span>
            </div>
            <label v-if="events.length" class="event-code-toggle">
              <span>显示事件代码</span>
              <el-switch v-model="showEventCodes" aria-label="显示事件代码" />
            </label>
          </div>

          <el-timeline class="custody-timeline">
            <el-timeline-item
              v-for="(event, index) in events"
              :key="event.id"
              hide-timestamp
            >
              <template #dot>
                <span class="event-dot" :class="eventTone(event)" aria-hidden="true">
                  <el-icon :size="15"><component :is="eventIcon(event)" /></el-icon>
                </span>
              </template>
              <div class="event-row" :class="{ 'event-latest': index === events.length - 1 }">
                <div class="event-main">
                  <div class="event-title-line">
                    <strong>{{ EVENT_LABELS[event.eventType] ?? event.eventType }}</strong>
                    <span v-if="index === events.length - 1" class="event-recent">最近一次</span>
                  </div>
                  <span class="event-meta">
                    {{ event.actorName }}
                    <template v-if="event.actorRole !== 'SYSTEM'"> · {{ actorLabel(event.actorRole) }}</template>
                  </span>
                </div>
                <time class="event-time mono" :datetime="event.createdAt">{{ formatDateTime(event.createdAt) }}</time>
                <p v-if="event.note" class="event-note">{{ event.note }}</p>
                <div v-if="showEventCodes" class="event-data">
                  <code class="mono">{{ event.eventType }}</code>
                  <span v-if="event.fromStatus !== event.toStatus">
                    {{ event.fromStatus ? STATUS_LABELS[event.fromStatus] : '新订单' }}
                    <span aria-hidden="true">→</span>
                    {{ STATUS_LABELS[event.toStatus] }}
                  </span>
                </div>
              </div>
            </el-timeline-item>
          </el-timeline>

          <div v-if="events.length === 0" class="empty-state">
            <span class="empty-icon"><el-icon><Clock /></el-icon></span>
            <h3>暂无监管链事件</h3>
            <p>预约、交接和出证记录会出现在这里。</p>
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

.info-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) minmax(0, 1.2fr);
  gap: 8px 16px;
  margin: 12px 0 0;
}

.info-item {
  min-width: 0;
  padding: 8px 0;
  border-bottom: 1px solid var(--et-line-soft);
}

.info-item dt {
  margin-bottom: 4px;
  color: var(--et-muted);
  font-size: 12px;
}

.info-item dd {
  margin: 0;
  color: var(--et-ink);
  font-size: 14px;
  font-weight: 500;
  line-height: 1.55;
  overflow-wrap: anywhere;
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
  background: var(--et-surface-muted);
}

.item-card-icon {
  display: grid;
  width: 24px;
  height: 24px;
  place-items: center;
  border-radius: 7px;
  background: var(--et-brand-50);
  color: var(--et-muted);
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
  color: var(--et-muted);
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
  gap: 12px;
  min-width: 0;
}

.evidence-card {
  padding: 12px;
  border: 1px solid var(--et-line);
  border-radius: var(--et-radius);
  background: var(--et-surface-muted);
}

.evidence-card.risk-evidence.pending {
  border-inline-start: 3px solid var(--et-warning);
  background: var(--et-warning-soft);
}

.evidence-card.done {
  border-color: var(--et-success-line);
  background: var(--et-success-soft);
}

.evidence-head {
  display: flex;
  align-items: center;
  gap: 8px;
}

.evidence-icon {
  display: grid;
  flex: 0 0 32px;
  height: 32px;
  place-items: center;
  border-radius: 6px;
  background: var(--et-white);
  color: var(--et-muted);
  font-size: 16px;
}

.risk-evidence.pending .evidence-icon {
  color: var(--et-warning);
}

.evidence-card.done .evidence-icon {
  color: var(--et-success);
}

.evidence-head > div {
  display: grid;
  gap: 2px;
}

.evidence-label,
.evidence-detail,
.evidence-note {
  color: var(--et-muted);
  font-size: 12px;
  line-height: 1.55;
}

.evidence-head strong {
  color: var(--et-ink);
  font-size: 14px;
}

.evidence-detail,
.evidence-note {
  margin: 8px 0 0 40px;
}

.evidence-detail {
  display: grid;
  gap: 4px;
}

.risk-evidence.pending .evidence-note {
  color: var(--et-warning);
}

.timeline-card {
  padding: 20px 24px 16px;
}

.timeline-head,
.timeline-heading,
.event-code-toggle {
  display: flex;
  align-items: center;
  gap: 8px 12px;
}

.timeline-head {
  justify-content: space-between;
  flex-wrap: wrap;
  margin-bottom: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--et-line);
}

.timeline-count,
.event-code-toggle {
  color: var(--et-muted);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.event-code-toggle {
  cursor: pointer;
}

.custody-timeline {
  margin: 0;
  padding: 0;
}

.custody-timeline :deep(.el-timeline-item) {
  padding-bottom: 0;
}

.custody-timeline :deep(.el-timeline-item__tail) {
  top: 12px;
  left: 13px;
  border-left: 1px solid var(--et-line);
}

.custody-timeline :deep(.el-timeline-item__dot) {
  top: 12px;
  left: 0;
  width: auto;
  height: auto;
  background: transparent;
}

.custody-timeline :deep(.el-timeline-item__wrapper) {
  top: 0;
  padding-left: 40px;
}

.event-dot {
  display: grid;
  width: 27px;
  height: 27px;
  place-items: center;
  border: 1px solid var(--et-line);
  border-radius: 50%;
  background: var(--et-white);
  color: var(--et-brand-700);
}

.event-dot.success {
  border-color: var(--et-success-line);
  background: var(--et-success-soft);
  color: var(--et-success);
}

.event-dot.warning {
  background: var(--et-warning-soft);
  color: var(--et-warning);
}

.event-dot.danger {
  background: var(--et-red-soft);
  color: var(--et-red);
}

.event-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: start;
  gap: 4px 16px;
  padding: 12px;
  border-bottom: 1px solid var(--et-line-soft);
}

.event-latest {
  border-bottom: 0;
  border-radius: var(--et-radius);
  background: var(--et-brand-50);
}

.event-title-line {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 4px 8px;
}

.event-title-line strong {
  color: var(--et-ink);
  font-size: 15px;
  font-weight: 650;
  line-height: 1.5;
}

.event-meta,
.event-time,
.event-recent {
  color: var(--et-muted);
  font-size: 12px;
  line-height: 1.5;
}

.event-time {
  padding-top: 2px;
  font-variant-numeric: tabular-nums;
}

.event-note,
.event-data {
  grid-column: 1 / -1;
  margin: 0;
  color: var(--et-ink-soft);
  font-size: 13px;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.event-data {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin-top: 4px;
  color: var(--et-muted);
  font-size: 12px;
}

.event-data code {
  padding: 2px 6px;
  border-radius: 4px;
  background: var(--et-surface-muted);
}

@media (max-width: 1280px) {
  .overview-card {
    grid-template-columns: minmax(0, 1fr) 300px;
  }
}

@media (max-width: 840px) {
  .overview-card {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 600px) {
  .overview-card,
  .timeline-card {
    padding: 16px 12px;
  }

  .info-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .custody-timeline :deep(.el-timeline-item__wrapper) {
    padding-left: 32px;
  }

  .event-row {
    grid-template-columns: minmax(0, 1fr);
    padding: 12px 8px;
  }
}
</style>
