<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElTable, ElTableColumn } from 'element-plus'
import 'element-plus/es/components/table/style/css'
import { adminApi } from '@/api'
import { useMetaStore } from '@/stores/meta'
import type { Category, RiskLevel, Slot } from '@/types'
import { RISK_LABELS } from '@/utils/format'

const riskLevels: RiskLevel[] = ['LOW', 'HIGH', 'FORBIDDEN']

const metaStore = useMetaStore()

const savingCategoryId = ref('')
const savingZoneId = ref('')
async function toggleZone(id: string, enabled: boolean) {
  savingZoneId.value = id
  try {
    await adminApi.updateZone(id, enabled)
    ElMessage.success(enabled ? '服务区已启用' : '已暂停该区新预约')
  } catch {
    // HTTP 统一错误提示
  } finally {
    await loadMeta()
    savingZoneId.value = ''
  }
}

const savingSlotId = ref('')
const zoneFilter = ref('all')
const dateFilter = ref('')
const slotCapacityDrafts = reactive<Record<string, number>>({})

const categories = computed<Category[]>(() => metaStore.data?.categories ?? [])
const slots = computed<Slot[]>(() => metaStore.data?.slots ?? [])
const zones = computed(() => metaStore.data?.zones ?? [])
const dates = computed(() => [...new Set(slots.value.map((slot) => slot.slotDate))].sort())

const filteredSlots = computed(() =>
  slots.value.filter(
    (slot) =>
      (zoneFilter.value === 'all' || slot.zoneId === zoneFilter.value) &&
      (!dateFilter.value || slot.slotDate === dateFilter.value),
  ),
)

watch(
  () => slots.value,
  (list) => {
    for (const slot of list) {
      if (slotCapacityDrafts[slot.id] === undefined) {
        slotCapacityDrafts[slot.id] = slot.capacity
      }
    }
    if (!dateFilter.value && dates.value.length > 0) {
      dateFilter.value = dates.value[0]
    }
  },
  { immediate: true },
)

function zoneName(zoneId: string) {
  return zones.value.find((zone) => zone.id === zoneId)?.name ?? zoneId
}

async function loadMeta() {
  try {
    await metaStore.load(true)
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  }
}

async function saveCategory(category: Category) {
  savingCategoryId.value = category.id
  try {
    await adminApi.updateCategory(category.id, {
      riskLevel: category.riskLevel,
      enabled: category.enabled,
    })
    ElMessage.success(`品类「${category.name}」配置已保存`)
  } catch {
    await metaStore.load(true).catch(() => undefined)
  } finally {
    savingCategoryId.value = ''
  }
}

async function saveSlot(slot: Slot) {
  const capacity = slotCapacityDrafts[slot.id]
  if (capacity === undefined) return
  savingSlotId.value = slot.id
  try {
    await adminApi.updateSlot(slot.id, capacity)
    ElMessage.success(`${slot.slotDate} ${slot.slotCode} 容量已更新为 ${capacity}`)
    await metaStore.load(true)
  } catch {
    const fresh = metaStore.data?.slots.find((item) => item.id === slot.id)
    if (fresh) slotCapacityDrafts[slot.id] = fresh.capacity
  } finally {
    savingSlotId.value = ''
  }
}

onMounted(() => {
  loadMeta().catch(() => undefined)
})
</script>

