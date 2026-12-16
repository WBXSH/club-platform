<template>
  <div v-loading="loading">
    <PageHeader :title="activity.title || '活动详情'" :subtitle="activity.activityNo" back @back="router.back()">
      <template #actions>
        <StatusTag v-if="activity.status" :status="activity.status" effect="dark" />
        <el-button v-if="can('edit')" @click="router.push(`/activities/${id}/edit`)">编辑</el-button>
        <el-button v-if="can('submit')" type="primary" :loading="acting" @click="handleSubmit">
          {{ activity.status === 'DRAFT' ? '提交申请' : '重新提交' }}
        </el-button>
        <el-button v-if="can('review')" type="success" @click="openApproval('APPROVE')">审核通过</el-button>
        <el-button v-if="can('review')" type="danger" plain @click="openApproval('REJECT')">审核驳回</el-button>
        <el-button v-if="can('fundApprove')" type="success" @click="openFund('APPROVE')">批准经费</el-button>
        <el-button v-if="can('fundApprove')" type="danger" plain @click="openFund('REJECT')">超额驳回</el-button>
        <el-button v-if="can('audit')" type="success" @click="openSettle('PASS')">结项通过</el-button>
        <el-button v-if="can('audit')" type="danger" plain @click="openSettle('REJECT')">结项驳回</el-button>
        <el-button v-if="can('start')" type="primary" :loading="acting" @click="handleStart">开始活动</el-button>
        <el-button v-if="can('finish')" type="primary" @click="openFinish">结束并提交结项</el-button>
        <el-button v-if="can('cancel')" type="warning" plain @click="handleCancel">取消活动</el-button>
        <el-button v-if="can('delete')" type="danger" plain :loading="acting" @click="handleDelete">删除</el-button>
      </template>
    </PageHeader>

    <div class="page-card">
      <el-steps :active="stepActive" :process-status="stepStatus" align-center finish-status="success">
        <el-step v-for="step in flowSteps" :key="step.status" :title="step.label" />
      </el-steps>
      <el-alert
        v-if="isRejected"
        class="mt-16"
        type="error"
        :closable="false"
        show-icon
        :title="`当前状态：${activity.statusLabel}，请修改后重新提交`"
      />
    </div>

    <el-row :gutter="14" class="mt-16">
      <el-col :span="15">
        <div class="page-card">
          <strong>基本信息</strong>
          <el-descriptions :column="2" border class="mt-16" size="small">
            <el-descriptions-item label="活动名称">{{ activity.title }}</el-descriptions-item>
            <el-descriptions-item label="活动类别">{{ activity.categoryLabel || activity.category }}</el-descriptions-item>
            <el-descriptions-item label="所属社团">{{ activity.clubName }}</el-descriptions-item>
            <el-descriptions-item label="申请人">{{ activity.applicantName }}</el-descriptions-item>
            <el-descriptions-item label="活动地点">{{ activity.location }}</el-descriptions-item>
            <el-descriptions-item label="预计人数">{{ activity.expectedParticipants }}</el-descriptions-item>
            <el-descriptions-item label="开始时间">{{ formatDateTime(activity.startTime) }}</el-descriptions-item>
            <el-descriptions-item label="结束时间">{{ formatDateTime(activity.endTime) }}</el-descriptions-item>
            <el-descriptions-item label="当前待办人">{{ activity.currentHandlerName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="创建时间">{{ formatDateTime(activity.createdAt) }}</el-descriptions-item>
            <el-descriptions-item label="申请金额">
              <span class="money">¥ {{ formatMoney(activity.applyAmount) }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="批准金额">
              <span class="money">¥ {{ formatMoney(activity.approvedAmount) }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="实际支出" :span="2">
              <span class="money">¥ {{ formatMoney(activity.actualAmount) }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="活动方案" :span="2">
              {{ activity.description || '—' }}
            </el-descriptions-item>
          </el-descriptions>
        </div>

        <div class="page-card">
          <div class="flex-between">
            <strong>经费明细</strong>
            <span class="text-secondary">合计 ¥ {{ formatMoney(itemsTotal) }}</span>
          </div>
          <el-table :data="items" size="small" border class="mt-16">
            <el-table-column prop="itemName" label="明细名称" min-width="140" />
            <el-table-column prop="itemTypeLabel" label="经费科目" width="110" />
            <el-table-column label="金额" width="120" align="right">
              <template #default="{ row }">{{ formatMoney(row.amount) }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="140" />
          </el-table>
        </div>

        <div v-if="settlement" class="page-card">
          <div class="flex-between">
            <strong>结项单 {{ settlement.settlementNo }}</strong>
            <StatusTag :status="settlement.status" namespace="settlement" />
          </div>
          <el-descriptions :column="2" border class="mt-16" size="small">
            <el-descriptions-item label="实际支出">¥ {{ formatMoney(settlement.actualAmount) }}</el-descriptions-item>
            <el-descriptions-item label="票据张数">{{ settlement.invoiceCount }}</el-descriptions-item>
            <el-descriptions-item label="提交时间">{{ formatDateTime(settlement.submittedAt) }}</el-descriptions-item>
            <el-descriptions-item label="审批时间">{{ formatDateTime(settlement.auditedAt) }}</el-descriptions-item>
            <el-descriptions-item label="结项总结" :span="2">{{ settlement.summary || '—' }}</el-descriptions-item>
            <el-descriptions-item label="审批意见" :span="2">{{ settlement.auditComment || '—' }}</el-descriptions-item>
            <el-descriptions-item label="票据附件" :span="2">
              <AttachmentList :files="settlement.attachments || []" empty-text="无票据附件" />
            </el-descriptions-item>
          </el-descriptions>
        </div>
      </el-col>

      <el-col :span="9">
        <div class="page-card">
          <strong>审批时间线</strong>
          <el-empty v-if="!records.length" description="暂无审批记录" :image-size="60" />
          <el-timeline v-else class="mt-16">
            <el-timeline-item
              v-for="record in records"
              :key="record.id"
              :timestamp="formatDateTime(record.createdAt)"
              :type="record.action === 'APPROVE' ? 'success' : 'danger'"
            >
              <div class="record-title">
                {{ record.stepLabel }} · {{ record.actionLabel }}
                <span class="text-secondary">by {{ record.handlerName }}</span>
              </div>
              <div class="text-secondary">{{ record.fromStatusLabel }} → {{ record.toStatusLabel }}</div>
              <div v-if="record.comment" class="record-comment">{{ record.comment }}</div>
            </el-timeline-item>
          </el-timeline>
        </div>

        <div class="page-card">
          <strong>状态变更日志</strong>
          <el-empty v-if="!logs.length" description="暂无日志" :image-size="60" />
          <el-timeline v-else class="mt-16">
            <el-timeline-item
              v-for="log in logs"
              :key="log.id"
              :timestamp="formatDateTime(log.createdAt)"
              type="primary"
              hollow
            >
              <div>{{ log.operatorName }}：{{ log.remark }}</div>
              <div class="text-secondary">
                {{ log.fromStatus || '—' }} → {{ log.toStatus }}
              </div>
            </el-timeline-item>
          </el-timeline>
        </div>
      </el-col>
    </el-row>

    <ApprovalDialog
      v-model:visible="approvalVisible"
      :action="approvalAction"
      :title="approvalTitle"
      :need-amount="approvalNeedAmount"
      :max-amount="approvalMaxAmount"
      :submitting="acting"
      @submit="handleApprovalSubmit"
    />

    <el-dialog v-model="finishVisible" title="结束活动并提交结项" width="520px">
      <el-form ref="finishRef" :model="finishForm" :rules="finishRules" label-width="96px">
        <el-form-item label="实际支出" prop="actualAmount">
          <el-input-number
            v-model="finishForm.actualAmount"
            :min="0.01"
            :max="Number(activity.approvedAmount) || undefined"
            :precision="2"
            :step="50"
            style="width: 100%"
          />
          <div class="hint">不得超过批准金额 ¥ {{ formatMoney(activity.approvedAmount) }}</div>
        </el-form-item>
        <el-form-item label="票据张数" prop="invoiceCount">
          <el-input-number v-model="finishForm.invoiceCount" :min="1" :max="200" style="width: 100%" />
        </el-form-item>
        <el-form-item label="结项总结" prop="summary">
          <el-input v-model="finishForm.summary" type="textarea" :rows="3" maxlength="1000" show-word-limit />
        </el-form-item>
        <el-form-item label="票据附件" prop="attachmentUrls">
          <FileUploader v-model="finishForm.attachmentUrls" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="finishVisible = false">取消</el-button>
        <el-button type="primary" :loading="acting" @click="handleFinish">提交结项</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import StatusTag from '@/components/StatusTag.vue'
import ApprovalDialog from '@/components/ApprovalDialog.vue'
import AttachmentList from '@/components/AttachmentList.vue'
import FileUploader from '@/components/FileUploader.vue'
import {
  cancelActivity,
  deleteActivity,
  finishActivity,
  fundApprove,
  getActivity,
  resubmitActivity,
  reviewActivity,
  startActivity,
  submitActivity
} from '@/api/activity'
import { auditSettlement } from '@/api/settlement'
import { FLOW_STEPS } from '@/utils/constants'
import { formatDateTime, formatMoney } from '@/utils/format'

const route = useRoute()
const router = useRouter()

const id = route.params.id
const loading = ref(false)
const acting = ref(false)
const activity = ref({})
const items = ref([])
const records = ref([])
const logs = ref([])
const settlement = ref(null)
const actions = ref([])

const approvalVisible = ref(false)
const approvalAction = ref('APPROVE')
const approvalTitle = ref('')
const approvalNeedAmount = ref(false)
const approvalMaxAmount = ref(null)
const approvalMode = ref('review')

const finishVisible = ref(false)
const finishRef = ref(null)
const finishForm = reactive({ actualAmount: 0, invoiceCount: 1, summary: '', attachmentUrls: '' })

const flowSteps = FLOW_STEPS

const itemsTotal = computed(() => items.value.reduce((acc, i) => acc + Number(i.amount || 0), 0))
const isRejected = computed(() => ['REVIEW_REJECTED', 'FUND_REJECTED'].includes(activity.value.status))

const stepActive = computed(() => {
  const idx = FLOW_STEPS.findIndex((s) => s.status === activity.value.status)
  return idx < 0 ? 0 : idx
})

const stepStatus = computed(() => {
  if (activity.value.status === 'CANCELLED') return 'error'
  if (isRejected.value) return 'error'
  if (activity.value.status === 'SETTLED') return 'success'
  return 'process'
})

const finishRules = {
  actualAmount: [
    {
      validator: (_r, value, cb) => {
        if (!value || Number(value) <= 0) return cb(new Error('请输入实际支出'))
        if (Number(value) > Number(activity.value.approvedAmount)) {
          return cb(new Error('实际支出不能超过批准金额'))
        }
        cb()
      },
      trigger: 'blur'
    }
  ],
  invoiceCount: [{ required: true, message: '请输入票据张数', trigger: 'blur' }],
  attachmentUrls: [
    {
      validator: (_r, value, cb) => {
        const count = (value || '').split(',').filter(Boolean).length
        return count > 0 ? cb() : cb(new Error('请至少上传一张票据'))
      },
      trigger: 'change'
    }
  ]
}

function can(action) {
  return actions.value.includes(action)
}

async function loadDetail() {
  loading.value = true
  try {
    const detail = await getActivity(id)
    activity.value = detail.activity || {}
    items.value = detail.items || []
    records.value = detail.records || []
    logs.value = detail.logs || []
    settlement.value = detail.settlement || null
    actions.value = detail.actions || []
  } catch (err) {
    ElMessage.error(err.message || '加载失败')
  } finally {
    loading.value = false
  }
}

async function runAction(fn, successText) {
  acting.value = true
  try {
    await fn()
    ElMessage.success(successText)
    await loadDetail()
  } catch {
    // 错误已统一提示
  } finally {
    acting.value = false
  }
}

function handleSubmit() {
  const isDraft = activity.value.status === 'DRAFT'
  const fn = isDraft ? submitActivity : resubmitActivity
  return runAction(() => fn(id), isDraft ? '已提交' : '已重新提交')
}

function handleStart() {
  return runAction(() => startActivity(id), '活动已开始')
}

function handleDelete() {
  ElMessageBox.confirm('删除后不可恢复，确认删除该草稿？', '删除确认', { type: 'warning' })
    .then(() => runAction(() => deleteActivity(id), '已删除').then(() => router.replace('/activities')))
    .catch(() => {})
}

function handleCancel() {
  const isAdmin = can('cancel') && !['DRAFT', 'REVIEW_REJECTED', 'FUND_REJECTED'].includes(activity.value.status)
  ElMessageBox.prompt(
    isAdmin ? '管理员取消活动必须填写原因' : '可填写取消原因（选填）',
    '取消活动',
    {
      inputPlaceholder: '请输入取消原因',
      inputValidator: (val) => (!isAdmin || (val && val.trim())) || '请填写取消原因',
      type: 'warning'
    }
  )
    .then(({ value }) => runAction(() => cancelActivity(id, { reason: value || '' }), '活动已取消'))
    .catch(() => {})
}

function openApproval(action) {
  approvalMode.value = 'review'
  approvalAction.value = action
  approvalTitle.value = action === 'APPROVE' ? '审核通过' : '审核驳回'
  approvalNeedAmount.value = false
  approvalMaxAmount.value = null
  approvalVisible.value = true
}

function openFund(action) {
  approvalMode.value = 'fund'
  approvalAction.value = action
  approvalTitle.value = action === 'APPROVE' ? '经费批准' : '经费超额驳回'
  approvalNeedAmount.value = action === 'APPROVE'
  approvalMaxAmount.value = Number(activity.value.applyAmount)
  approvalVisible.value = true
}

function openSettle(action) {
  if (!settlement.value) {
    ElMessage.warning('该活动还没有结项单')
    return
  }
  approvalMode.value = 'settle'
  approvalAction.value = action
  approvalTitle.value = action === 'PASS' ? '结项通过' : '结项驳回'
  approvalNeedAmount.value = false
  approvalMaxAmount.value = null
  approvalVisible.value = true
}

async function handleApprovalSubmit(payload) {
  approvalVisible.value = false
  if (approvalMode.value === 'review') {
    await runAction(() => reviewActivity(id, payload), '审核完成')
  } else if (approvalMode.value === 'fund') {
    await runAction(() => fundApprove(id, payload), '经费审批完成')
  } else {
    await runAction(() => auditSettlement(settlement.value.id, payload), '结项审批完成')
  }
}

function openFinish() {
  // 结项被驳回后重新提交：回填上一次的材料，用户只需补充/替换票据
  if (settlement.value && settlement.value.status === 'REJECT') {
    finishForm.actualAmount = Number(settlement.value.actualAmount) || 0
    finishForm.invoiceCount = settlement.value.invoiceCount || 1
    finishForm.summary = settlement.value.summary || ''
    finishForm.attachmentUrls = (settlement.value.attachments || []).join(',')
  }
  finishVisible.value = true
}

async function handleFinish() {
  try {
    await finishRef.value.validate()
  } catch {
    return
  }
  acting.value = true
  try {
    await finishActivity(id, { ...finishForm })
    ElMessage.success('结项材料已提交')
    finishVisible.value = false
    finishForm.attachmentUrls = ''
    await loadDetail()
  } finally {
    acting.value = false
  }
}

onMounted(loadDetail)
</script>

<style scoped lang="scss">
.record-title {
  font-weight: 600;
  font-size: 13px;
}

.record-comment {
  margin-top: 4px;
  font-size: 12px;
  color: #4b5563;
  background: #f8fafc;
  padding: 4px 8px;
  border-radius: 4px;
}

.hint {
  font-size: 12px;
  color: #6b7280;
}
</style>
