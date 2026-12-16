<template>
  <div v-if="items.length" class="attachment-list">
    <div v-for="(item, index) in items" :key="item.url" class="attachment-card" :class="{ 'is-error': item.error }">
      <div class="thumb" @click="openPreview(item)">
        <el-image v-if="item.image && item.blobUrl" :src="item.blobUrl" fit="cover" class="thumb-img" />
        <el-icon v-else class="file-icon"><Document /></el-icon>
        <div v-if="item.loading" class="thumb-mask">
          <el-icon class="is-loading"><Loading /></el-icon>
        </div>
      </div>

      <div class="info">
        <div class="name" :title="item.name">{{ item.name }}</div>
        <div class="sub">{{ item.error || sizeText(item.size) || '点击预览' }}</div>
      </div>

      <div class="ops">
        <el-button link type="primary" size="small" @click="openPreview(item)">预览</el-button>
        <el-button link type="primary" size="small" @click="download(item)">下载</el-button>
        <el-button v-if="removable" link type="danger" size="small" @click="$emit('remove', index)">移除</el-button>
      </div>
    </div>

    <el-dialog
      v-model="previewVisible"
      :title="previewItem?.name || '票据预览'"
      width="80%"
      top="4vh"
      append-to-body
      destroy-on-close
    >
      <div class="preview-body">
        <img v-if="previewItem?.image && previewUrl" :src="previewUrl" class="preview-image" alt="票据预览" />
        <iframe v-else-if="previewUrl" :src="previewUrl" class="preview-pdf" title="PDF 票据预览" />
        <el-empty v-else description="该文件暂不支持在线预览，请下载查看" :image-size="72" />
      </div>
      <template #footer>
        <el-button @click="previewVisible = false">关闭</el-button>
        <el-button type="primary" :disabled="!previewItem" @click="download(previewItem)">下载</el-button>
      </template>
    </el-dialog>
  </div>
  <el-empty v-else :description="emptyText" :image-size="48" />
</template>

<script setup>
import { onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Document, Loading } from '@element-plus/icons-vue'
import { getFileBlob, getFileMeta } from '@/api/file'

const props = defineProps({
  files: { type: Array, default: () => [] },
  removable: { type: Boolean, default: false },
  emptyText: { type: String, default: '暂无票据附件' }
})
defineEmits(['remove'])

const items = ref([])
const previewVisible = ref(false)
const previewItem = ref(null)
const previewUrl = ref('')
const objectUrls = new Set()

const FILE_ID_RE = /^\/api\/files\/([a-f0-9]{32})(?:\/|$)/

function fileId(url) {
  const match = FILE_ID_RE.exec(url || '')
  return match ? match[1] : ''
}

function fileNameFromUrl(url) {
  const clean = (url || '').split('?')[0].split('#')[0]
  const name = clean.substring(clean.lastIndexOf('/') + 1)
  try {
    return decodeURIComponent(name) || '票据附件'
  } catch {
    return name || '票据附件'
  }
}

function sizeText(size) {
  if (!size) return ''
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${(size / 1024 / 1024).toFixed(1)} MB`
}

async function loadItems() {
  const list = (props.files || []).filter(Boolean)
  items.value = list.map((url) => ({
    url,
    name: fileNameFromUrl(url),
    size: 0,
    image: false,
    contentType: '',
    blobUrl: '',
    loading: true,
    error: ''
  }))

  await Promise.all(
    items.value.map(async (item) => {
      const id = fileId(item.url)
      if (!id) {
        // 历史数据里的外链：不经过后端鉴权，直接按扩展名判断图片
        item.loading = false
        item.image = /\.(png|jpe?g|gif|webp)(\?|$)/i.test(item.url)
        return
      }
      try {
        const meta = await getFileMeta(id)
        item.name = meta.name || item.name
        item.size = meta.size || 0
        item.image = !!meta.image
        item.contentType = meta.contentType || ''
        if (item.image) {
          item.blobUrl = await createObjectUrl(id)
        }
      } catch (err) {
        item.error = err.message || '加载失败'
      } finally {
        item.loading = false
      }
    })
  )
}

async function createObjectUrl(id) {
  const blob = await getFileBlob(id)
  const url = URL.createObjectURL(blob)
  objectUrls.add(url)
  return url
}

async function ensureBlob(item) {
  if (!item || item.blobUrl || item.error) return item?.blobUrl || ''
  const id = fileId(item.url)
  if (!id) return ''
  item.loading = true
  try {
    item.blobUrl = await createObjectUrl(id)
    return item.blobUrl
  } catch (err) {
    item.error = err.message || '加载失败'
    ElMessage.error(item.error)
    return ''
  } finally {
    item.loading = false
  }
}

async function openPreview(item) {
  if (!item) return
  if (item.error) {
    ElMessage.error(item.error)
    return
  }
  // 非站内文件（历史 seed 外链）没有鉴权下载接口，交给浏览器打开
  if (!fileId(item.url)) {
    window.open(item.url, '_blank', 'noopener')
    return
  }
  const url = await ensureBlob(item)
  if (!url) return
  previewItem.value = item
  previewUrl.value = url
  previewVisible.value = true
}

async function download(item) {
  if (!item) return
  if (!fileId(item.url)) {
    window.open(item.url, '_blank', 'noopener')
    return
  }
  const url = await ensureBlob(item)
  if (!url) return
  const link = document.createElement('a')
  link.href = url
  link.download = item.name || '票据附件'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
}

watch(() => props.files, loadItems, { immediate: true, deep: true })

onBeforeUnmount(() => {
  objectUrls.forEach((url) => URL.revokeObjectURL(url))
  objectUrls.clear()
})
</script>

<style scoped lang="scss">
.attachment-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 8px;
  width: 100%;
}

.attachment-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fff;
  min-width: 0;
}

.attachment-card.is-error {
  border-color: #fecaca;
  background: #fff7f7;
}

.thumb {
  width: 52px;
  height: 52px;
  flex: 0 0 52px;
  border-radius: 6px;
  overflow: hidden;
  background: #f1f5f9;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  position: relative;
}

.thumb-img {
  width: 100%;
  height: 100%;
}

.file-icon {
  font-size: 24px;
  color: #64748b;
}

.thumb-mask {
  position: absolute;
  inset: 0;
  background: rgba(15, 23, 42, 0.35);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
}

.info {
  flex: 1;
  min-width: 0;
}

.name {
  font-size: 13px;
  color: #1f2937;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sub {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ops {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 0;
}

.ops :deep(.el-button + .el-button) {
  margin-left: 0;
}

.preview-body {
  width: 100%;
  height: 72vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f8fafc;
  overflow: auto;
}

.preview-image {
  max-width: 100%;
  max-height: 100%;
  object-fit: contain;
}

.preview-pdf {
  width: 100%;
  height: 100%;
  border: 0;
  background: #fff;
}
</style>
