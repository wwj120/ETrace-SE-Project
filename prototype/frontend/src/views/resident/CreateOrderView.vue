<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { orderApi } from '@/api'
import { useMetaStore } from '@/stores/meta'
import type { Category, Slot } from '@/types'
import { RISK_LABELS } from '@/utils/format'

const router = useRouter()
const metaStore = useMetaStore()

const submitting = ref(false)
const itemSeed = ref(2)

const form = reactive({
  zoneId: '',
  slotDate: '',
  slotCode: '',
  addressText: '',
  phone: '',
  items: [
    { key: 1, categoryId: '', quantity: 1 },
    { key: 2, categoryId: '', quantity: 1 },
  ],
})

const meta = computed(() => metaStore.data)
const zones = computed(() => meta.value?.zones ?? [])
const categories = computed(() => meta.value?.categories ?? [])

const zoneSlots = computed(() =>
  (meta.value?.slots ?? []).filter((slot) => !form.zoneId || slot.zoneId === form.zoneId),
)

const dateOptions = computed(() => {
  if (!form.zoneId) return []
  return [...new Set(zoneSlots.value.map((slot) => slot.slotDate))].sort()
})

const slotOptions = computed(() => {
  if (!form.zoneId || !form.slotDate) return []
  return zoneSlots.value
    .filter((slot) => slot.slotDate === form.slotDate)
    .sort((a, b) => a.startTime.localeCompare(b.startTime))
})

watch(
  () => form.zoneId,
  () => {
    if (!form.zoneId) return
    if (!dateOptions.value.includes(form.slotDate)) {
      form.slotDate = dateOptions.value[0] ?? ''
      form.slotCode = ''
    }
    if (!slotOptions.value.some((slot) => slot.slotCode === form.slotCode)) {
      form.slotCode = ''
    }
  },
)

watch(
  () => form.slotDate,
  () => {
    if (!slotOptions.value.some((slot) => slot.slotCode === form.slotCode)) {
      form.slotCode = ''
    }
  },
)

const selectedZone = computed(() => zones.value.find((zone) => zone.id === form.zoneId))
const selectedSlot = computed(() => slotOptions.value.find((slot) => slot.slotCode === form.slotCode))
const selectedItems = computed(() =>
  form.items
    .map((row) => {
      const category = categories.value.find((item) => item.id === row.categoryId)
      return category ? { ...row, category } : null
    })
    .filter((row): row is { key: number; categoryId: string; quantity: number; category: Category } =>
      Boolean(row),
    ),
)
const hasHighRisk = computed(() =>
  selectedItems.value.some((item) => item.category.riskLevel === 'HIGH'),
)
const totalQuantity = computed(() =>
  selectedItems.value.reduce((total, item) => total + item.quantity, 0),
)

const zoneReady = computed(() => Boolean(form.zoneId))

function categoryLabel(category: Category): string {
  return `${category.name} [${RISK_LABELS[category.riskLevel]}]`
}

function slotLabel(slot: Slot): string {
  const remaining = slot.remaining <= 0 ? '已满' : `余${slot.remaining}`
  return `${slot.slotCode}（${remaining}）`
}

function isCategoryDisabled(category: Category, rowIndex: number): boolean {
  if (!category.enabled) return true
  if (category.riskLevel === 'FORBIDDEN') return true
  return form.items.some((row, index) => index !== rowIndex && row.categoryId === category.id)
}

function addItemRow() {
  form.items.push({ key: itemSeed.value++, categoryId: '', quantity: 1 })
}

function removeItemRow(index: number) {
  if (form.items.length <= 1) return
  form.items.splice(index, 1)
}

