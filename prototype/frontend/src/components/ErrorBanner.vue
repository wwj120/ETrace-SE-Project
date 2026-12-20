<script setup lang="ts">
import { computed } from 'vue'
import { ElMessage } from 'element-plus'
import { useUiStore } from '@/stores/ui'

const ui = useUiStore()
const error = computed(() => ui.apiError)

function responseBody() {
  if (!error.value) return ''
  const payload: Record<string, string> = {
    code: error.value.code,
    message: error.value.message,
  }
  if (error.value.orderId) payload.orderId = error.value.orderId
  return JSON.stringify(payload, null, 2)
}

async function copyResponse() {
  try {
    await navigator.clipboard.writeText(responseBody())
    ElMessage.success('已复制完整错误响应')
  } catch {
    ElMessage.warning('复制失败，请手动选择文本')
  }
}
</script>

<template>
  <Transition name="error-slide">
    <aside v-if="error" class="api-error" role="alert" aria-live="assertive">
      <div class="error-mark" aria-hidden="true">!</div>
      <div class="error-body">
        <div class="error-head">
          <span class="status">{{ error.status ?? 'ERR' }}</span>
          <span v-if="error.method" class="request mono">
            {{ error.method }} {{ error.path }}
          </span>
          <span class="source">接口返回</span>
        </div>
        <div class="error-code mono">[{{ error.code }}]</div>
        <p class="error-message">{{ error.message }}</p>
        <div class="error-meta">
          <span v-if="error.orderId" class="mono">orderId · {{ error.orderId }}</span>
        </div>
      </div>
      <div class="error-actions">
        <button type="button" class="copy-btn" @click="copyResponse">复制响应</button>
        <button type="button" class="close-btn" aria-label="关闭错误提示" @click="ui.clearApiError()">×</button>
      </div>
    </aside>
  </Transition>
</template>

<style scoped>
.api-error {
  position: fixed;
  z-index: 2400;
  top: 84px;
  left: 50%;
  width: min(900px, calc(100vw - 80px));
  display: grid;
  grid-template-columns: 46px minmax(0, 1fr) auto;
  gap: 14px;
  align-items: start;
  border: 1px solid #f2b8b2;
  border-left: 4px solid var(--et-red);
  border-radius: var(--et-radius);
  background: var(--et-red-soft);
  box-shadow: 3px 3px 0 #ebc9c2;
  padding: 16px;
  transform: translateX(-50%);
}

.error-slide-enter-active {
  transition: opacity var(--et-motion-panel) var(--et-motion-ease),
    transform var(--et-motion-panel) var(--et-motion-ease);
}

.error-slide-leave-active {
  transition: opacity var(--et-motion-fast) var(--et-motion-ease),
    transform var(--et-motion-fast) var(--et-motion-ease);
}

.error-slide-enter-from,
.error-slide-leave-to {
  opacity: 0;
  transform: translate(-50%, -8px);
}

.error-mark {
  display: grid;
  width: 42px;
  height: 42px;
  place-items: center;
  border-radius: 12px;
  background: var(--et-red);
  color: #fff;
  font-size: 25px;
  font-weight: 800;
}

.error-body {
  min-width: 0;
}

.error-head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 9px;
  margin-bottom: 6px;
}

.status {
  display: inline-flex;
  align-items: center;
  padding: 1px 7px;
  border-radius: 5px;
  background: var(--et-red);
  color: #fff;
  font-family: var(--et-font-mono);
  font-size: 11px;
  font-weight: 700;
}

.request {
  overflow: hidden;
  color: #7a3b35;
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.source {
  color: #a75b53;
  font-size: 11px;
}

.error-code {
  margin-bottom: 4px;
  color: #9f1c14;
  font-size: 18px;
  font-weight: 800;
  letter-spacing: -0.02em;
}

.error-message {
  margin: 0;
  color: #6e211b;
  font-size: 14px;
  font-weight: 650;
  line-height: 1.55;
}

.error-meta {
  display: flex;
  gap: 14px;
  margin-top: 7px;
  color: #a56a64;
  font-size: 11px;
}

.error-actions {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.copy-btn,
.close-btn {
  border: 0;
  cursor: pointer;
  font: inherit;
}

.copy-btn {
  padding: 5px 10px;
  border-radius: 7px;
  background: #fff;
  color: #9f1c14;
  font-size: 12px;
  font-weight: 700;
  box-shadow: 0 1px 4px rgba(132, 40, 32, 0.12);
}

.close-btn {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: transparent;
  color: #b36159;
  font-size: 22px;
  line-height: 18px;
}

.copy-btn:hover {
  background: #fff;
  box-shadow: 0 2px 8px rgba(132, 40, 32, 0.2);
}

.close-btn:hover {
  background: #fbe4e1;
  color: #8d1f17;
}

@media (max-width: 840px) {
  .api-error {
    top: 72px;
    width: calc(100vw - 24px);
    grid-template-columns: minmax(0, 1fr) auto;
    gap: 8px;
    padding: 12px;
  }

  .error-mark,
  .source {
    display: none;
  }

  .error-head,
  .error-actions {
    flex-wrap: wrap;
  }

  .request {
    overflow-wrap: anywhere;
  }
}
</style>
