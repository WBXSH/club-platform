import request from '@/utils/request'

export function pageSettlements(params) {
  return request.get('/settlements', { params })
}

export function getSettlement(id) {
  return request.get(`/settlements/${id}`)
}

export function auditSettlement(id, data) {
  return request.post(`/settlements/${id}/audit`, data)
}
