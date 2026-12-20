<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { orderApi } from '@/api'
import StatusChip from '@/components/StatusChip.vue'
import type { Order } from '@/types'
import { formatDateTime, RISK_LABELS } from '@/utils/format'

const orders = ref<Order[]>([])
const loading = ref(false)
const receivingId = ref('')
const successResult = ref<Order | null>(null)

const totalQuantity = computed(() =>
  orders.value.reduce(
    (total, order) => total + order.items.reduce((sum, item) => sum + item.quantity, 0),
    0,
  ),
)

async function loadOrders() {
  loading.value = true
  try {
    orders.value = await orderApi.list({ status: 'Outbound' })
  } catch {
    orders.value = []
  } finally {
    loading.value = false
  }
}

async function receive(order: Order) {
  receivingId.value = order.id
  try {
    const updated = await orderApi.receiveRecycler(order.id, '处置方确认接收（Mock）')
    orders.value = orders.value.filter((item) => item.id !== order.id)
    successResult.value = updated
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  } finally {
    receivingId.value = ''
  }
}

onMounted(() => {
  loadOrders().catch(() => undefined)
})
</script>

<template>
  <div class="page-container recycler-page">
    <div class="page-heading compact">
      <div>
        <h1 class="page-title">处置方接收确认</h1>
        <p class="page-subtitle">
          本页用于教学演示。确认接收后，居民即可导出回收凭证。
        </p>
      </div>
      <div class="heading-actions">
        <el-button class="btn-soft" @click="loadOrders">
          <el-icon><Refresh /></el-icon>
          刷新
        </el-button>
      </div>
    </div>

    <div v-if="successResult" class="receive-success" role="status">
      <span class="receive-success-icon"><el-icon><CircleCheckFilled /></el-icon></span>
      <div>
        <strong>接收确认成功</strong>
        <p>
          订单 <b class="mono">{{ successResult.orderNo }}</b> 已可导出凭证。
        </p>
      </div>
      <StatusChip :status="successResult.status" />
    </div>

    <dl class="status-summary" aria-label="接收概况">
      <div><dt>待接收批次订单</dt><dd>{{ orders.length }}</dd></div>
      <div><dt>待接收设备件数</dt><dd>{{ totalQuantity }}</dd></div>
    </dl>

    <div v-loading="loading" class="recycler-area">
      <div v-if="orders.length === 0 && !loading" class="surface empty-state">
        <span class="empty-icon"><el-icon><Finished /></el-icon></span>
        <h3>暂无待接收订单</h3>
        <p>站点完成出站后，订单会出现在这里。</p>
      </div>

      <article v-for="order in orders" :key="order.id" class="surface recycler-card">
        <div class="recycler-card-head">
          <div class="recycler-order">
            <span class="recycler-tag">OUTBOUND</span>
            <span class="recycler-no mono">{{ order.orderNo }}</span>
            <StatusChip :status="order.status" />
          </div>
          <span class="recycler-time mono">{{ formatDateTime(order.updatedAt) }}</span>
        </div>

        <div class="recycler-card-body">
          <div class="recycler-col">
            <span class="recycler-label">来源站点 / 服务区</span>
            <strong>{{ order.zoneName }}</strong>
            <small>居民 {{ order.residentName }} · {{ order.slotDate }} {{ order.slotCode }}</small>
          </div>
          <div class="recycler-col">
            <span class="recycler-label">出站批次号</span>
            <strong class="mono">{{ order.batchNo ?? '—' }}</strong>
            <small>站点完成出站并写入 OUTBOUND 事件</small>
          </div>
          <div class="recycler-col">
            <span class="recycler-label">回收员</span>
            <strong>{{ order.assignment?.collectorName ?? '—' }}</strong>
            <small>联系电话 {{ order.phone }}</small>
          </div>
          <div class="recycler-col wide">
            <span class="recycler-label">设备明细</span>
            <div class="recycler-items">
              <span v-for="item in order.items" :key="item.id" class="recycler-item">
                {{ item.categoryName }}
                <i class="risk-badge" :class="item.riskLevel.toLowerCase()">{{ RISK_LABELS[item.riskLevel] }}</i>
                ×{{ item.quantity }}
              </span>
            </div>
          </div>
        </div>

        <div class="recycler-card-foot">
          <span class="recycler-hint">
            <el-icon><InfoFilled /></el-icon>
            接收后凭证可直接由居民导出；本账号不执行后续审批。
          </span>
          <el-button
            type="primary"
            size="large"
            :loading="receivingId === order.id"
            data-testid="receive-button"
            @click="receive(order)"
          >
            <el-icon><Finished /></el-icon>
            确认接收
          </el-button>
        </div>
      </article>
    </div>
  </div>
