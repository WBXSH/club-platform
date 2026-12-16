<template>
  <el-dialog
    :model-value="visible"
    :title="mode === 'edit' ? '编辑申请' : '发起活动申请'"
    width="860px"
    top="6vh"
    destroy-on-close
    @update:model-value="(val) => $emit('update:visible', val)"
  >
    <ActivityFormFields
      ref="fieldsRef"
      v-model="form"
      :categories="categories"
      :fund-subjects="fundSubjects"
      :disabled="submitting"
    />

    <template #footer>
      <slot name="footer">
        <el-button @click="$emit('update:visible', false)">取消</el-button>
        <el-button :loading="submitting" @click="handleSaveDraft">保存草稿</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">保存并提交</el-button>
      </slot>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import ActivityFormFields from './ActivityFormFields.vue'

const props = defineProps({
  visible: { type: Boolean, default: false },
  mode: { type: String, default: 'create' },
  model: { type: Object, default: () => ({}) },
  categories: { type: Array, default: () => [] },
  fundSubjects: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false }
})

const emit = defineEmits(['update:visible', 'submit'])

const fieldsRef = ref(null)
const form = ref({})

watch(
  () => props.visible,
  (val) => {
    if (val) {
      form.value = JSON.parse(JSON.stringify(props.model || {}))
    }
  }
)

async function buildPayload() {
  try {
    await fieldsRef.value.validate()
  } catch {
    ElMessage.warning('请先修正表单校验错误')
    return null
  }
  return fieldsRef.value.getPayload()
}

async function handleSaveDraft() {
  const payload = await buildPayload()
  if (payload) emit('submit', { mode: props.mode, payload, submitNow: false })
}

async function handleSubmit() {
  const payload = await buildPayload()
  if (payload) emit('submit', { mode: props.mode, payload, submitNow: true })
}
</script>
