<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { orderApi } from '@/api'
import { useMetaStore } from '@/stores/meta'
import type { Category } from '@/types'
import { RISK_LABELS } from '@/utils/format'

const router = useRouter()
const metaStore = useMetaStore()

const submitting = ref(false)
const itemSeed = ref(3)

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
  return [...new Set(zoneSlots.value.map((slot) => slot.slotDate))].sort()
})

const slotOptions = computed(() => {
  if (!form.zoneId || !form.slotDate) return []
  return zoneSlots.value
    .filter((slot) => slot.slotDate === form.slotDate)
    .sort((a, b) => a.startTime.localeCompare(b.startTime))
})

const calendarMonth = computed(() => {
  const first = dateOptions.value[0]
  if (!first || !dateOptions.value.every((date) => date.slice(0, 7) === first.slice(0, 7))) return ''
  return `${first.slice(0, 4)} 年 ${Number(first.slice(5, 7))} 月`
})

const weekday = new Intl.DateTimeFormat('zh-CN', { weekday: 'short' })
const days = computed(() => dateOptions.value.map((date) => ({
  date,
  label: weekday.format(new Date(date + 'T00:00:00')),
  available: zoneSlots.value.some((slot) => slot.slotDate === date && slot.remaining > 0),
})))

watch([() => form.zoneId, days], () => {
  if (!form.zoneId || days.value.some((day) => day.date === form.slotDate && day.available)) return
  form.slotDate = days.value.find((day) => day.available)?.date ?? ''
})

watch(slotOptions, (slots) => {
  if (!slots.some((slot) => slot.slotCode === form.slotCode && slot.remaining > 0)) {
    form.slotCode = ''
  }
})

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
  selectedItems.value.reduce((total, item) => total + (item.quantity || 0), 0),
)

const zoneReady = computed(() => Boolean(selectedZone.value && form.slotDate))
const trimmedAddress = computed(() => form.addressText.trim())
const validPhone = computed(() => /^1\d{10}$/.test(form.phone))
const orderItems = computed(() =>
  form.items
    .filter((row) => row.categoryId && row.quantity > 0)
    .map((row) => ({ categoryId: row.categoryId, quantity: row.quantity })),
)
const hasForbiddenItems = computed(() =>
  selectedItems.value.some((row) => row.quantity > 0 && row.category.riskLevel === 'FORBIDDEN'),
)
const formSections = computed(() => [
  Boolean(selectedZone.value && selectedSlot.value && selectedSlot.value.remaining > 0),
  Boolean(trimmedAddress.value && validPhone.value),
  orderItems.value.length > 0 && orderItems.value.length === selectedItems.value.length && !hasForbiddenItems.value,
])
const completedSections = computed(() => formSections.value.filter(Boolean).length)

function categoryLabel(category: Category): string {
  return `${category.name} [${RISK_LABELS[category.riskLevel]}]`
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
  const slot = meta.value?.slots.find((item) => item.zoneId === zone.id && item.remaining > 0)
  if (!slot) {
    ElMessage.warning('当前演示服务区已约满，请选择其他服务区')
    return
  }
  const phone = categories.value.find((item) => item.code === 'PHONE')
  const appliance = categories.value.find((item) => ['APPLIANCE', 'SMALL_APPLIANCE'].includes(item.code))

  form.zoneId = zone.id
  form.slotDate = slot.slotDate
  form.slotCode = slot.slotCode
  form.addressText = '山东省济南市历下区泉城路 88 号 3 单元 502'
  form.phone = '13812345678'
  form.items = [
    { key: itemSeed.value++, categoryId: phone?.id ?? '', quantity: 1 },
    { key: itemSeed.value++, categoryId: appliance?.id ?? '', quantity: 1 },
  ]
}

function validate(): boolean {
  if (!form.zoneId) {
    ElMessage.warning('请先选择服务区')
    return false
  }
  if (!selectedSlot.value || selectedSlot.value.remaining <= 0) {
    ElMessage.warning('请选择预约日期与时段')
    return false
  }
  if (!trimmedAddress.value) {
    ElMessage.warning('请填写上门地址')
    return false
  }
  if (!validPhone.value) {
    ElMessage.warning('请填写 11 位手机号（演示数据）')
    return false
  }
  if (selectedItems.value.some((item) => !item.quantity)) {
    ElMessage.warning('请填写已选品类的数量')
    return false
  }
  if (orderItems.value.length === 0) {
    ElMessage.warning('至少选择一个回收品类')
    return false
  }
  if (hasForbiddenItems.value) {
    ElMessage.warning('禁收品类不能提交预约')
    return false
  }
  return true
}