function fillDemoData() {
  const zone = zones.value.find((item) => item.id === 'zone-a') ?? zones.value[0]
  if (!zone) {
    ElMessage.warning('演示数据尚未加载，请稍后再试')
    return
  }
  const dates = [...new Set(meta.value?.slots.filter((slot) => slot.zoneId === zone.id).map((slot) => slot.slotDate) ?? [])].sort()
  const date = dates[0] ?? ''
  const slots = (meta.value?.slots ?? []).filter(
    (slot) => slot.zoneId === zone.id && slot.slotDate === date,
  )
  const slot = slots.find((item) => item.remaining > 0) ?? slots[0]
  const phone = categories.value.find((item) => item.code === 'PHONE')
  const appliance = categories.value.find((item) => item.code === 'APPLIANCE')

  form.zoneId = zone.id
  form.slotDate = date
  form.slotCode = slot?.slotCode ?? ''
  form.addressText = '山东省济南市历下区泉城路 88 号 3 单元 502'
  form.phone = '13812345678'
  form.items = [
    { key: itemSeed.value++, categoryId: phone?.id ?? '', quantity: 1 },
    { key: itemSeed.value++, categoryId: appliance?.id ?? '', quantity: 1 },
  ]
  ElMessage.success('已填入主路径演示数据，可直接提交')
}

function validate(): boolean {
  if (!form.zoneId) {
    ElMessage.warning('请先选择服务区（BR-11 必填）')
    return false
  }
  if (!form.slotDate || !form.slotCode) {
    ElMessage.warning('请选择预约日期与时段')
    return false
  }
  if (!form.addressText.trim()) {
    ElMessage.warning('请填写上门地址')
    return false
  }
  if (!/^1\d{10}$/.test(form.phone)) {
    ElMessage.warning('请填写 11 位手机号（演示数据）')
    return false
  }
  const validItems = form.items.filter((row) => row.categoryId && row.quantity > 0)
  if (validItems.length === 0) {
    ElMessage.warning('至少选择一个回收品类')
    return false
  }
  const forbidden = validItems.some((row) => {
    const category = categories.value.find((item) => item.id === row.categoryId)
    return category?.riskLevel === 'FORBIDDEN'
  })
  if (forbidden) {
    ElMessage.warning('禁收品类不能提交预约')
    return false
  }
  return true
}

async function submit() {
  if (!validate()) return
  submitting.value = true
  try {
    const order = await orderApi.create({
      zoneId: form.zoneId,
      slotDate: form.slotDate,
      slotCode: form.slotCode,
      addressText: form.addressText.trim(),
      phone: form.phone,
      items: form.items
        .filter((row) => row.categoryId && row.quantity > 0)
        .map((row) => ({ categoryId: row.categoryId, quantity: row.quantity })),
    })
    await metaStore.load(true)
    ElMessage.success(`预约创建成功：${order.orderNo}`)
    router.push({ name: 'resident-orders', query: { created: order.orderNo } })
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  metaStore.load().catch(() => undefined)
})
</script>

