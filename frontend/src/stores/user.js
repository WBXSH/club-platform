import { defineStore } from 'pinia'
import { login as loginApi, getMe, logout as logoutApi, changePassword as changePasswordApi, updateProfile as updateProfileApi } from '@/api/auth'
import { getToken, setToken, clearAuth, getStoredUser, setStoredUser } from '@/utils/auth'
import { useDictStore } from './dict'

/**
 * 用户 store：token + userInfo 持久化到 localStorage(g01_token / g01_user)，刷新后恢复登录态
 */
export const useUserStore = defineStore('user', {
  state: () => ({
    token: getToken(),
    userInfo: getStoredUser()
  }),

  getters: {
    isLogin: (state) => !!state.token,
    role: (state) => state.userInfo?.role || '',
    roles: (state) => (state.userInfo?.role ? [state.userInfo.role] : []),
    displayName: (state) => state.userInfo?.realName || state.userInfo?.username || '未登录',
    clubName: (state) => state.userInfo?.clubName || '',
    isStudent: (state) => state.userInfo?.role === 'STUDENT',
    isReviewer: (state) => state.userInfo?.role === 'REVIEWER',
    isAdmin: (state) => state.userInfo?.role === 'ADMIN'
  },

  actions: {
    async login(form) {
      const data = await loginApi(form)
      this.token = data.token
      this.userInfo = data.userInfo
      setToken(data.token)
      setStoredUser(data.userInfo)
      return data
    },

    async fetchMe() {
      const user = await getMe()
      this.userInfo = user
      setStoredUser(user)
      return user
    },

    async updateProfile(form) {
      const user = await updateProfileApi(form)
      this.userInfo = user
      setStoredUser(user)
      return user
    },

    async changePassword(form) {
      return changePasswordApi(form)
    },

    /** 退出登录：清 token、userInfo、localStorage 与字典缓存，防止换角色后残留 */
    async logout() {
      try {
        await logoutApi()
      } catch {
        // 后端不可达也要能退出
      }
      this.reset()
      useDictStore().reset()
    },

    reset() {
      this.token = ''
      this.userInfo = null
      clearAuth()
      useDictStore().reset()
    }
  }
})
