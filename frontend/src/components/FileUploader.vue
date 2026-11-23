<template>
  <div class="file-uploader">
    <AttachmentList v-if="urls.length" :files="urls" removable @remove="removeAt" />

    <el-upload
      v-if="urls.length < max"
      class="upload-entry"
      :show-file-list="false"
      :http-request="handleUpload"
      :before-upload="beforeUpload"
      :disabled="uploading"
      accept=".jpg,.jpeg,.png,.gif,.webp,.pdf"
      multiple
    >
      <div class="upload-card" :class="{ 'is-disabled': uploading }">
        <el-icon class="plus"><Plus /></el-icon>
        <span>{{ uploading ? '上传中…' : '上传票据' }}</span>
      </div>
    </el-upload>

    <div class="hint">
      支持 JPG / PNG / GIF / WebP / PDF，单文件 ≤20MB，最多 {{ max }} 个；提交结项前上传，审核时可在线预览。
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import AttachmentList from './AttachmentList.vue'
import { deleteFile, fileIdFromUrl, uploadFile } from '@/api/file'

const props = defineProps({
  modelValue: { type: String, default: '' },
  max: { type: Number, default: 9 }
})
const emit = defineEmits(['update:modelValue'])

const ALLOWED = ['jpg', 'jpeg', 'png', 'gif', 'webp', 'pdf']
const MAX_SIZE = 20 * 1024 * 1024

const urls = ref(splitUrls(props.modelValue))
const uploadingCount = ref(0)
const uploading = computed(() => uploadingCount.value > 0)

function splitUrls(value) {
  return (value || '')
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
}

function emitUpdate() {
  emit('update:modelValue', urls.value.join(','))
}

watch(
  () => props.modelValue,
  (value) => {
    const next = splitUrls(value)
    if (next.join(',') !== urls.value.join(',')) {
      urls.value = next
    }
  }
)

function beforeUpload(file) {
  const ext = (file.name || '').split('.').pop().toLowerCase()
  if (!ALLOWED.includes(ext)) {
    ElMessage.error('仅支持 JPG、PNG、GIF、WebP、PDF 格式')
    return false
  }
  if (file.size > MAX_SIZE) {
    ElMessage.error('单个票据不能超过 20MB')
    return false
  }
  if (urls.value.length + uploadingCount.value >= props.max) {
    ElMessage.warning(`最多上传 ${props.max} 个票据`)
    return false
  }
  return true
}

async function handleUpload(options) {
  uploadingCount.value += 1
  try {
    const result = await uploadFile(options.file)
    urls.value = [...urls.value, result.url]
    emitUpdate()
    ElMessage.success('票据上传成功')
    options.onSuccess?.(result)
  } catch (err) {
    // 统一错误提示已由 request 拦截器完成，这里只通知 el-upload 结束
    options.onError?.(err)
  } finally {
    uploadingCount.value -= 1
  }
}

function removeAt(index) {
  const removed = urls.value[index]
  const next = [...urls.value]
  next.splice(index, 1)
  urls.value = next
  emitUpdate()

  // 立即清理未被结项单引用的 MinIO 对象，避免“移除后文件还占着存储”。
  // 如果该票据已被历史结项单引用，后端返回 false 且不会删除，静默忽略即可。
  const id = fileIdFromUrl(removed)
  if (id) {
    deleteFile(id).catch(() => {
      // 删除失败不阻塞表单；对象会由后续清理任务处理
    })
  }
}
</script>

<style scoped lang="scss">
.file-uploader {
  width: 100%;
}

.upload-entry {
  display: inline-block;
  margin-top: 8px;
}

.upload-card {
  width: 120px;
  height: 72px;
  border: 1px dashed #cbd5e1;
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  color: #475569;
  background: #f8fafc;
  cursor: pointer;
  transition: border-color 0.2s, color 0.2s;

  &:hover {
    border-color: #2563eb;
    color: #2563eb;
  }

  &.is-disabled {
    cursor: not-allowed;
    opacity: 0.6;
  }
}

.plus {
  font-size: 20px;
}

.hint {
  margin-top: 6px;
  font-size: 12px;
  color: #94a3b8;
  line-height: 1.5;
}
</style>
