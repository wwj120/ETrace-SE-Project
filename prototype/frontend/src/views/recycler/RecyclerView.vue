<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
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
    ElMessage.success(`订单 ${order.orderNo} 已确认接收，可导出凭证`)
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
  <div class="page-container fade-up recycler-page">
    <div class="page-heading compact">
      <div>
        <span class="eyebrow">Recycler · Mock Receiving</span>
        <h1 class="page-title">处置方接收确认</h1>
        <p class="page-subtitle">
          处置方账号本次以 Mock 方式参与联调；确认接收后订单进入 ReceivedByRecycler，居民即可导出回收凭证。
        </p>
      </div>
      <div class="heading-actions">
        <span class="mock-pill"><el-icon><Cpu /></el-icon>Mock 角色</span>
        <el-button class="btn-soft" @click="loadOrders">
          <el-icon><Refresh /></el-icon>
          刷新
        </el-button>
      </div>
    </div>

    <div v-if="successResult" class="receive-success">
      <span class="receive-success-icon"><el-icon><CircleCheckFilled /></el-icon></span>
      <div>
        <strong>接收确认成功</strong>
        <p>
          订单 <b class="mono">{{ successResult.orderNo }}</b> 已进入
          <b>ReceivedByRecycler</b>，并追加 RECEIVED_BY_RECYCLER 事件。居民端现在可以导出凭证。
        </p>
      </div>
      <StatusChip :status="successResult.status" />
    </div>

    <div class="recycler-summary">
      <div class="recycler-stat">
        <span class="recycler-stat-icon"><el-icon><Sort /></el-icon></span>
        <div><small>待接收批次订单</small><strong>{{ orders.length }}</strong></div>
      </div>
      <div class="recycler-stat">
        <span class="recycler-stat-icon green"><el-icon><Box /></el-icon></span>
        <div><small>待接收设备件数</small><strong>{{ totalQuantity }}</strong></div>
      </div>
      <div class="recycler-card-note">
        <span class="note-line"></span>
        <div>
          <strong>没有真实处置能力？</strong>
          <p>本页面只完成“确认接收并留痕”的教学演示闭环，不声称具备真实拆解或数据销毁资质。</p>
        </div>
      </div>
    </div>

    <div v-loading="loading" class="recycler-area">
      <div v-if="orders.length === 0 && !loading" class="surface empty-state">
        <span class="empty-icon"><el-icon><Finished /></el-icon></span>
        <h3>暂无待接收订单</h3>
        <p>站点填写批次号出站后，订单会进入 Outbound 并出现在这里。</p>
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
.mock-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 10px;
  border: 1px solid #d5e7e3;
  border-radius: 999px;
  background: #f6fbfa;
  color: #64817b;
  font-size: 10px;
  font-weight: 650;
}

.receive-success {
  display: flex;
  align-items: center;
  gap: 13px;
  margin-bottom: 16px;
  padding: 14px 16px;
  border: 1px solid #bfe6d8;
  border-radius: 14px;
  background: linear-gradient(135deg, #f7fffc, #eefbf7);
}

.receive-success-icon {
  display: grid;
  width: 38px;
  height: 38px;
  place-items: center;
  border-radius: 11px;
  background: #d5f2e7;
  color: #19865f;
  font-size: 20px;
}

.receive-success > div {
  flex: 1;
}

.receive-success strong {
  display: block;
  margin-bottom: 2px;
  color: #145a47;
  font-size: 13px;
}

.receive-success p {
  margin: 0;
  color: #708d86;
  font-size: 11px;
}

.receive-success p b {
  color: #365f56;
}

.recycler-summary {
  display: flex;
  align-items: stretch;
  gap: 13px;
  margin-bottom: 16px;
}

.recycler-stat {
  display: flex;
  min-width: 220px;
  align-items: center;
  gap: 11px;
  padding: 13px 15px;
  border: 1px solid rgba(220, 232, 229, 0.8);
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.76);
}

.recycler-stat-icon {
  display: grid;
  width: 33px;
  height: 33px;
  place-items: center;
  border-radius: 10px;
  background: #edf2ff;
  color: #4d68be;
  font-size: 16px;
}

.recycler-stat-icon.green {
  background: #e8f8f1;
  color: #1a8761;
}

.recycler-stat div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.recycler-stat small {
  color: #859b96;
  font-size: 10px;
}

.recycler-stat strong {
  color: var(--et-green-950);
  font-size: 19px;
  line-height: 1;
}

.recycler-card-note {
  display: flex;
  flex: 1;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  border: 1px solid #f0e5d1;
  border-radius: 14px;
  background: #fffdf8;
}

.note-line {
  align-self: stretch;
  width: 3px;
  border-radius: 4px;
  background: #e4c594;
}

.recycler-card-note strong {
  display: block;
  margin-bottom: 3px;
  color: #856233;
  font-size: 11px;
}

.recycler-card-note p {
  margin: 0;
  color: #ab8c61;
  font-size: 10px;
  line-height: 1.5;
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
  background: #f2f0ff;
  color: #6350b6;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 8px;
  font-weight: 700;
  letter-spacing: 0.05em;
}

.recycler-no {
  color: #125d55;
  font-size: 15px;
  font-weight: 700;
}

.recycler-time {
  color: #9fb1ad;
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
  color: #94a8a4;
  font-size: 9px;
}

.recycler-col > strong {
  display: block;
  color: #3d5d56;
  font-size: 11px;
  font-weight: 650;
}

.recycler-col > small {
  display: block;
  margin-top: 3px;
  color: #98aaa7;
  font-size: 9px;
}

.recycler-col > small.mono,
.recycler-col > strong.mono {
  font-family: "Cascadia Code", Consolas, monospace;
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
  background: #fafdfc;
  color: #41615a;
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
  color: #94a7a3;
  font-size: 9px;
}

.recycler-hint .el-icon {
  color: #85b8af;
}
</style>