<template>
  <div class="page-container fade-up">
    <div class="page-heading compact">
      <div>
        <span class="eyebrow">Resident · New Pickup</span>
        <h1 class="page-title">新建上门回收预约</h1>
        <p class="page-subtitle">
          选择服务区与时段，让我们安排回收员上门核验。含数据设备会在派单后触发风险知情确认。
        </p>
      </div>
      <div class="heading-actions">
        <span class="route-badge">6 步主路径 · 第 1 步</span>
        <el-button class="btn-soft" data-testid="fill-demo" @click="fillDemoData">
          <el-icon><MagicStick /></el-icon>
          演示数据填充
        </el-button>
      </div>
    </div>

    <div class="create-grid">
      <section class="surface surface-pad form-card">
        <div class="step-head">
          <div class="step-number">01</div>
          <div>
            <h2 class="section-title">服务区与时段</h2>
            <p class="section-note">BR-11：必须显式选择服务区；系统以所选服务区校验时段容量。</p>
          </div>
          <span class="required-badge">必填</span>
        </div>

        <div class="field-row single">
          <label class="field-label" for="zone">
            服务区 <span class="required">*</span>
          </label>
          <el-select
            id="zone"
            v-model="form.zoneId"
            data-testid="zone-select"
            size="large"
            placeholder="请选择服务区（必填，不选不可提交）"
            class="full-width"
          >
            <template #prefix><el-icon><Location /></el-icon></template>
            <el-option
              v-for="zone in zones"
              :key="zone.id"
              :label="zone.name"
              :value="zone.id"
            >
              <div class="zone-option">
                <span>{{ zone.name }}</span>
                <small>{{ zone.description }}</small>
              </div>
            </el-option>
          </el-select>
        </div>

        <div class="field-row two">
          <div>
            <label class="field-label" for="slot-date">预约日期 <span class="required">*</span></label>
            <el-select
              id="slot-date"
              v-model="form.slotDate"
              data-testid="date-select"
              size="large"
              placeholder="请先选择服务区"
              class="full-width"
              :disabled="!form.zoneId"
            >
              <template #prefix><el-icon><Calendar /></el-icon></template>
              <el-option v-for="date in dateOptions" :key="date" :label="date" :value="date" />
            </el-select>
          </div>
          <div>
            <label class="field-label" for="slot-code">上门时段 <span class="required">*</span></label>
            <el-select
              id="slot-code"
              v-model="form.slotCode"
              data-testid="slot-select"
              size="large"
              placeholder="请选择时段"
              class="full-width"
              :disabled="!form.slotDate"
            >
              <template #prefix><el-icon><Clock /></el-icon></template>
              <el-option
                v-for="slot in slotOptions"
                :key="slot.id"
                :label="slotLabel(slot)"
                :value="slot.slotCode"
                :disabled="slot.remaining <= 0"
              />
            </el-select>
          </div>
        </div>

        <div class="section-separator"></div>

        <div class="step-head">
          <div class="step-number">02</div>
          <div>
            <h2 class="section-title">上门信息</h2>
            <p class="section-note">地址仅作为上门备注，不参与服务区判定；手机号在列表与详情中自动脱敏。</p>
          </div>
        </div>

        <div class="field-row two">
          <div>
            <label class="field-label" for="address">上门地址 <span class="required">*</span></label>
            <el-input
              id="address"
              v-model="form.addressText"
              data-testid="address-input"
              size="large"
              placeholder="街道、门牌号、单元房号"
              maxlength="120"
            >
              <template #prefix><el-icon><House /></el-icon></template>
            </el-input>
          </div>
          <div>
            <label class="field-label" for="phone">联系电话 <span class="required">*</span></label>
            <el-input
              id="phone"
              v-model="form.phone"
              data-testid="phone-input"
              size="large"
              placeholder="演示用 11 位手机号"
              maxlength="11"
            >
              <template #prefix><el-icon><Iphone /></el-icon></template>
            </el-input>
          </div>
        </div>

        <div class="section-separator"></div>

        <div class="step-head">
          <div class="step-number">03</div>
          <div>
            <h2 class="section-title">品类明细</h2>
            <p class="section-note">可动态增删品类；高风险品类将在派单后要求居民完成知情确认。</p>
          </div>
        </div>

        <div class="item-list">
          <div v-for="(row, index) in form.items" :key="row.key" class="item-row">
            <span class="item-index mono">{{ String(index + 1).padStart(2, '0') }}</span>
            <el-select
              v-model="row.categoryId"
              :data-testid="`category-select-${index}`"
              size="large"
              placeholder="选择回收品类"
              class="item-category"
            >
              <el-option
                v-for="category in categories"
                :key="category.id"
                :label="categoryLabel(category)"
                :value="category.id"
                :disabled="isCategoryDisabled(category, index)"
              />
            </el-select>
            <el-input-number
              v-model="row.quantity"
              :data-testid="`quantity-input-${index}`"
              :min="1"
              :max="20"
              :controls="true"
              size="large"
              class="item-quantity"
            />
            <button
              type="button"
              class="remove-row"
              :disabled="form.items.length <= 1"
              title="移除此行"
              @click="removeItemRow(index)"
            >
              <el-icon><CircleClose /></el-icon>
            </button>
          </div>
        </div>

        <button type="button" class="add-row" data-testid="add-item" @click="addItemRow">
          <el-icon><Plus /></el-icon>
          添加品类
        </button>

        <div class="form-footer">
          <div class="form-hint">
            <el-icon><Lock /></el-icon>
            <span>提交后订单直接进入 <b>Scheduled</b>（没有 Created 中间态）</span>
          </div>
          <el-button
            type="primary"
            size="large"
            :loading="submitting"
            :disabled="!zoneReady"
            data-testid="submit-order"
            @click="submit"
          >
            提交预约
            <el-icon class="el-icon--right"><Right /></el-icon>
          </el-button>
        </div>
      </section>

      <aside class="side-column">
        <section class="surface surface-pad summary-card">
          <div class="section-head">
            <div>
              <span class="section-kicker">Live Preview</span>
              <h2 class="section-title">本次预约</h2>
            </div>
            <span class="preview-pill">实时预览</span>
          </div>

          <div class="preview-block">
            <div class="preview-row">
              <span class="preview-label">服务区</span>
              <span class="preview-value" :class="{ empty: !selectedZone }">
                {{ selectedZone?.name ?? '等待选择服务区' }}
              </span>
            </div>
            <div class="preview-row">
              <span class="preview-label">预约时段</span>
              <span class="preview-value" :class="{ empty: !selectedSlot }">
                {{ form.slotDate || '—' }} {{ selectedSlot?.slotCode ?? '' }}
              </span>
            </div>
            <div class="preview-row">
              <span class="preview-label">可达容量</span>
              <span v-if="selectedSlot" class="capacity-text">
                余 {{ selectedSlot.remaining }} / {{ selectedSlot.capacity }}
              </span>
              <span v-else class="preview-value empty">—</span>
            </div>
            <div class="preview-row">
              <span class="preview-label">联系电话</span>
              <span class="preview-value" :class="{ empty: !form.phone }">
                {{ form.phone || '等待填写' }}
              </span>
            </div>
            <div class="preview-address">
              <span class="preview-label">上门地址</span>
              <p :class="{ empty: !form.addressText }">{{ form.addressText || '等待填写上门地址' }}</p>
            </div>
          </div>

          <div class="preview-items">
            <div class="preview-items-head">
              <span>品类</span>
              <span>{{ totalQuantity }} 件</span>
            </div>
            <div v-if="selectedItems.length === 0" class="preview-empty">
              <el-icon><Box /></el-icon>
              还没有选择品类
            </div>
            <div v-for="item in selectedItems" :key="item.key" class="preview-item">
              <span class="preview-item-name">
                {{ item.category.name }}
                <span class="risk-badge" :class="item.category.riskLevel.toLowerCase()">
                  {{ RISK_LABELS[item.category.riskLevel] }}
                </span>
              </span>
              <span class="mono">×{{ item.quantity }}</span>
            </div>
          </div>

          <div class="gate-note" :class="{ active: hasHighRisk }">
            <div class="gate-icon">
              <el-icon><WarningFilled /></el-icon>
            </div>
            <div>
              <strong>{{ hasHighRisk ? '已选中高风险含数据设备' : '风险门禁提示' }}</strong>
              <p v-if="hasHighRisk">
                派单后需先完成风险知情确认；否则回收员点击“揽收完成”时，后端 RiskGate 将返回
                <b>409 RISK_GATE_BLOCKED</b>。
              </p>
              <p v-else>
                选择手机、笔记本等高风险品类后，系统将提示居民完成数据残留风险确认。
              </p>
            </div>
          </div>

          <div class="preview-status">
            <span class="status-dot"></span>
            提交后状态：<b>Scheduled · 待派单</b>
          </div>
        </section>

        <section class="surface surface-pad next-card">
          <span class="section-kicker">After Submit</span>
          <h2 class="section-title">提交之后会发生什么？</h2>
          <ol class="next-steps">
            <li>
              <span class="next-num">02</span>
              <div><strong>管理员派单</strong><small>选择 collector1，状态变为 Assigned</small></div>
            </li>
            <li>
              <span class="next-num">03</span>
              <div><strong>居民确认现场交接</strong><small>写入 residentConfirmedAt</small></div>
            </li>
            <li>
              <span class="next-num">04</span>
              <div><strong>高风险知情确认</strong><small>版本 v1.0，写入追加事件</small></div>
            </li>
            <li>
              <span class="next-num">05</span>
              <div><strong>回收员揽收</strong><small>后端校验通过后进入 Collected</small></div>
            </li>
          </ol>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.route-badge {
  display: inline-flex;
  align-items: center;
  padding: 6px 11px;
  border: 1px solid #d2e8e3;
  border-radius: 999px;
  background: #f4fbf9;
  color: #168173;
  font-size: 11px;
  font-weight: 700;
  white-space: nowrap;
}

