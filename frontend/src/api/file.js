import request from '@/utils/request'

/** 上传票据文件（multipart），返回 { id, name, url, downloadUrl, contentType, size, image } */
export function uploadFile(file) {
  const data = new FormData()
  data.append('file', file)
  // 不要手写 Content-Type：交给浏览器/Axios 自动生成带 boundary 的 multipart 头
  return request.post('/files/upload', data, { timeout: 60000 })
}

/** 票据元数据：原始文件名、大小、类型 */
export function getFileMeta(id) {
  return request.get(`/files/${id}/meta`)
}

/**
 * 删除票据。后端会判断是否被结项单引用：
 * 未被引用才真正删除 MinIO 对象；已引用返回 false，仅从当前表单移除。
 */
export function deleteFile(id) {
  return request.delete(`/files/${id}`)
}

/** 从 /api/files/{32位id} 提取文件 id；历史外链返回空串 */
export function fileIdFromUrl(url) {
  const match = /^\/api\/files\/([a-f0-9]{32})(?:\/|$)/.exec(url || '')
  return match ? match[1] : ''
}

/**
 * 以 Blob 读取票据内容。
 * 直接把 /api/files/{id} 放进 img src 无法携带 JWT，因此统一走 Axios 再转 objectURL。
 */
export async function getFileBlob(id) {
  const blob = await request.get(`/files/${id}`, { responseType: 'blob', timeout: 60000 })
  if (blob && blob.type && blob.type.includes('application/json')) {
    let message = '票据加载失败'
    try {
      message = JSON.parse(await blob.text()).message || message
    } catch {
      // 保留默认提示
    }
    throw new Error(message)
  }
  return blob
}