async function submit() {
  if (submitting.value || !validate()) return
  submitting.value = true
  try {
    const order = await orderApi.create({
      zoneId: form.zoneId,
      slotDate: form.slotDate,
      slotCode: form.slotCode,
      addressText: trimmedAddress.value,
      phone: form.phone,
      items: orderItems.value,
    })
    await router.push({ name: 'resident-orders', query: { created: order.orderNo } })
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  metaStore.load(true).catch(() => undefined)
})
</script>

<template>
  <div class="page-container">
    <div class="page-heading compact booking-heading">
      <div>
        <h1 class="page-title">预约上门回收</h1>
      </div>
      <div class="heading-actions">
        <el-button class="btn-soft" data-testid="fill-demo" @click="fillDemoData">
          <el-icon><MagicStick /></el-icon>
          填入示例
        </el-button>
      </div>
    </div>

    <div class="create-grid">
      <section class="surface surface-pad form-card">
        <div class="step-head">
          <span class="step-number" :class="{ complete: formSections[0] }" aria-hidden="true">
            <el-icon v-if="formSections[0]"><CircleCheck /></el-icon>
            <template v-else>1</template>
          </span>
          <div>
            <h2 class="section-title">服务区与时段</h2>
          </div>
        </div>

        <div class="booking-choice" role="group" aria-label="服务区" data-testid="zone-select">
          <button
            v-for="zone in zones"
            :key="zone.id"
            type="button"
            class="choice zone"
            :aria-pressed="form.zoneId === zone.id"
            @click="form.zoneId = zone.id"
          >
            <el-icon><Location /></el-icon>
            <span>{{ zone.name }}<small v-if="zone.description">{{ zone.description }}</small></span>
            <el-icon v-if="form.zoneId === zone.id" class="zone-check"><CircleCheckFilled /></el-icon>
          </button>
        </div>

        <div v-if="days.length" class="date-group">
          <div class="date-heading field-label">
            预约日期
            <span>{{ calendarMonth }}</span>
          </div>
          <div class="days" role="group" aria-label="预约日期" data-testid="date-select">
            <button
              v-for="day in days"
              :key="day.date"
              type="button"
              class="choice day"
              :aria-label="day.date + ' ' + day.label + (day.available ? '' : ' 已满')"
              :aria-pressed="form.slotDate === day.date"
              :disabled="!form.zoneId || !day.available"
              @click="form.slotDate = day.date"
            >
              <small>{{ day.available ? day.label : '已满' }}</small>
              <time :datetime="day.date" :class="{ 'day-number': calendarMonth }">
                {{ calendarMonth ? day.date.slice(8) : day.date.slice(5).replace('-', '/') }}
              </time>
            </button>
          </div>
        </div>

        <div v-if="slotOptions.length" class="slot-group">
          <span class="field-label">上门时段</span>
          <div class="booking-choice" role="group" aria-label="上门时段" data-testid="slot-select">
            <button
              v-for="slot in slotOptions"
              :key="slot.id"
              type="button"
              class="choice slot"
              :disabled="slot.remaining <= 0"
              :aria-pressed="form.slotCode === slot.slotCode"
              @click="form.slotCode = slot.slotCode"
            >
              {{ slot.slotCode }}
              <small>{{ slot.remaining > 0 ? '余 ' + slot.remaining + ' 个名额' : '已满' }}</small>
            </button>
          </div>
        </div>
        <p v-else class="section-note" role="status">
          {{ metaStore.loading ? '正在加载可约时段…' : !zones.length ? '暂无可选服务区' :
            !form.zoneId ? '先选服务区，再选日期和上门时段。' : '该服务区暂无可约时段，请切换服务区。' }}
        </p>

        <div class="section-separator"></div>

        <div class="step-head">
          <span class="step-number" :class="{ complete: formSections[1] }" aria-hidden="true">
            <el-icon v-if="formSections[1]"><CircleCheck /></el-icon>
            <template v-else>2</template>
          </span>
          <div>
            <h2 class="section-title">上门信息</h2>
            <p class="section-note">订单中仅显示手机号的前 3 位和后 4 位。</p>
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
              inputmode="tel"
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
          <span class="step-number" :class="{ complete: formSections[2] }" aria-hidden="true">
            <el-icon v-if="formSections[2]"><CircleCheck /></el-icon>
            <template v-else>3</template>
          </span>
          <div>
            <h2 class="section-title">品类明细</h2>
          </div>
        </div>

        <div class="item-list">
          <div v-for="(row, index) in form.items" :key="row.key" class="item-row">
            <span class="item-index mono">{{ String(index + 1).padStart(2, '0') }}</span>
            <el-select
              v-model="row.categoryId"
              :aria-label="'回收品类 ' + (index + 1)"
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
              :aria-label="'数量 ' + (index + 1)"
              :precision="0"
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
          <div class="form-progress" role="status">
            <span data-testid="booking-progress">已填写 {{ completedSections }} / {{ formSections.length }} 项</span>
            <div class="progress-markers" aria-hidden="true">
              <span v-for="(complete, index) in formSections" :key="index" :class="{ complete }"></span>
            </div>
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

      <aside>
        <section class="surface surface-pad booking-preview">
          <div class="preview-head">
            <div>
              <h2 class="section-title">本次预约</h2>
              <strong>{{ selectedSlot?.slotCode || '待选择时段' }}</strong>
              <span v-if="form.slotDate">{{ form.slotDate }}</span>
            </div>
            <span class="progress-ring" :style="{ '--progress': completedSections / formSections.length }"
              :aria-label="`已填写 ${completedSections} 项，共 ${formSections.length} 项`" role="img">
              <span>{{ completedSections }} / {{ formSections.length }}</span>
            </span>
          </div>

          <div class="preview-block">
            <div class="preview-row">
              <span class="preview-label">服务区</span>
              <span class="preview-value" :class="{ empty: !selectedZone }">
                {{ selectedZone?.name ?? '等待选择服务区' }}
              </span>
            </div>
            <div class="preview-row">
              <span class="preview-label">时段名额</span>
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

          <div v-if="hasHighRisk" class="gate-note">
            <div class="gate-icon">
              <el-icon><WarningFilled /></el-icon>
            </div>
            <div>
              <strong>含有个人数据的设备</strong>
              <p>派单后请完成风险确认，回收员才能揽收。</p>
            </div>
          </div>

          <div class="preview-status">
            <span class="status-dot"></span>
            提交后等待管理员派单
          </div>
        </section>

      </aside>
    </div>
  </div>
