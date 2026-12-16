import request from '@/utils/request'

export function pageActivities(params) {
  return request.get('/activities', { params })
}

export function getActivity(id) {
  return request.get(`/activities/${id}`)
}

export function createActivity(data) {
  return request.post('/activities', data)
}

export function updateActivity(id, data) {
  return request.put(`/activities/${id}`, data)
}

export function deleteActivity(id) {
  return request.delete(`/activities/${id}`)
}

export function submitActivity(id) {
  return request.post(`/activities/${id}/submit`)
}

export function resubmitActivity(id) {
  return request.post(`/activities/${id}/resubmit`)
}

export function reviewActivity(id, data) {
  return request.post(`/activities/${id}/review`, data)
}

export function fundApprove(id, data) {
  return request.post(`/activities/${id}/fund-approve`, data)
}

export function startActivity(id) {
  return request.post(`/activities/${id}/start`)
}

export function finishActivity(id, data) {
  return request.post(`/activities/${id}/finish`, data)
}

export function cancelActivity(id, data) {
  return request.post(`/activities/${id}/cancel`, data)
}

export function getActivityLogs(id) {
  return request.get(`/activities/${id}/logs`)
}

export function getActivityRecords(id) {
  return request.get(`/activities/${id}/records`)
}

/** 导出 CSV：返回 Blob */
export function exportActivities(params) {
  return request.get('/activities/export', { params, responseType: 'blob' })
}
