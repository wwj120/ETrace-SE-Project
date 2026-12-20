<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { orderApi } from '@/api'
import StatusChip from '@/components/StatusChip.vue'
import type { Order } from '@/types'
import { formatDateTime, isHighRiskOrder, RISK_LABELS } from '@/utils/format'

const incoming = ref<Order[]>([])
const inStock = ref<Order[]>([])
const loading = ref(false)
const processingId = ref('')
const outboundVisible = ref(false)
const outboundTarget = ref<Order | null>(null)
const batchNo = ref('')
const outboundNote = ref('')
const outboundSubmitting = ref(false)

const stats = computed(() => ({
  incoming: incoming.value.length,
  inStock: inStock.value.length,
  highRisk: [...incoming.value, ...inStock.value].filter((order) =>
    isHighRiskOrder(order.items),
  ).length,
}))

function defaultBatchNo() {
  const now = new Date()
  const date = `${now.getFullYear()}${String(now.getMonth() + 1).padStart(2, '0')}${String(now.getDate()).padStart(2, '0')}`
  return `B${date}-01`
}

async function loadStation() {
  loading.value = true
  try {
    const [collected, atStation] = await Promise.all([
      orderApi.list({ status: 'Collected' }),
      orderApi.list({ status: 'AtStation' }),
    ])
    incoming.value = collected
    inStock.value = atStation
  } catch {
    incoming.value = []
    inStock.value = []
  } finally {
    loading.value = false
  }
}

async function checkIn(order: Order) {
  processingId.value = order.id
  try {
    await orderApi.checkInStation(order.id, '站点完成入库核验')
    ElMessage.success(`订单 ${order.orderNo} 已入库，状态进入 AtStation`)
    await loadStation()
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  } finally {
    processingId.value = ''
  }
}

function openOutbound(order: Order) {
  outboundTarget.value = order
  batchNo.value = defaultBatchNo()
  outboundNote.value = ''
  outboundVisible.value = true
}

async function submitOutbound() {
  if (!outboundTarget.value) return
  if (!batchNo.value.trim()) {
    ElMessage.warning('请填写出站批次号')
    return
  }
  outboundSubmitting.value = true
  try {
    await orderApi.outboundStation(outboundTarget.value.id, batchNo.value.trim(), outboundNote.value.trim())
    ElMessage.success(`订单 ${outboundTarget.value.orderNo} 已出站，批次 ${batchNo.value.trim()}`)
    outboundVisible.value = false
    await loadStation()
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  } finally {
    outboundSubmitting.value = false
  }
}

onMounted(() => {
  loadStation().catch(() => undefined)
})
</script>

