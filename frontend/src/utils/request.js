import axios from 'axios'
import { ElMessage } from 'element-plus'
import { getToken, clearAuth } from './auth'

/**
 * Axios 统一封装
 * - baseURL 固定相对路径 '/api'：开发走 Vite proxy，生产走 Nginx 反代，同一份产物跨环境可用
 * - 响应统一解包：code===200 直接返回 data
 * - 40100 清 token 并回登录页（带 redirect），40300/50000 统一提示
 */
const service = axios.create({
  baseURL: '/api',
  timeout: 15000
})

let redirecting = false

function toLogin() {
  if (redirecting) return
  redirecting = true
  clearAuth()
  const redirect = encodeURIComponent(window.location.pathname + window.location.search)
  const target = window.location.pathname === '/login' ? '/login' : `/login?redirect=${redirect}`
  window.location.replace(target)
  setTimeout(() => {
    redirecting = false
  }, 1000)
}

service.interceptors.request.use(
  (config) => {
    const token = getToken()
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => Promise.reject(error)
)

service.interceptors.response.use(
  (response) => {
    const body = response.data
    // 文件下载等非统一响应体直接返回
    if (body === null || body === undefined || typeof body !== 'object' || body.code === undefined) {
      return body
    }
    if (body.code === 200) {
      return body.data
    }
    if (body.code === 40100) {
      // 登录接口返回 40100 = 账号密码错误，属于"表单错误"而不是"会话过期"：
      // 此时不能跳登录页（会整页刷新，把刚弹的错误提示清掉，用户只看到页面闪一下）。
      const url = (response.config && response.config.url) || ''
      const isLoginCall = url.includes('/auth/login')
      if (isLoginCall) {
        ElMessage.error(body.message || '用户名或密码错误')
      } else {
        ElMessage.warning(body.message || '登录已过期，请重新登录')
        toLogin()
      }
      return Promise.reject(new Error(body.message || '未登录'))
    }
    if (body.code === 40300) {
      ElMessage.error(body.message || '无权限访问')
      return Promise.reject(new Error(body.message || '无权限访问'))
    }
    if (body.code === 50000) {
      ElMessage.error(body.message || '服务器异常，请稍后重试')
      return Promise.reject(new Error(body.message || '服务器异常'))
    }
    ElMessage.error(body.message || '操作失败')
    return Promise.reject(new Error(body.message || '操作失败'))
  },
  (error) => {
    if (error.code === 'ECONNABORTED' || /timeout/i.test(error.message)) {
      ElMessage.error('请求超时，请检查网络后重试')
    } else if (error.response) {
      ElMessage.error(`请求失败（HTTP ${error.response.status}）`)
    } else {
      ElMessage.error('网络异常，无法连接服务器')
    }
    return Promise.reject(error)
  }
)

export default service
