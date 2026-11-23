import request from '@/utils/request'

export function getOverview(params) {
  return request.get('/statistics/overview', { params })
}

export function getFundByClub(params) {
  return request.get('/statistics/fund-by-club', { params })
}

export function getTrend(params) {
  return request.get('/statistics/trend', { params })
}

export function getStatusDistribution(params) {
  return request.get('/statistics/status-distribution', { params })
}