<template>
  <div class="page-container">
    <div class="page-heading compact">
      <div>
        <h1 class="page-title">站点作业台</h1>
      </div>
      <div class="heading-actions">
        <el-button class="btn-soft" @click="loadStation">
          <el-icon><Refresh /></el-icon>
          刷新
        </el-button>
      </div>
    </div>

    <dl class="status-summary" aria-label="站点作业概况">
      <div><dt>待入库</dt><dd>{{ stats.incoming }}</dd></div>
      <div><dt>在库待出站</dt><dd>{{ stats.inStock }}</dd></div>
      <div><dt>在库高风险订单</dt><dd>{{ stats.highRisk }}</dd></div>
    </dl>

    <div v-loading="loading" class="station-grid">
      <section class="surface station-panel">
        <div class="panel-head">
          <div>
            <h2 class="section-title">待入库列表 <span class="panel-count">{{ incoming.length }}</span></h2>
          </div>
          <span class="panel-tag amber">待核对</span>
        </div>

        <div v-if="incoming.length === 0" class="empty-state compact-empty">
          <span class="empty-icon"><el-icon><Van /></el-icon></span>
          <h3>没有待入库订单</h3>
          <p>回收员完成揽收后，订单会出现在这里。</p>
        </div>

        <article v-for="order in incoming" :key="order.id" class="station-order">
          <div class="station-order-top">
            <div>
              <span class="station-order-no mono">{{ order.orderNo }}</span>
              <StatusChip :status="order.status" />
            </div>
            <span class="station-time mono">{{ formatDateTime(order.updatedAt) }}</span>
          </div>
          <div class="station-order-body">
            <div class="station-field">
              <span>居民 / 电话</span>
              <strong>{{ order.residentName }} · <span class="mono">{{ order.phone }}</span></strong>
            </div>
            <div class="station-field">
              <span>服务区 / 时段</span>
              <strong>{{ order.zoneName }} · {{ order.slotDate }} {{ order.slotCode }}</strong>
            </div>
            <div class="station-field wide">
              <span>品类明细</span>
              <div class="station-items">
                <span v-for="item in order.items" :key="item.id">
                  {{ item.categoryName }}
                  <i class="risk-badge" :class="item.riskLevel.toLowerCase()">{{ RISK_LABELS[item.riskLevel] }}</i>
                  ×{{ item.quantity }}
                </span>
              </div>
            </div>
            <div class="station-field">
              <span>风险门禁</span>
              <strong :class="isHighRiskOrder(order.items) ? 'risk-text' : 'muted-text'">
                {{ isHighRiskOrder(order.items) ? '高风险确认已通过' : '低风险 · 无需确认' }}
              </strong>
            </div>
          </div>
          <div class="station-order-foot">
            <span class="station-hint"><el-icon><Lock /></el-icon>入库后追加 AT_STATION 事件</span>
            <el-button
              type="primary"
              :loading="processingId === order.id"
              data-testid="station-checkin"
              @click="checkIn(order)"
            >
              <el-icon><House /></el-icon>
              确认入库
            </el-button>
          </div>
        </article>
      </section>

      <section class="surface station-panel">
        <div class="panel-head">
          <div>
            <h2 class="section-title">在库列表 <span class="panel-count">{{ inStock.length }}</span></h2>
            <p class="section-note">出站时需填写批次号。</p>
          </div>
          <span class="panel-tag ready">可出站</span>
        </div>

        <div v-if="inStock.length === 0" class="empty-state compact-empty">
          <span class="empty-icon"><el-icon><House /></el-icon></span>
          <h3>库内暂无订单</h3>
          <p>完成入库后，订单会进入在库列表。</p>
        </div>

        <article v-for="order in inStock" :key="order.id" class="station-order">
          <div class="station-order-top">
            <div>
              <span class="station-order-no mono">{{ order.orderNo }}</span>
              <StatusChip :status="order.status" />
            </div>
            <span class="station-time mono">{{ formatDateTime(order.updatedAt) }}</span>
          </div>
          <div class="station-order-body">
            <div class="station-field">
              <span>居民 / 电话</span>
              <strong>{{ order.residentName }} · <span class="mono">{{ order.phone }}</span></strong>
            </div>
            <div class="station-field">
              <span>服务区 / 时段</span>
              <strong>{{ order.zoneName }} · {{ order.slotDate }} {{ order.slotCode }}</strong>
            </div>
            <div class="station-field wide">
              <span>品类明细</span>
              <div class="station-items">
                <span v-for="item in order.items" :key="item.id">
                  {{ item.categoryName }}
                  <i class="risk-badge" :class="item.riskLevel.toLowerCase()">{{ RISK_LABELS[item.riskLevel] }}</i>
                  ×{{ item.quantity }}
                </span>
              </div>
            </div>
            <div class="station-field">
              <span>批次号</span>
              <strong class="mono muted-text">{{ order.batchNo ?? '尚未生成' }}</strong>
            </div>
          </div>
          <div class="station-order-foot">
            <span class="station-hint"><el-icon><Sort /></el-icon>出站后追加 OUTBOUND 事件</span>
            <el-button
              type="primary"
              data-testid="station-outbound"
              @click="openOutbound(order)"
            >
              <el-icon><Sort /></el-icon>
              确认出站
            </el-button>
          </div>
        </article>
      </section>
    </div>

    <el-dialog v-model="outboundVisible" title="确认批次出站" width="520px" align-center append-to-body>
      <div class="outbound-target">
        <div class="outbound-target-icon"><el-icon><Sort /></el-icon></div>
        <div>
          <span>订单</span>
          <strong class="mono">{{ outboundTarget?.orderNo }}</strong>
          <small>{{ outboundTarget?.zoneName }} · {{ outboundTarget?.residentName }}</small>
        </div>
      </div>
      <div class="outbound-field">
        <label>出站批次号 <span>*</span></label>
        <el-input
          v-model="batchNo"
          size="large"
          placeholder="例如 B20261218-01"
          data-testid="batch-no"
          maxlength="40"
        />
        <p>系统将批次号写入订单并追加 OUTBOUND 事件。</p>
      </div>
      <div class="outbound-field">
        <label>备注</label>
        <el-input
          v-model="outboundNote"
          type="textarea"
          :rows="2"
          maxlength="160"
          placeholder="可选：交接人、车辆或批次说明"
        />
      </div>
      <template #footer>
        <el-button :disabled="outboundSubmitting" @click="outboundVisible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="outboundSubmitting"
          data-testid="outbound-submit"
          @click="submitOutbound"
        >
          确认出站
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.station-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
  align-items: start;
  min-height: 200px;
}