.create-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.6fr) minmax(360px, 0.78fr);
  gap: 22px;
  align-items: start;
}

.form-card {
  padding: 25px 28px 22px;
}

.step-head {
  display: flex;
  align-items: center;
  gap: 13px;
  margin-bottom: 16px;
}

.step-head > div:nth-child(2) {
  flex: 1;
}

.step-number {
  display: grid;
  width: 34px;
  height: 34px;
  place-items: center;
  border: 1px solid #cfe8e3;
  border-radius: 10px;
  background: #f0faf7;
  color: #0f766e;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 11px;
  font-weight: 700;
}

.required {
  color: #d92d20;
}

.required-badge {
  padding: 3px 8px;
  border-radius: 6px;
  background: #fff5e8;
  color: #b15c03;
  font-size: 10px;
  font-weight: 700;
}

.field-row {
  display: grid;
  gap: 15px;
}

.field-row.two {
  grid-template-columns: 1fr 1fr;
}

.field-row.single {
  margin-bottom: 15px;
}

.field-label {
  display: block;
  margin-bottom: 7px;
  color: var(--et-ink-soft);
  font-size: 12px;
  font-weight: 650;
}

.field-label .required {
  margin-left: 2px;
}

.full-width {
  width: 100%;
}

.zone-option {
  display: flex;
  width: 100%;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
}