<template>
  <div class="page-container">
    <div class="page-heading compact">
      <div>
        <h1 class="page-title">基础配置</h1>
      </div>
      <div class="heading-actions">
        <el-button class="btn-soft" @click="loadMeta">
          <el-icon><Refresh /></el-icon>
          刷新配置
        </el-button>
      </div>
    </div>

    <dl class="status-summary" aria-label="配置概况">
      <div><dt>品类数量</dt><dd>{{ categories.length }}</dd></div>
      <div><dt>高风险品类</dt><dd>{{ categories.filter((item) => item.riskLevel === 'HIGH').length }}</dd></div>
      <div><dt>未来可配置时段</dt><dd>{{ slots.length }}</dd></div>
    </dl>

    <div class="config-stack">
      <section class="surface surface-pad config-card">
        <h2 class="section-title">服务区开放状态</h2>
        <p class="section-note">暂停后不再接受该区域的新预约，已有订单保留。</p>
        <div v-for="zone in zones" :key="zone.id" class="section-head">
          <span>{{ zone.name }}</span>
          <el-switch :aria-label="zone.name" :model-value="zone.enabled"
            :loading="savingZoneId === zone.id" :disabled="!!savingZoneId"
            @change="toggleZone(zone.id, !zone.enabled)" />
        </div>
      </section>
      <section class="surface surface-pad config-card">
        <div class="section-head config-head">
          <div>
            <h2 class="section-title">品类风险等级</h2>
            <p class="section-note">
              高风险品类需要居民确认。禁收和停用的品类无法预约。
            </p>
          </div>
          <span class="config-badge">即时生效</span>
        </div>

        <el-table :data="categories">
          <el-table-column label="品类" min-width="180">
            <template #default="{ row }">
              <div class="category-cell">
                <span class="category-icon"><el-icon><Box /></el-icon></span>
                <div>
                  <strong>{{ row.name }}</strong>
                  <small class="mono">{{ row.code }}</small>
                </div>
              </div>
            </template>
          </el-table-column>
          <!-- @vue-generic {Category} -->
          <el-table-column label="风险等级" min-width="180">
            <template #default="{ row }">
              <el-select
                v-model="row.riskLevel"
                size="small"
                class="risk-select"
                :loading="savingCategoryId === row.id"
                @change="saveCategory(row)"
              >
                <el-option
                  v-for="level in riskLevels"
                  :key="level"
                  :label="RISK_LABELS[level]"
                  :value="level"
                />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="风险含义" min-width="240">
            <template #default="{ row }">
              <span class="risk-meaning">
                {{
                  row.riskLevel === 'HIGH'
                    ? '含可存储用户数据，揽收前必须完成风险确认'
                    : row.riskLevel === 'LOW'
                      ? '不含数据存储风险，不触发风险门禁'
                      : '禁收品类，建单返回 400 FORBIDDEN_CATEGORY'
                }}
              </span>
            </template>
          </el-table-column>
          <!-- @vue-generic {Category} -->
          <el-table-column label="启用" width="100" align="center">
            <template #default="{ row }">
              <el-switch
                v-model="row.enabled"
                :loading="savingCategoryId === row.id"
                @change="saveCategory(row)"
              />
            </template>
          </el-table-column>
        </el-table>
      </section>

      <section class="surface surface-pad config-card">
        <div class="section-head config-head">
          <div>
            <h2 class="section-title">时段容量</h2>
            <p class="section-note">
              时段容量需大于或等于已占用名额。
            </p>
          </div>
          <div class="slot-filters">
            <el-select v-model="zoneFilter" size="small" class="filter-select">
              <el-option label="全部服务区" value="all" />
              <el-option v-for="zone in zones" :key="zone.id" :label="zone.name" :value="zone.id" />
            </el-select>
            <el-select v-model="dateFilter" size="small" placeholder="全部日期" class="filter-select">
              <el-option label="全部日期" value="" />
              <el-option v-for="date in dates" :key="date" :label="date" :value="date" />
            </el-select>
          </div>
        </div>

        <el-table :data="filteredSlots" max-height="440">
          <template #empty>
            <div class="empty-state compact-empty">
              <span class="empty-icon"><el-icon><Calendar /></el-icon></span>
              <h3>没有符合条件的时段</h3>
              <p>请调整服务区或日期筛选。</p>
            </div>
          </template>
          <el-table-column label="服务区" min-width="160">
            <template #default="{ row }">
              <span class="zone-name">{{ zoneName(row.zoneId) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="日期" width="120">
            <template #default="{ row }"><span class="mono date-text">{{ row.slotDate }}</span></template>
          </el-table-column>
          <el-table-column label="时段" width="130">
            <template #default="{ row }"><span class="mono slot-text">{{ row.slotCode }}</span></template>
          </el-table-column>
          <el-table-column label="已占用" width="86" align="center">
            <template #default="{ row }"><span class="used-count">{{ row.occupied }}</span></template>
          </el-table-column>
          <el-table-column label="容量" width="160">
            <template #default="{ row }">
              <el-input-number
                v-model="slotCapacityDrafts[row.id]"
                :min="row.occupied"
                :max="20"
                size="small"
                controls-position="right"
                class="capacity-input"
              />
            </template>
          </el-table-column>
          <el-table-column label="剩余" width="86" align="center">
            <template #default="{ row }">
              <span class="remaining" :class="{ full: row.remaining === 0 }">
                {{ Math.max(0, (slotCapacityDrafts[row.id] ?? row.capacity) - row.occupied) }}
              </span>
            </template>
          </el-table-column>
          <!-- @vue-generic {Slot} -->
          <el-table-column label="操作" width="100">
            <template #default="{ row }">
              <el-button
                type="primary"
                size="small"
                :loading="savingSlotId === row.id"
                :disabled="slotCapacityDrafts[row.id] === row.capacity"
                @click="saveSlot(row)"
              >
                保存
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>
    </div>

    <div class="config-note">
      <el-icon><InfoFilled /></el-icon>
      <p>
        配置接口属于前端补充的演示扩展：<b>PATCH /api/admin/categories/{id}</b> 与
        <b>PATCH /api/admin/slots/{id}</b>。核心契约未列出这两个写接口，联调时需与后端确认路径与权限。
      </p>
    </div>
  </div>
</template>

<style scoped>
.config-stack {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.config-card {
  padding: 20px 22px 16px;
}

.config-head {
  align-items: flex-start;
  margin-bottom: 12px;
}

.config-head .section-note {
  margin: 5px 0 0;
  font-size: 10px;
}

.config-head .section-title {
  margin-bottom: 0;
}

.config-badge {
  padding: 4px 9px;
  border-radius: 999px;
  background: var(--et-success-soft);
  color: var(--et-success);
  font-size: 10px;
  font-weight: 700;
}

.category-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.category-icon {
  display: grid;
  width: 30px;
  height: 30px;
  place-items: center;
  border-radius: 9px;
  background: var(--et-brand-50);
  color: var(--et-muted);
  font-size: 14px;
}

.category-cell div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.category-cell strong {
  color: var(--et-ink);
  font-size: 12px;
}

.category-cell small {
  color: var(--et-muted);
  font-size: 9px;
}

.risk-select {
  width: 120px;
}

.risk-meaning {
  color: var(--et-muted);
  font-size: 10px;
}

.zone-name {
  color: var(--et-ink-soft);
  font-size: 11px;
  font-weight: 600;
}

.date-text,
.slot-text {
  color: var(--et-muted);
  font-size: 10px;
}

.used-count {
  display: inline-grid;
  min-width: 22px;
  height: 22px;
  place-items: center;
  border-radius: 999px;
  background: var(--et-surface-muted);
  color: var(--et-muted);
  font-family: var(--et-font-mono);
  font-size: 10px;
}

.capacity-input {
  width: 92px;
}

.remaining {
  color: var(--et-success);
  font-family: var(--et-font-mono);
  font-size: 10px;
  font-weight: 700;
}

.remaining.full {
  color: var(--et-warning);
}

.slot-filters {
  display: flex;
  align-items: center;
  gap: 7px;
}

.filter-select {
  width: 150px;
}

.compact-empty {
  padding: 30px 12px;
}

.config-note {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin-top: 15px;
  padding: 12px 14px;
  border: 1px solid var(--et-line-soft);
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.6);
  color: var(--et-muted);
  font-size: 10px;
  line-height: 1.65;
}

.config-note .el-icon {
  flex: 0 0 auto;
  margin-top: 2px;
  color: var(--et-muted);
}

.config-note p {
  margin: 0;
}

.config-note b {
  color: var(--et-muted);
  font-family: var(--et-font-mono);
  font-size: 9px;
}
</style>