.station-panel {
  padding: 19px 20px 18px;
}

.panel-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--et-line-soft);
}

.panel-head .section-title {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 5px;
}

.panel-count {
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

.panel-head .section-note {
  margin: 0;
  font-size: 10px;
}

.panel-tag {
  flex: 0 0 auto;
  padding: 4px 8px;
  border-radius: 6px;
  font-size: 10px;
  font-weight: 700;
}

.panel-tag.amber {
  background: #fff4e4;
  color: var(--et-warning);
}

.panel-tag.ready {
  background: var(--et-brand-100);
  color: var(--et-brand-700);
}

.compact-empty {
  padding: 34px 16px;
}

.station-order {
  padding: 12px 0 11px;
  border-bottom: 1px solid var(--et-line-soft);
}

.station-order:first-of-type {
  padding-top: 2px;
}

.station-order:last-child {
  padding-bottom: 0;
  border-bottom: 0;
}

.station-order-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}

.station-order-top > div {
  display: flex;
  align-items: center;
  gap: 7px;
}

.station-order-no {
  color: var(--et-brand-700);
  font-size: 12px;
  font-weight: 700;
}

.station-time {
  color: var(--et-muted);
  font-size: 9px;
}

.station-order-body {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px 16px;
}

.station-field {
  min-width: 0;
}

.station-field.wide {
  grid-column: 1 / -1;
}

.station-field > span {
  display: block;
  margin-bottom: 3px;
  color: var(--et-muted);
  font-size: 9px;
}

.station-field > strong {
  display: block;
  overflow: hidden;
  color: var(--et-ink-soft);
  font-size: 10px;
  font-weight: 600;
  line-height: 1.45;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.station-field > strong.mono {
  font-size: 9px;
}

.station-items {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.station-items > span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 6px;
  border-radius: 6px;
  background: var(--et-surface-muted);
  color: var(--et-muted);
  font-size: 9px;
}

.station-items .risk-badge {
  padding: 0 4px;
  font-size: 8px;
  font-style: normal;
}

.station-order-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 11px;
}

.station-hint {
  display: flex;
  align-items: center;
  gap: 4px;
  color: var(--et-muted);
  font-size: 9px;
}

.station-hint .el-icon {
  color: var(--et-muted);
}

.station-order-foot .el-button {
  min-height: 30px;
  padding: 5px 12px;
  font-size: 11px;
}

.risk-text {
  color: var(--et-warning) !important;
}

.muted-text {
  color: var(--et-muted) !important;
}

.outbound-target {
  display: flex;
  align-items: center;
  gap: 11px;
  margin-bottom: 15px;
  padding: 11px 12px;
  border-radius: 10px;
  background: var(--et-surface-muted);
}

.outbound-target-icon {
  display: grid;
  width: 34px;
  height: 34px;
  place-items: center;
  border-radius: 10px;
  background: var(--et-brand-100);
  color: var(--et-brand-700);
  font-size: 16px;
}

.outbound-target > div:last-child {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.outbound-target span {
  color: var(--et-muted);
  font-size: 9px;
}

.outbound-target strong {
  color: var(--et-ink-soft);
  font-size: 12px;
}

.outbound-target small {
  color: var(--et-muted);
  font-size: 9px;
}

.outbound-field {
  margin-bottom: 14px;
}

.outbound-field label {
  display: block;
  margin-bottom: 6px;
  color: var(--et-ink-soft);
  font-size: 12px;
  font-weight: 650;
}

.outbound-field label span {
  color: var(--et-red);
}

.outbound-field p {
  margin: 6px 0 0;
  color: var(--et-muted);
  font-size: 9px;
}

@media (max-width: 1280px) {
  .station-grid {
    grid-template-columns: 1fr;
  }
}
</style>
