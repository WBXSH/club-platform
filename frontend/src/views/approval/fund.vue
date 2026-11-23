<template>
  <div>
    <PageHeader title="经费审批" subtitle="批准金额不得超过申请金额、单次活动上限与社团剩余预算" />

    <SearchBar v-model="query" :fields="searchFields" :loading="loading" @search="handleSearch" @reset="loadData" />

    <div class="page-card">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="异常分支①：申请金额超出单次上限（5000 元）或超出社团剩余预算时，请使用「超额驳回」并选择原因"
        class="mb-16"
      />

      <PageTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :error="error"
        :total="total"
        :page-num="pageNum"
        :page-size="pageSize"
        @page-change="onPageChange"
        @size-change="onSizeChange"
        @retry="loadData"
      >
        <template #toolbar>
          <el-tag type="warning" effect="plain">待经费审批 {{ total }} 条</el-tag>
        </template>

        <template #column-activityNo="{ row }">
          <el-link type="primary" underline="never" @click="router.push(`/activities/${row.id}`)">
            {{ row.activityNo }}
          </el-link>
        </template>
        <template #column-startTime="{ row }">{{ formatDateTime(row.startTime) }}</template>
        <template #column-applyAmount="{ row }">
          <span class="money">{{ formatMoney(row.applyAmount) }}</span>
        </template>
        <template #column-budget="{ row }">
          <el-tag :type="Number(row.applyAmount) > APPLY_LIMIT ? 'danger' : 'success'" size="small">
            {{ Number(row.applyAmount) > APPLY_LIMIT ? '超单次上限' : '额度内' }}
          </el-tag>
        </template>
        <template #column-id="{ row }">
          <el-button text type="success" size="small" @click="open(row, 'APPROVE')">批准</el-button>
          <el-button text type="danger" size="small" @click="open(row, 'REJECT')">超额驳回</el-button>
        </template>
      </PageTable>
    </div>

    <ApprovalDialog
      v-model:visible="dialogVisible"
      :action="action"
      :title="action === 'APPROVE' ? '经费批准' : '经费超额驳回'"
      :need-amount="action === 'APPROVE'"
      :max-amount="current ? Number(current.applyAmount) : null"
      :submitting="submitting"
      :tips="current ? `活动：${current.title} ｜ 申请金额 ¥${formatMoney(current.applyAmount)}` : ''"
      @submit="handleSubmit"
    />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import SearchBar from '@/components/SearchBar.vue'
import PageTable from '@/components/PageTable.vue'
import ApprovalDialog from '@/components/ApprovalDialog.vue'
import { fundApprove, pageActivities } from '@/api/activity'
import { getClubOptions } from '@/api/club'
import { formatDateTime, formatMoney } from '@/utils/format'

const APPLY_LIMIT = 5000

const router = useRouter()
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const pageNum = ref(1)
const pageSize = ref(10)
const clubOptions = ref([])

const dialogVisible = ref(false)
const submitting = ref(false)
const action = ref('APPROVE')
const current = ref(null)

const query = reactive({ keyword: '', clubId: '' })

const searchFields = computed(() => [
  { prop: 'keyword', label: '关键字', placeholder: '活动名称 / 单号' },
  {
    prop: 'clubId',
    label: '社团',
    type: 'select',
    options: clubOptions.value.map((c) => ({ value: c.value, label: c.label }))
  }
])

const columns = [
  { prop: 'activityNo', label: '业务单号', width: 150 },
  { prop: 'title', label: '活动名称', minWidth: 180 },
  { prop: 'clubName', label: '社团', width: 100 },
  { prop: 'applicantName', label: '申请人', width: 90 },
  { prop: 'startTime', label: '开始时间', width: 150 },
  { prop: 'applyAmount', label: '申请金额', width: 120, align: 'right' },
  { prop: 'budget', label: '额度校验', width: 110 },
  { prop: 'id', label: '操作', width: 150, align: 'center' }
]

async function loadData() {
  loading.value = true
  error.value = ''
  try {
    const res = await pageActivities({
      status: 'PENDING_FUND',
      keyword: query.keyword || undefined,
      clubId: query.clubId || undefined,
      pageNum: pageNum.value,
      pageSize: pageSize.value
    })
    rows.value = res.records || []
    total.value = res.total || 0
  } catch (err) {
    error.value = err.message || '加载失败'
    rows.value = []
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pageNum.value = 1
  loadData()
}

function onPageChange(page) {
  pageNum.value = page
  loadData()
}

function onSizeChange(size) {
  pageSize.value = size
  pageNum.value = 1
  loadData()
}

function open(row, act) {
  current.value = row
  action.value = act
  dialogVisible.value = true
}

async function handleSubmit(payload) {
  submitting.value = true
  try {
    await fundApprove(current.value.id, payload)
    ElMessage.success('审批完成')
    dialogVisible.value = false
    loadData()
  } catch {
    // 42200 等错误已由拦截器提示
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  try {
    clubOptions.value = await getClubOptions()
  } catch {
    clubOptions.value = []
  }
  loadData()
})
</script>
