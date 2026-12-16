<template>
  <el-dialog
    :model-value="visible"
    :title="title || defaultTitle"
    width="520px"
    :close-on-click-modal="false"
    @update:model-value="(val) => $emit('update:visible', val)"
  >
    <el-alert
      v-if="tips"
      :title="tips"
      :type="isApprove ? 'info' : 'warning'"
      :closable="false"
      show-icon
      class="tips"
    />

    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item v-if="needAmount" label="批准金额" prop="approvedAmount">
        <el-input-number
          v-model="form.approvedAmount"
          :min="0.01"
          :max="Number(maxAmount) || undefined"
          :precision="2"
          :step="100"
          style="width: 100%"
        />
        <div class="hint">
          可批上限：{{ formatMoney(maxAmount) }} 元（不得超过申请金额与社团剩余预算）
        </div>
      </el-form-item>

      <el-form-item label="意见" prop="comment">
        <el-input
          v-model="form.comment"
          type="textarea"
          :rows="4"
          maxlength="500"
          show-word-limit
          :placeholder="isApprove ? '可填写审批意见（选填）' : '请填写驳回原因（必填）'"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="$emit('update:visible', false)">取消</el-button>
      <el-button :type="isApprove ? 'primary' : 'danger'" :loading="submitting" @click="handleSubmit">
        {{ isApprove ? '确认通过' : '确认驳回' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { formatMoney } from '@/utils/format'

const props = defineProps({
  visible: { type: Boolean, default: false },
  action: { type: String, default: 'APPROVE' },
  title: { type: String, default: '' },
  needAmount: { type: Boolean, default: false },
  maxAmount: { type: [Number, String], default: null },
  tips: { type: String, default: '' },
  submitting: { type: Boolean, default: false }
})

const emit = defineEmits(['update:visible', 'submit'])

const formRef = ref(null)
const form = reactive({ approvedAmount: null, comment: '' })

const isApprove = computed(() => props.action !== 'REJECT')

const defaultTitle = computed(() =>
  props.action === 'REJECT' ? '驳回' : props.action === 'PASS' ? '结项通过' : '审批通过'
)

watch(
  () => props.visible,
  (val) => {
    if (val) {
      form.approvedAmount = props.needAmount ? Number(props.maxAmount) : null
      form.comment = ''
      formRef.value?.clearValidate()
    }
  }
)

const rules = {
  approvedAmount: [
    {
      validator: (_r, value, cb) => {
        if (!props.needAmount) return cb()
        if (value === null || value === undefined) return cb(new Error('请输入批准金额'))
        if (Number(value) <= 0) return cb(new Error('金额必须大于 0'))
        if (props.maxAmount !== null && Number(value) > Number(props.maxAmount)) {
          return cb(new Error(`不得超过 ${formatMoney(props.maxAmount)} 元`))
        }
        cb()
      },
      trigger: 'blur'
    }
  ],
  comment: [
    {
      validator: (_r, value, cb) => {
        if (!isApprove.value && (!value || !value.trim())) {
          return cb(new Error('驳回必须填写原因'))
        }
        cb()
      },
      trigger: 'blur'
    }
  ]
}

async function handleSubmit() {
  try {
    await formRef.value.validate()
  } catch {
    ElMessage.warning('请检查表单填写')
    return
  }
  emit('submit', {
    action: isApprove.value ? (props.action === 'PASS' || props.action === 'APPROVE' ? props.action : 'APPROVE') : 'REJECT',
    approvedAmount: props.needAmount ? form.approvedAmount : undefined,
    comment: form.comment
  })
}
</script>

<style scoped lang="scss">
.tips {
  margin-bottom: 14px;
}

.hint {
  font-size: 12px;
  color: #6b7280;
  line-height: 1.5;
}
</style>
