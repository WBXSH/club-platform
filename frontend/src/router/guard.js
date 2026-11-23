import router from './index'
import { useUserStore } from '@/stores/user'
import { useDictStore } from '@/stores/dict'

/**
 * 全局前置守卫
 * 1) public 路由直接放行（已登录访问 /login 重定向工作台）
 * 2) 无 token → /login?redirect=原路径
 * 3) 有 token 但无用户信息 → fetchMe()，失败清 token 回登录
 * 4) meta.roles 不含当前角色 → /403
 * 5) afterEach 设置 document.title
 *
 * 注意：前端守卫只做体验优化，真正的鉴权在后端 JwtInterceptor + Service 数据范围校验，
 * 前端守卫不能替代后端权限校验。
 */
router.beforeEach(async (to) => {
  const userStore = useUserStore()
  const dictStore = useDictStore()

  if (to.meta.public) {
    // 已登录用户不必再看登录页/注册页
    if ((to.path === '/login' || to.path === '/register' || to.path === '/forgot') && userStore.isLogin) {
      return { path: '/dashboard' }
    }
    return true
  }

  if (!userStore.isLogin) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  if (!userStore.userInfo) {
    try {
      await userStore.fetchMe()
    } catch {
      userStore.reset()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }

  const roles = to.meta.roles
  if (roles && roles.length && !roles.includes(userStore.role)) {
    return { path: '/403', query: { from: to.fullPath } }
  }

  if (!dictStore.loaded) {
    try {
      await dictStore.loadDicts()
    } catch {
      // 字典失败不阻断页面，页面自身会展示错误态
    }
  }
  return true
})

router.afterEach((to) => {
  document.title = `${to.meta.title ? to.meta.title + ' · ' : ''}社团活动平台`
})
