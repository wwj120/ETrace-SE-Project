<script setup lang="ts">
import { computed } from 'vue'
import type { OrderStatus } from '@/types'
import { STATUS_LABELS, STATUS_TYPES } from '@/utils/format'

const props = defineProps<{ status: OrderStatus }>()
const label = computed(() => STATUS_LABELS[props.status] ?? props.status)
const type = computed(() => STATUS_TYPES[props.status] ?? 'info')
</script>

<template>
  <span class="status-chip" :class="type">{{ label }}</span>
</template>
