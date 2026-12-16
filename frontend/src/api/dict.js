import request from '@/utils/request'

export function getDict(dictType) {
  return request.get(`/dict/${dictType}`)
}

export function getAllDict() {
  return request.get('/dict')
}
