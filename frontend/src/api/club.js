import request from '@/utils/request'

export function pageClubs(params) {
  return request.get('/clubs', { params })
}

export function getClub(id) {
  return request.get(`/clubs/${id}`)
}

export function createClub(data) {
  return request.post('/clubs', data)
}

export function updateClub(id, data) {
  return request.put(`/clubs/${id}`, data)
}

export function deleteClub(id) {
  return request.delete(`/clubs/${id}`)
}

export function getClubOptions() {
  return request.get('/clubs/options')
}
