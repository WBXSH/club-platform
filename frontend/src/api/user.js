import request from '@/utils/request'

/** 用户分页（管理员） */
export function pageUsers(params) {
  return request.get('/users', { params })
}

/** 用户详情 */
export function getUser(id) {
  return request.get(`/users/${id}`)
}

/** 启用/禁用 */
export function updateUserStatus(id, status) {
  return request.put(`/users/${id}/status`, { status })
}

/** 用户下拉 */
export function getUserOptions(role) {
  return request.get('/users/options', { params: { role } })
}

/** 待审核的审核员注册申请（管理员） */
export function getPendingReviewers() {
  return request.get('/users/pending-reviewers')
}

/** 审核审核员注册申请：action = APPROVE / REJECT */
export function auditReviewer(id, data) {
  return request.put(`/users/${id}/audit`, data)
}

/** 创建管理员（仅管理员可调用） */
export function createAdmin(data) {
  return request.post('/users/admins', data)
}