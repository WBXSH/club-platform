import { defineStore } from 'pinia'
import { SIDEBAR_KEY } from '@/utils/constants'

export const useAppStore = defineStore('app', {
  state: () => ({
    sidebarCollapsed: localStorage.getItem(SIDEBAR_KEY) === '1',
    pageLoading: false,
    breadcrumbs: []
  }),

  getters: {
    layoutClass: (state) => (state.sidebarCollapsed ? 'layout-collapsed' : 'layout-expanded')
  },

  actions: {
    toggleSidebar() {
      this.sidebarCollapsed = !this.sidebarCollapsed
      localStorage.setItem(SIDEBAR_KEY, this.sidebarCollapsed ? '1' : '0')
    },
    setBreadcrumbs(list) {
      this.breadcrumbs = list || []
    },
    setPageLoading(value) {
      this.pageLoading = value
    }
  }
})
