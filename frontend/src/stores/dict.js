import { defineStore } from 'pinia'
import { getAllDict } from '@/api/dict'
import { ACTIVITY_STATUS, DICT_CACHE_KEY } from '@/utils/constants'

function readCache() {
  try {
    const raw = sessionStorage.getItem(DICT_CACHE_KEY)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

/**
 * 字典 store：一次加载后缓存到 sessionStorage，避免每个页面重复请求
 */
export const useDictStore = defineStore('dict', {
  state: () => {
    const cached = readCache()
    return {
      categories: cached?.categories || [],
      reasons: cached?.reasons || [],
      fundSubjects: cached?.fundSubjects || [],
      statusMap: ACTIVITY_STATUS,
      loaded: !!cached
    }
  },

  getters: {
    categoryLabel: (state) => (code) => state.categories.find((c) => c.dictCode === code)?.dictLabel || code,
    statusLabel: (state) => (code) => state.statusMap[code]?.label || code,
    statusColor: (state) => (code) => state.statusMap[code]?.color || '#6b7280',
    reasonLabel: (state) => (code) => state.reasons.find((r) => r.dictCode === code)?.dictLabel || code,
    fundSubjectLabel: (state) => (code) => state.fundSubjects.find((r) => r.dictCode === code)?.dictLabel || code
  },

  actions: {
    async loadDicts(force = false) {
      if (this.loaded && !force) return
      const all = await getAllDict()
      this.categories = all.ACTIVITY_CATEGORY || []
      this.reasons = all.REJECT_REASON || []
      this.fundSubjects = all.FUND_SUBJECT || []
      this.loaded = true
      sessionStorage.setItem(
        DICT_CACHE_KEY,
        JSON.stringify({
          categories: this.categories,
          reasons: this.reasons,
          fundSubjects: this.fundSubjects
        })
      )
    },

    reset() {
      this.categories = []
      this.reasons = []
      this.fundSubjects = []
      this.loaded = false
      sessionStorage.removeItem(DICT_CACHE_KEY)
    }
  }
})