.zone-option small {
  color: #9aada9;
  font-size: 11px;
}

.section-separator {
  height: 1px;
  margin: 22px 0 20px;
  background: var(--et-line-soft);
}

.item-list {
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.item-row {
  display: flex;
  align-items: center;
  gap: 9px;
}

.item-index {
  width: 24px;
  color: #a0b6b1;
  font-size: 10px;
}

.item-category {
  flex: 1;
}

.item-quantity {
  width: 128px;
}

.item-quantity :deep(.el-input-number__decrease),
.item-quantity :deep(.el-input-number__increase) {
  background: #f4faf8;
}

.remove-row {
  display: grid;
  width: 34px;
  height: 34px;
  place-items: center;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: #a8bbb7;
  cursor: pointer;
  font-size: 18px;
  transition: all 0.18s ease;
}

.remove-row:hover {
  background: #fff2f0;
  color: #cc3d32;
}

.remove-row:disabled {
  cursor: not-allowed;
  opacity: 0.25;
}

.add-row {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  margin-top: 11px;
  padding: 8px 13px;
  border: 1px dashed #b9dcd6;
  border-radius: 9px;
  background: #f8fcfb;
  color: var(--et-green-700);
  cursor: pointer;
  font-size: 12px;
  font-weight: 650;
  transition: all 0.18s ease;
}

.add-row:hover {
  border-color: var(--et-green-500);
  background: #eefaf7;
}

.form-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  margin-top: 22px;
  padding-top: 18px;
  border-top: 1px solid var(--et-line-soft);
}

.form-hint {
  display: flex;
  align-items: center;
  gap: 7px;
  color: #829793;
  font-size: 11px;
}

.form-hint .el-icon {
  color: #84bdb3;
}

.form-hint b {
  color: #48746c;
  font-weight: 700;
}

