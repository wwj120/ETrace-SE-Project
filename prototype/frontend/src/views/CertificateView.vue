<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { orderApi } from '@/api'
import type { CertificateDocument } from '@/types'
import { formatDateTime } from '@/utils/format'

const route = useRoute()
const router = useRouter()

const certificate = ref<CertificateDocument | null>(null)
const loading = ref(false)
const iframeRef = ref<HTMLIFrameElement | null>(null)

function printCertificate() {
  const frame = iframeRef.value
  if (!frame?.contentWindow) return
  frame.contentWindow.focus()
  frame.contentWindow.print()
}

watch(
  () => route.params.id,
  async (id, _, onCleanup) => {
    let current = true
    onCleanup(() => {
      current = false
    })
    certificate.value = null
    loading.value = true
    try {
      const document = await orderApi.getCertificate(String(id))
      if (current) certificate.value = document
    } catch {
      // 统一错误横幅已由 Axios 拦截器展示
    } finally {
      if (current) loading.value = false
    }
  },
  { immediate: true },
)
</script>

<template>
  <div class="page-container certificate-page">
    <div class="certificate-heading">
      <div>
        <h1 class="page-title">回收凭证预览</h1>
      </div>
      <div class="heading-actions">
        <el-button class="btn-soft" @click="router.back()">
          <el-icon><Back /></el-icon>
          返回
        </el-button>
        <el-button type="primary" :disabled="!certificate" data-testid="print-certificate" @click="printCertificate">
          <el-icon><Printer /></el-icon>
          打印 / 另存为 PDF
        </el-button>
      </div>
    </div>

    <section class="surface certificate-shell" v-loading="loading">
      <template v-if="certificate">
        <div class="shell-toolbar">
          <div class="shell-meta">
            <span class="cert-state"><i></i>CERTIFIED</span>
            <span class="cert-no mono">{{ certificate.certNo }}</span>
            <span class="cert-time">生成时间 {{ formatDateTime(certificate.issuedAt) }}</span>
          </div>
          <span class="shell-note">
            <el-icon><Lock /></el-icon>
            教学演示凭证
          </span>
        </div>
        <div class="frame-wrap">
          <iframe
            ref="iframeRef"
            :srcdoc="certificate.html"
            class="certificate-frame"
            title="ETrace 回收凭证"
          ></iframe>
        </div>
      </template>
      <div v-else-if="!loading" class="empty-state">
        <span class="empty-icon"><el-icon><DocumentDelete /></el-icon></span>
        <h3>暂未生成凭证</h3>
        <p>订单需先由处置方确认接收（ReceivedByRecycler），再由居民或管理员导出。</p>
        <el-button type="primary" @click="router.back()">返回订单</el-button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.certificate-page {
  padding-bottom: 4px;
}

.certificate-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  margin: 0 0 14px;
}

.certificate-heading .page-title {
  font-size: 26px;
}

.certificate-shell {
  overflow: hidden;
  background: var(--et-surface-muted);
}

.shell-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 11px 17px;
  border-bottom: 1px solid var(--et-line);
  background: #fff;
}

.shell-meta {
  display: flex;
  align-items: center;
  gap: 12px;
}

.cert-state {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 8px;
  border-radius: 999px;
  background: var(--et-success-soft);
  color: var(--et-success);
  font-family: var(--et-font-mono);
  font-size: 9px;
  font-weight: 700;
  letter-spacing: 0.04em;
}

.cert-state i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
}

.cert-no {
  color: var(--et-ink-soft);
  font-size: 11px;
  font-weight: 700;
}

.cert-time {
  color: var(--et-muted);
  font-size: 10px;
}

.shell-note {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: var(--et-muted);
  font-size: 10px;
}

.shell-note .el-icon {
  color: var(--et-muted);
}

.frame-wrap {
  height: calc(100vh - 257px);
  min-height: 650px;
  max-height: 855px;
  overflow: hidden;
  background: var(--et-surface-muted);
}

.certificate-frame {
  width: 100%;
  height: 100%;
  border: 0;
  background: var(--et-surface-muted);
}

@media (max-width: 700px) {
  .certificate-heading,
  .shell-toolbar {
    align-items: flex-start;
    flex-direction: column;
    gap: 10px;
  }

  .shell-meta {
    flex-wrap: wrap;
  }

  .frame-wrap {
    min-height: 480px;
  }
}
</style>
