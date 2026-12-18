<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { orderApi } from '@/api'
import type { CertificateDocument } from '@/types'
import { formatDateTime } from '@/utils/format'

const route = useRoute()
const router = useRouter()

const certificate = ref<CertificateDocument | null>(null)
const loading = ref(false)
const iframeRef = ref<HTMLIFrameElement | null>(null)

async function loadCertificate() {
  loading.value = true
  try {
    certificate.value = await orderApi.issueCertificate(String(route.params.id))
  } finally {
    loading.value = false
  }
}

function printCertificate() {
  const frame = iframeRef.value
  if (!frame?.contentWindow) return
  frame.contentWindow.focus()
  frame.contentWindow.print()
}

onMounted(() => {
  loadCertificate().catch(() => undefined)
})
</script>

<template>
  <div class="page-container certificate-page fade-up">
    <div class="certificate-heading">
      <div>
        <span class="eyebrow">Certificate · W5</span>
        <h1 class="page-title">回收凭证预览</h1>
        <p class="page-subtitle">
          凭证 HTML 由后端在 <b>ReceivedByRecycler → Certified</b> 迁移时生成；此处仅渲染与打印，不修改监管链事件。
        </p>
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
            只读凭证 · 底部含 BR-10 教学演示声明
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

.certificate-heading .page-subtitle {
  margin-top: 5px;
  font-size: 12px;
}

.certificate-heading .page-subtitle b {
  color: #56756e;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 10px;
}

.certificate-shell {
  overflow: hidden;
  background: #eef4f2;
}

.shell-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 11px 17px;
  border-bottom: 1px solid rgba(213, 228, 224, 0.9);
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
  background: #e8f7f0;
  color: #17825d;
  font-family: "Cascadia Code", Consolas, monospace;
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
  color: #2f5f57;
  font-size: 11px;
  font-weight: 700;
}

.cert-time {
  color: #92a6a2;
  font-size: 10px;
}

.shell-note {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: #899f9a;
  font-size: 10px;
}

.shell-note .el-icon {
  color: #7ab6ac;
}

.frame-wrap {
  height: calc(100vh - 257px);
  min-height: 650px;
  max-height: 855px;
  overflow: hidden;
  background: #eef4f2;
}

.certificate-frame {
  width: 100%;
  height: 100%;
  border: 0;
  background: #eef4f2;
}
</style>