.side-column {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.summary-card {
  position: relative;
  overflow: hidden;
}

.summary-card::before {
  content: "";
  position: absolute;
  right: -80px;
  top: -80px;
  width: 190px;
  height: 190px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(32, 169, 156, 0.12), transparent 66%);
  pointer-events: none;
}

.preview-pill {
  padding: 3px 8px;
  border-radius: 999px;
  background: #edf9f6;
  color: #1b8a79;
  font-size: 10px;
  font-weight: 700;
}

.preview-block {
  padding: 4px 0 2px;
  border-top: 1px solid var(--et-line-soft);
  border-bottom: 1px solid var(--et-line-soft);
}

.preview-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 18px;
  padding: 7px 0;
}

.preview-label {
  color: var(--et-muted);
  font-size: 11px;
}

.preview-value {
  color: var(--et-ink);
  font-size: 12px;
  font-weight: 650;
  text-align: right;
}

.preview-value.empty,
.preview-address p.empty {
  color: #a6b8b4;
  font-weight: 500;
}

.capacity-text {
  padding: 2px 7px;
  border-radius: 6px;
  background: #effaf5;
  color: #16815b;
  font-size: 11px;
  font-weight: 700;
}

.preview-address {
  padding-top: 7px;
}

.preview-address p {
  margin: 5px 0 0;
  color: var(--et-ink);
  font-size: 12px;
  font-weight: 600;
  line-height: 1.55;
}

.preview-items {
  padding: 15px 0 6px;
}

.preview-items-head {
  display: flex;
  justify-content: space-between;
  margin-bottom: 8px;
  color: #8ba09c;
  font-size: 10px;
  font-weight: 650;
  letter-spacing: 0.06em;
  text-transform: uppercase;
}

.preview-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 7px 0;
  border-bottom: 1px dashed var(--et-line-soft);
  font-size: 12px;
}

.preview-item:last-child {
  border-bottom: 0;
}

.preview-item-name {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
  font-weight: 600;
}

.preview-empty {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 8px 0;
  color: #a1b4b0;
  font-size: 12px;
}

.gate-note {
  display: flex;
  gap: 10px;
  margin-top: 9px;
  padding: 12px;
  border: 1px solid #f0e2c8;
  border-radius: 11px;
  background: #fffaf2;
}

.gate-note.active {
  border-color: #f3cba9;
  background: #fff6ed;
}

.gate-icon {
  display: grid;
  flex: 0 0 auto;
  width: 27px;
  height: 27px;
  place-items: center;
  border-radius: 8px;
  background: #ffedcf;
  color: #c27609;
  font-size: 14px;
}

.gate-note strong {
  display: block;
  margin: 1px 0 4px;
  color: #915008;
  font-size: 11px;
}

.gate-note p {
  margin: 0;
  color: #a26b2d;
  font-size: 10px;
  line-height: 1.6;
}

.gate-note p b {
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 9px;
}

.preview-status {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--et-line-soft);
  color: #8da29e;
  font-size: 10px;
}

.preview-status b {
  color: #486a63;
  font-weight: 700;
}

.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #8fa9a4;
}

.next-card {
  padding-bottom: 20px;
}

.next-steps {
  display: flex;
  flex-direction: column;
  gap: 13px;
  margin: 16px 0 0;
  padding: 0;
  list-style: none;
}

.next-steps li {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.next-num {
  display: grid;
  flex: 0 0 auto;
  width: 24px;
  height: 24px;
  place-items: center;
  border-radius: 7px;
  background: #f0faf7;
  color: #138275;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 9px;
  font-weight: 700;
}

.next-steps strong {
  display: block;
  margin-bottom: 2px;
  color: var(--et-ink);
  font-size: 11px;
}

.next-steps small {
  color: #91a6a2;
  font-size: 10px;
  line-height: 1.5;
}

@media (max-width: 1280px) {
  .create-grid {
    grid-template-columns: minmax(0, 1fr) 380px;
  }
  .form-card {
    padding: 20px;
  }
  .item-quantity {
    width: 110px;
  }
}
</style>
