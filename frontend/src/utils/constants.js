// 全局常量：存储键、状态色、角色、菜单
export const TOKEN_KEY = 'g01_token'
export const USER_KEY = 'g01_user'
export const SIDEBAR_KEY = 'g01_sidebar_collapsed'
export const DICT_CACHE_KEY = 'g01_dict_cache'

export const ROLES = {
  STUDENT: 'STUDENT',
  REVIEWER: 'REVIEWER',
  ADMIN: 'ADMIN'
}

export const ROLE_LABELS = {
  STUDENT: '学生',
  REVIEWER: '审核员',
  ADMIN: '管理员'
}

/**
 * 状态色：待审=蓝、驳回=红、已批准=青、执行中=橙、已结项=绿、已取消=灰
 * 对应 Element Plus 的 tag type
 */
export const ACTIVITY_STATUS = {
  DRAFT: { label: '草稿', type: 'info', color: '#94a3b8' },
  PENDING_REVIEW: { label: '待审核', type: 'primary', color: '#2563eb' },
  REVIEW_REJECTED: { label: '审核驳回', type: 'danger', color: '#dc2626' },
  PENDING_FUND: { label: '待经费审批', type: 'primary', color: '#2563eb' },
  FUND_REJECTED: { label: '经费超额驳回', type: 'danger', color: '#dc2626' },
  APPROVED: { label: '已批准', type: 'success', color: '#0891b2' },
  IN_PROGRESS: { label: '执行中', type: 'warning', color: '#f59e0b' },
  PENDING_SETTLEMENT: { label: '待结项', type: 'primary', color: '#2563eb' },
  SETTLED: { label: '已结项', type: 'success', color: '#16a34a' },
  CANCELLED: { label: '已取消', type: 'info', color: '#6b7280' }
}

export const SETTLEMENT_STATUS = {
  PENDING: { label: '待审批', type: 'primary', color: '#2563eb' },
  PASS: { label: '已通过', type: 'success', color: '#16a34a' },
  REJECT: { label: '已驳回', type: 'danger', color: '#dc2626' }
}

export const ROLE_TAG = {
  STUDENT: { label: '学生', type: 'success' },
  REVIEWER: { label: '审核员', type: 'warning' },
  ADMIN: { label: '管理员', type: 'danger' }
}

/** 主流程步骤，用于详情页进度条 */
export const FLOW_STEPS = [
  { status: 'DRAFT', label: '草稿' },
  { status: 'PENDING_REVIEW', label: '待审核' },
  { status: 'PENDING_FUND', label: '待经费审批' },
  { status: 'APPROVED', label: '已批准' },
  { status: 'IN_PROGRESS', label: '执行中' },
  { status: 'PENDING_SETTLEMENT', label: '待结项' },
  { status: 'SETTLED', label: '已结项' }
]

export const PAGE_SIZES = [10, 20, 50, 100]
