import { defineStore } from 'pinia'
import type { ApiErrorInfo } from '@/types'

export const useUiStore = defineStore('ui', {
  state: () => ({
    apiError: null as ApiErrorInfo | null,
  }),
  actions: {
    setApiError(error: ApiErrorInfo) {
      this.apiError = error
    },
    clearApiError() {
      this.apiError = null
    },
  },
})