</template>

<style scoped>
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
  flex: 0 0 32px;
  height: 32px;
  place-items: center;
  border: 1px solid var(--et-line);
  border-radius: 8px;
  background: var(--et-brand-50);
  color: var(--et-brand-700);
  font-family: var(--et-font-mono);
  font-size: 13px;
  font-weight: 600;
  transition: color var(--et-motion-fast) var(--et-motion-ease),
    background-color var(--et-motion-fast) var(--et-motion-ease);
}

.step-number.complete {
  background: var(--et-success-soft);
  color: var(--et-success);
  font-size: 17px;
}

.required {
  color: var(--et-red);
}

.field-row {
  display: grid;
  gap: 15px;
}

.field-row.two {
  grid-template-columns: 1fr 1fr;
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

.booking-heading {
  flex-direction: row;
  align-items: center;
}

.booking-choice,
.days {
  display: grid;
  gap: 8px;
}

.booking-choice {
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 190px), 1fr));
}

.date-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.date-heading span {
  color: var(--et-muted);
  font-weight: 500;
}

.day-number {
  font-size: 16px;
}

.days {
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 4px;
  padding: 5px;
  border-radius: 16px;
  background: var(--et-data-muted);
  box-shadow: var(--et-inset);
}

.date-group,
.slot-group {
  margin-top: 16px;
}

.choice {
  display: flex;
  justify-content: center;
  align-items: center;
  flex-direction: column;
  min-width: 0;
  padding: 9px 4px;
  background: var(--et-white);
  border: 1px solid var(--et-line);
  border-radius: 12px;
  color: var(--et-ink);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  cursor: pointer;
  transition: background var(--et-motion-fast), border-color var(--et-motion-fast);
}

.choice small {
  display: block;
  color: var(--et-muted);
  font-size: 12px;
  font-weight: 450;
}

.choice:hover:enabled {
  border-color: var(--et-brand-500);
}

.choice[aria-pressed="true"] {
  border-color: var(--et-brand-600);
  background: var(--et-brand-50);
  color: var(--et-brand-800);
}

.choice:disabled {
  color: var(--et-muted);
  cursor: not-allowed;
  opacity: 0.76;
}

.zone {
  flex-direction: row;
  justify-content: flex-start;
  gap: 8px;
  text-align: left;
  padding: 12px;
}

.zone-check {
  margin-left: auto;
}

.day {
  border-color: transparent;
  background: transparent;
}

.day[aria-pressed="true"] {
  color: white;
  background: var(--et-ink);
  border-color: var(--et-ink);
  box-shadow: var(--et-raised);
}

.day:disabled {
  opacity: 1;
}

.day[aria-pressed="true"] small {
  color: var(--et-sky);
}

.slot-group .booking-choice {
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 126px), 1fr));
}

@media (min-width: 921px) and (min-height: 760px) {
  .create-grid aside {
    position: sticky;
    top: 90px;
  }
}

