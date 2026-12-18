import { defineStore } from 'pinia'
import { metaApi } from '@/api'
import type { Meta } from '@/types'

export const useMetaStore = defineStore('meta', {
  state: () => ({
    data: null as Meta | null,
    loading: false,
  }),
  actions: {
    async load(force = false) {
      if (this.data && !force) return this.data
      this.loading = true
      try {
        this.data = await metaApi.get()
        return this.data
      } finally {
        this.loading = false
      }
    },
    reset() {
      this.data = null
    },
  },
})
