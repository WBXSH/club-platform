/**
 * 路由表：嵌套路由 + 动态路由(/activities/:id) + 懒加载 + meta.roles
 * meta.roles 只是"体验优化"，真正的权限校验在后端拦截器与 Service 层
 */
export const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { public: true, title: '登录' }
  },
  {
    path: '/register',
    name: 'Register',
    component: () => import('@/views/register/index.vue'),
    meta: { public: true, title: '学生注册' }
  },
  {
    path: '/forgot',
    name: 'Forgot',
    component: () => import('@/views/forgot/index.vue'),
    meta: { public: true, title: '找回密码' }
  },
  {
    path: '/',
    component: () => import('@/layout/index.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/index.vue'),
        meta: { title: '工作台', icon: 'HomeFilled' }
      },
      {
        path: 'activities',
        name: 'ActivityList',
        component: () => import('@/views/activity/list.vue'),
        meta: { title: '活动管理', icon: 'Tickets', roles: ['STUDENT', 'REVIEWER', 'ADMIN'] }
      },
      {
        path: 'activities/create',
        name: 'ActivityCreate',
        component: () => import('@/views/activity/form.vue'),
        meta: { title: '发起申请', icon: 'DocumentAdd', roles: ['STUDENT'], hidden: true }
      },
      {
        path: 'activities/:id',
        name: 'ActivityDetail',
        component: () => import('@/views/activity/detail.vue'),
        meta: { title: '活动详情', roles: ['STUDENT', 'REVIEWER', 'ADMIN'], hidden: true }
      },
      {
        path: 'activities/:id/edit',
        name: 'ActivityEdit',
        component: () => import('@/views/activity/form.vue'),
        meta: { title: '编辑申请', roles: ['STUDENT'], hidden: true }
      },
      {
        path: 'approvals/review',
        name: 'ApprovalReview',
        component: () => import('@/views/approval/review.vue'),
        meta: { title: '待我审核', icon: 'Stamp', roles: ['REVIEWER', 'ADMIN'] }
      },
      {
        path: 'approvals/fund',
        name: 'ApprovalFund',
        component: () => import('@/views/approval/fund.vue'),
        meta: { title: '经费审批', icon: 'Money', roles: ['ADMIN'] }
      },
      {
        path: 'approvals/settlement',
        name: 'ApprovalSettlement',
        component: () => import('@/views/approval/settlement.vue'),
        meta: { title: '结项审批', icon: 'Files', roles: ['ADMIN'] }
      },
      {
        path: 'settlements',
        name: 'SettlementList',
        component: () => import('@/views/settlement/list.vue'),
        meta: { title: '结项报销', icon: 'Document', roles: ['STUDENT', 'ADMIN'] }
      },
      {
        path: 'statistics',
        name: 'Statistics',
        component: () => import('@/views/statistics/index.vue'),
        meta: { title: '数据统计', icon: 'DataLine', roles: ['STUDENT', 'REVIEWER', 'ADMIN'] }
      },
      {
        path: 'clubs',
        name: 'ClubManage',
        component: () => import('@/views/club/index.vue'),
        meta: { title: '社团管理', icon: 'OfficeBuilding', roles: ['ADMIN'] }
      },
      {
        path: 'users',
        name: 'UserManage',
        component: () => import('@/views/user/index.vue'),
        meta: { title: '用户管理', icon: 'User', roles: ['ADMIN'] }
      },
      {
        path: 'profile',
        name: 'Profile',
        component: () => import('@/views/profile/index.vue'),
        meta: { title: '个人中心', icon: 'Setting', roles: ['STUDENT', 'REVIEWER', 'ADMIN'] }
      }
    ]
  },
  {
    path: '/403',
    name: 'Forbidden',
    component: () => import('@/views/error/403.vue'),
    meta: { public: true, title: '无权限' }
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/error/404.vue'),
    meta: { public: true, title: '页面不存在' }
  }
]

export default routes