.booking-preview {
  overflow: hidden;
}

.preview-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin: -24px -24px 16px;
  background: var(--et-sky);
  padding: 22px 24px;
}

.preview-head h2 {
  font-size: 14px;
  font-weight: 550;
}

.preview-head strong {
  display: block;
  font-size: 26px;
  margin: 4px 0;
  letter-spacing: -0.03em;
}

.progress-ring {
  flex: 0 0 72px;
  height: 72px;
  border-radius: 50%;
  padding: 6px;
  background: conic-gradient(var(--et-ink) calc(var(--progress) * 1turn), #ffffff80 0);
}

.progress-ring span {
  display: grid;
  height: 100%;
  place-items: center;
  border-radius: 50%;
  background: var(--et-sky);
  font-weight: 650;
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
  color: var(--et-muted);
  font-size: 12px;
}

.item-category {
  flex: 1;
}

.item-quantity {
  width: 128px;
}

.item-quantity :deep(.el-input-number__decrease),
.item-quantity :deep(.el-input-number__increase) {
  background: var(--et-surface-muted);
}

.remove-row {
  display: grid;
  width: 34px;
  height: 34px;
  place-items: center;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--et-muted);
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
  border: 1px dashed var(--et-brand-200);
  border-radius: 9px;
  background: var(--et-brand-50);
  color: var(--et-brand-700);
  cursor: pointer;
  font-size: 12px;
  font-weight: 650;
  transition: all 0.18s ease;
}

.add-row:hover {
  border-color: var(--et-brand-500);
  background: var(--et-brand-50);
}

.form-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-top: 24px;
  padding-top: 16px;
  border-top: 1px solid var(--et-line-soft);
}

.form-progress {
  display: grid;
  gap: 8px;
  color: var(--et-muted);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.progress-markers {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 4px;
}

.progress-markers > span {
  height: 4px;
  border-radius: 4px;
  background: var(--et-line);
  transition: background-color var(--et-motion-fast) var(--et-motion-ease);
}

.progress-markers > span.complete {
  background: var(--et-brand-600);
}

.preview-block {
  padding: 4px 0 12px;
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
  font-size: 13px;
}

.preview-value {
  color: var(--et-ink);
  font-size: 12px;
  font-weight: 650;
  text-align: right;
}

.preview-value.empty,
.preview-address p.empty {
  color: var(--et-muted);
  font-weight: 500;
}

.capacity-text {
  padding: 2px 7px;
  border-radius: 6px;
  background: var(--et-brand-50);
  color: var(--et-ink-soft);
  font-size: 13px;
  font-weight: 700;
}

.preview-address {
  overflow-wrap: anywhere;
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
  color: var(--et-muted);
  font-size: 12px;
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
  color: var(--et-muted);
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

.gate-icon {
  display: grid;
  flex: 0 0 auto;
  width: 27px;
  height: 27px;
  place-items: center;
  border-radius: 8px;
  background: #ffedcf;
  color: var(--et-warning);
  font-size: 14px;
}

.gate-note strong {
  display: block;
  margin: 1px 0 4px;
  color: #915008;
  font-size: 13px;
}

.gate-note p {
  margin: 0;
  color: var(--et-warning);
  font-size: 12px;
  line-height: 1.6;
}

.preview-status {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--et-line-soft);
  color: var(--et-muted);
  font-size: 12px;
}

.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--et-brand-500);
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

@media (max-width: 920px) {
  .create-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 700px) {
  .preview-head {
    margin: -16px -16px 12px;
    padding: 16px;
  }
}

@media (max-width: 480px) {
  .booking-heading h1 {
    font-size: 21px;
  }

  .days {
    gap: 0;
    padding: 3px;
  }

  .day {
    font-size: clamp(10px, 3vw, 14px);
    padding: 8px 0;
  }

  .booking-choice {
    grid-template-columns: 1fr 1fr;
  }

  .zone {
    padding: 10px 6px;
    justify-content: center;
    font-size: 13px;
  }

  .zone .el-icon {
    display: none;
  }

  .zone small {
    font-size: 11px;
  }

  .slot-group .booking-choice {
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 5px;
  }

  .slot {
    font-size: clamp(11px, 3.2vw, 14px);
    padding-inline: 0;
  }

  .form-card {
    padding: 15px;
  }

  .field-row.two {
    grid-template-columns: minmax(0, 1fr);
  }

  .item-row {
    flex-wrap: wrap;
  }

  .item-category {
    flex: 1 0 calc(100% - 36px);
    min-width: 0;
  }

  .item-index {
    flex: 0 0 24px;
  }

  .item-quantity {
    margin-left: 33px;
  }
}
</style>
