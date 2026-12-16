import request from '@/utils/request'

/** 登录：返回 { token, userInfo } */
export function login(data) {
  return request.post('/auth/login', data)
}

/** 学生注册：注册后直接可登录 */
export function register(data) {
  return request.post('/auth/register', data)
}

/** 审核员注册：注册后状态为「待审核」，需管理员审批通过才能登录 */
export function registerReviewer(data) {
  return request.post('/auth/register/reviewer', data)
}

/** 退出登录（后端只记日志，前端负责清 token） */
export function logout() {
  return request.post('/auth/logout')
}

/** 当前用户信息 */
export function getMe() {
  return request.get('/auth/me')
}

/** 修改密码 */
export function changePassword(data) {
  return request.put('/auth/password', data)
}

/** 修改个人资料 */
export function updateProfile(data) {
  return request.put('/auth/profile', data)
}

/** 忘记密码：发送短信验证码（开发模式下 data.devCode 会带回验证码） */
export function sendResetCode(data) {
  return request.post('/auth/sms/send', data)
}

/** 忘记密码：校验验证码并重置密码 */
export function resetPassword(data) {
  return request.post('/auth/password/reset', data)
}