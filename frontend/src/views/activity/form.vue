<template>
  <div>
    <PageHeader
      :title="mode === 'edit' ? '编辑申请' : '发起活动申请'"
      subtitle="明细合计必须等于申请金额，提交后进入审核流程"
      back
      @back="router.back()"
    />

    <div v-loading="loading" class="page-card">
      <el-alert
        v-if="mode === 'edit' && sourceStatus"
        :title="`当前状态：${statusLabel}，仅草稿与被驳回状态可编辑`"
        type="info"
        :closable="false"
        show-icon
        class="mb-16"
      />

      <ActivityFormFields
        ref="fieldsRef"
        v-model="form"
        :categories="dictStore.categories"
        :fund-subjects="dictStore.fundSubjects"
        :disabled="submitting"
      />

      <div class="actions">
        <el-button @click="router.back()">取消</el-button>
        <el-button :loading="submitting" @click="handleSave(false)">保存草稿</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSave(true)">
          保存并提交
        </el-button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import ActivityFormFields from '@/components/ActivityFormFields.vue'
import { createActivity, getActivity, submitActivity, updateActivity } from '@/api/activity'
import { useDictStore } from '@/stores/dict'
import { ACTIVITY_STATUS } from '@/utils/constants'
import { toDateTimeString } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const dictStore = useDictStore()

const fieldsRef = ref(null)
const form = ref({})
const loading = ref(false)
const submitting = ref(false)
const sourceStatus = ref('')

const mode = computed(() => (route.params.id ? 'edit' : 'create'))
const statusLabel = computed(() => ACTIVITY_STATUS[sourceStatus.value]?.label || sourceStatus.value)

async function loadDetail() {
  if (mode.value !== 'edit') return
  loading.value = true
  try {
    const detail = await getActivity(route.params.id)
    const activity = detail.activity
    sourceStatus.value = activity.status
    form.value = {
      title: activity.title,
      category: activity.category,
      location: activity.location,
      startTime: toDateTimeString(activity.startTime),
      endTime: toDateTimeString(activity.endTime),
      expectedParticipants: activity.expectedParticipants,
      description: activity.description || '',
      applyAmount: Number(activity.applyAmount),
      items: (detail.items || []).map((item) => ({
        itemName: item.itemName,
        itemType: item.itemType,
        amount: Number(item.amount),
        remark: item.remark || ''
      }))
    }
  } catch (err) {
    ElMessage.error(err.message || '加载失败')
  } finally {
    loading.value = false
  }
}

async function handleSave(submitNow) {
  try {
    await fieldsRef.value.validate()
  } catch {
    ElMessage.warning('请先修正表单校验错误')
    return
  }
  const payload = fieldsRef.value.getPayload()
  submitting.value = true
  try {
    let activityId = route.params.id
    if (mode.value === 'edit') {
      await updateActivity(activityId, payload)
    } else {
      const created = await createActivity(payload)
      activityId = created.id
    }
    if (submitNow) {
      await submitActivity(activityId)
      ElMessage.success('已提交，等待审核')
    } else {
      ElMessage.success('草稿已保存')
    }
    router.replace('/activities')
  } catch {
    // 统一错误提示
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await dictStore.loadDicts()
  await loadDetail()
})
</script>

<style scoped lang="scss">
.actions {
  margin-top: 18px;
  padding-top: 16px;
  border-top: 1px solid #eef2f7;
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
</style>
