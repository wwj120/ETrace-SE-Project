<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { orderApi } from '@/api'
import type { AckMethod, Order } from '@/types'

const props = defineProps<{
  modelValue: boolean
  orderId: string
  orderNo: string
}>()

const emit = defineEmits<{
  (event: 'update:modelValue', value: boolean): void
  (event: 'submitted', order: Order): void
}>()

const method = ref<AckMethod | ''>('')
const submitting = ref(false)

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      method.value = ''
      submitting.value = false
    }
  },
)

function close() {
  if (submitting.value) return
  emit('update:modelValue', false)
}

async function submit() {
  if (!method.value) {
    ElMessage.warning('请选择一种风险确认方式')
    return
  }
  submitting.value = true
  try {
    const order = await orderApi.riskAck(props.orderId, method.value, 'v1.0')
    emit('submitted', order)
    emit('update:modelValue', false)
    ElMessage.success('风险知情确认已完成，订单状态保持不变')
  } catch {
    // 统一错误横幅已由 Axios 拦截器展示
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    width="620px"
    align-center
    append-to-body
    :close-on-click-modal="false"
    class="risk-dialog"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <template #header>
      <div class="dialog-head">
        <div class="dialog-icon"><el-icon><WarningFilled /></el-icon></div>
        <div>
          <div class="dialog-kicker">RISK DISCLOSURE · {{ orderNo }}</div>
          <h3>高风险含数据设备告知</h3>
        </div>
        <span class="version-pill">文案版本 v1.0</span>
      </div>
    </template>

    <div class="disclosure">
      <p class="disclosure-lead">
        本订单包含<b>可存储用户数据</b>的电子设备。请在交付前自行备份并清除个人数据，或在到站后请求专业清除（教学演示流程）。
      </p>
      <ul class="disclosure-list">
        <li>
          <span class="bullet"><el-icon><CircleCheck /></el-icon></span>
          <span>设备中可能残留照片、通讯录、账号凭证等个人数据。</span>
        </li>
        <li>
          <span class="bullet"><el-icon><CircleCheck /></el-icon></span>
          <span>选择「自行清除并声明」即表示您已自行处理数据，并知悉后续核验依据。</span>
        </li>
        <li>
          <span class="bullet"><el-icon><CircleCheck /></el-icon></span>
          <span>「到站后专业清除」为教学演示流程，不代表本原型具备真实数据销毁能力。</span>
        </li>
      </ul>
    </div>

    <div class="ack-label">请选择风险确认方式 <span>*</span></div>
    <div class="ack-options" role="radiogroup" aria-label="风险知情确认方式">
      <label class="ack-option" :class="{ selected: method === 'SELF_WIPE_DECLARED' }">
        <input
          v-model="method"
          type="radio"
          value="SELF_WIPE_DECLARED"
          data-testid="risk-method-self"
        />
        <span class="option-icon"><el-icon><Delete /></el-icon></span>
        <span class="option-copy">
          <strong>我已自行清除并声明</strong>
          <small>SELF_WIPE_DECLARED · 居民侧完成数据清除</small>
        </span>
        <span class="radio-mark"></span>
      </label>
      <label class="ack-option" :class="{ selected: method === 'STATION_WIPE_REQUESTED' }">
        <input
          v-model="method"
          type="radio"
          value="STATION_WIPE_REQUESTED"
          data-testid="risk-method-station"
        />
        <span class="option-icon"><el-icon><Tools /></el-icon></span>
        <span class="option-copy">
          <strong>请求到站后专业清除</strong>
          <small>STATION_WIPE_REQUESTED · 教学演示流程</small>
        </span>
        <span class="radio-mark"></span>
      </label>
    </div>

    <div class="ack-note">
      <el-icon><InfoFilled /></el-icon>
      <span>
        确认后只追加一条 <b>RISK_ACKNOWLEDGED</b> 事件，<b>不会改变订单状态</b>。门禁将在后端
        <b>OrderFSM → RiskGate</b> 迁移时统一校验。
      </span>
    </div>

    <template #footer>
      <div class="dialog-footer">
        <el-button :disabled="submitting" @click="close">取消</el-button>
        <el-button
          type="primary"
          :loading="submitting"
          :disabled="!method"
          data-testid="risk-submit"
          @click="submit"
        >
          确认并继续
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped>
.dialog-head {
  display: flex;
  align-items: center;
  gap: 12px;
}

.dialog-icon {
  display: grid;
  flex: 0 0 auto;
  width: 40px;
  height: 40px;
  place-items: center;
  border-radius: 12px;
  background: #fff0d8;
  color: #d27a0a;
  font-size: 20px;
}

.dialog-kicker {
  margin-bottom: 4px;
  color: #a9b8b5;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 9px;
  font-weight: 700;
  letter-spacing: 0.04em;
}

.dialog-head h3 {
  margin: 0;
  color: var(--et-green-950);
  font-size: 19px;
  font-weight: 800;
  letter-spacing: -0.02em;
}

.version-pill {
  margin-left: auto;
  padding: 4px 9px;
  border-radius: 999px;
  background: #f2f8f7;
  color: #6e8883;
  font-size: 10px;
  font-weight: 650;
}

.disclosure {
  padding: 17px 18px;
  border: 1px solid #f1d9b5;
  border-radius: 13px;
  background: linear-gradient(135deg, #fffaf2, #fff7eb);
}

.disclosure-lead {
  margin: 0 0 12px;
  color: #71502a;
  font-size: 13px;
  line-height: 1.7;
}

.disclosure-lead b {
  color: #a45906;
}

.disclosure-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.disclosure-list li {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  color: #8d6a3e;
  font-size: 11px;
  line-height: 1.55;
}

.bullet {
  flex: 0 0 auto;
  margin-top: 1px;
  color: #d58a22;
  font-size: 12px;
}

.ack-label {
  margin: 18px 0 9px;
  color: var(--et-ink-soft);
  font-size: 12px;
  font-weight: 700;
}

.ack-label span {
  color: #d92d20;
}

.ack-options {
  display: grid;
  gap: 9px;
}

.ack-option {
  display: flex;
  position: relative;
  align-items: center;
  gap: 11px;
  padding: 13px 14px;
  border: 1px solid var(--et-line);
  border-radius: 12px;
  background: #fff;
  cursor: pointer;
  transition: all 0.18s ease;
}

.ack-option:hover {
  border-color: #aad9d2;
  background: #f9fdfc;
}

.ack-option.selected {
  border-color: var(--et-green-500);
  background: #f2fbf8;
  box-shadow: 0 0 0 3px rgba(18, 145, 136, 0.08);
}

.ack-option > input {
  position: absolute;
  width: 1px;
  height: 1px;
  opacity: 0;
}

.option-icon {
  display: grid;
  flex: 0 0 auto;
  width: 36px;
  height: 36px;
  place-items: center;
  border-radius: 10px;
  background: #f2f7f6;
  color: #5f7d77;
  font-size: 17px;
}

.ack-option.selected .option-icon {
  background: #dff4ef;
  color: #0f766e;
}

.option-copy {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 3px;
}

.option-copy strong {
  color: var(--et-ink);
  font-size: 13px;
}

.option-copy small {
  color: #8da19d;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 9px;
}

.radio-mark {
  display: grid;
  flex: 0 0 auto;
  width: 18px;
  height: 18px;
  place-items: center;
  border: 1px solid #cbdcd8;
  border-radius: 50%;
  background: #fff;
}

.ack-option.selected .radio-mark {
  border-color: #0f766e;
  background: #0f766e;
}

.ack-option.selected .radio-mark::after {
  content: "";
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #fff;
}

.ack-note {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  margin-top: 15px;
  padding: 10px 12px;
  border-radius: 9px;
  background: #f4f8f7;
  color: #728a85;
  font-size: 10px;
  line-height: 1.65;
}

.ack-note .el-icon {
  flex: 0 0 auto;
  margin-top: 2px;
  color: #78b4aa;
}

.ack-note b {
  color: #4e6d66;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 9px;
}

.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 9px;
}
</style>