</template>

<style scoped>
.receive-success {
  display: flex;
  align-items: center;
  gap: 13px;
  margin-bottom: 16px;
  padding: 14px 16px;
  border: 1px solid var(--et-success-line);
  border-radius: 14px;
  background: var(--et-success-soft);
}

.receive-success-icon {
  display: grid;
  width: 38px;
  height: 38px;
  place-items: center;
  border-radius: 11px;
  background: var(--et-success-tint);
  color: var(--et-success);
  font-size: 20px;
}

.receive-success > div {
  flex: 1;
}

.receive-success strong {
  display: block;
  margin-bottom: 2px;
  color: var(--et-success);
  font-size: 13px;
}

.receive-success p {
  margin: 0;
  color: var(--et-muted);
  font-size: 11px;
}

.receive-success p b {
  color: var(--et-ink-soft);
}

.recycler-area {
  display: flex;
  flex-direction: column;
  gap: 15px;
  min-height: 200px;
}

.recycler-card {
  padding: 18px 20px 16px;
}

.recycler-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--et-line-soft);
}

.recycler-order {
  display: flex;
  align-items: center;
  gap: 9px;
}

.recycler-tag {
  padding: 2px 6px;
  border-radius: 5px;
  background: var(--et-brand-100);
  color: var(--et-brand-700);
  font-family: var(--et-font-mono);
  font-size: 8px;
  font-weight: 700;
  letter-spacing: 0.05em;
}

.recycler-no {
  color: var(--et-brand-700);
  font-size: 15px;
  font-weight: 700;
}

.recycler-time {
  color: var(--et-muted);
  font-size: 9px;
}

.recycler-card-body {
  display: grid;
  grid-template-columns: 1fr 1fr 1fr;
  gap: 13px 22px;
  padding: 15px 0 13px;
}

.recycler-col {
  min-width: 0;
}

.recycler-col.wide {
  grid-column: 1 / -1;
}

.recycler-label {
  display: block;
  margin-bottom: 4px;
  color: var(--et-muted);
  font-size: 9px;
}

.recycler-col > strong {
  display: block;
  color: var(--et-ink-soft);
  font-size: 11px;
  font-weight: 650;
}

.recycler-col > small {
  display: block;
  margin-top: 3px;
  color: var(--et-muted);
  font-size: 9px;
}

.recycler-col > small.mono,
.recycler-col > strong.mono {
  font-family: var(--et-font-mono);
}

.recycler-items {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}

.recycler-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 7px;
  border: 1px solid var(--et-line-soft);
  border-radius: 7px;
  background: var(--et-surface-muted);
  color: var(--et-ink-soft);
  font-size: 10px;
}

.recycler-item .risk-badge {
  padding: 0 5px;
  font-size: 8px;
  font-style: normal;
}

.recycler-card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--et-line-soft);
}

.recycler-hint {
  display: flex;
  align-items: center;
  gap: 5px;
  color: var(--et-muted);
  font-size: 9px;
}

.recycler-hint .el-icon {
  color: var(--et-muted);
}
</style>
