<template>
  <div>
    <PageHeader :title="pageTitle" subtitle="支持关键字、状态、社团、类别、时间区间多条件筛选">
      <template #actions>
        <el-button v-if="userStore.isStudent" type="primary" @click="router.push('/activities/create')">
          <el-icon><DocumentAdd /></el-icon>发起申请
        </el-button>
        <el-button v-if="userStore.isAdmin" :loading="exporting" @click="handleExport">
          <el-icon><Download /></el-icon>导出 CSV
        </el-button>
      </template>
    </PageHeader>

    <SearchBar
      v-model="query"
      :fields="searchFields"
      :loading="loading"
      @search="handleSearch"
      @reset="handleReset"
    >
      <template #extra>
        <el-checkbox v-if="userStore.isStudent" v-model="query.onlyMine" @change="handleSearch">
          只看我发起的
        </el-checkbox>
      </template>
    </SearchBar>

    <div class="page-card">
      <PageTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :error="error"
        :total="total"
        :page-num="query.pageNum"
        :page-size="query.pageSize"
        @page-change="handlePageChange"
        @size-change="handleSizeChange"
        @retry="loadData"
      >
        <template #toolbar>
          <el-tag type="info" effect="plain">共 {{ total }} 条</el-tag>
          <span class="text-secondary">数据范围由后端按角色自动限定</span>
        </template>

        <template #column-activityNo="{ row }">
          <el-link type="primary" underline="never" @click="goDetail(row)">
            {{ row.activityNo }}
          </el-link>
        </template>
        <template #column-title="{ row }">
          <el-link underline="never" @click="goDetail(row)">{{ row.title }}</el-link>
        </template>
        <template #column-categoryLabel="{ row }">
          {{ row.categoryLabel || dictStore.categoryLabel(row.category) }}
        </template>
        <template #column-startTime="{ row }">{{ formatDateTime(row.startTime) }}</template>
        <template #column-applyAmount="{ row }">
          <span class="money">{{ formatMoney(row.applyAmount) }}</span>
        </template>
        <template #column-status="{ row }">
          <StatusTag :status="row.status" />
        </template>
        <template #column-id="{ row }">
          <div class="ops">
            <el-button text type="primary" size="small" @click="goDetail(row)">详情</el-button>
            <el-button
              v-if="canSubmit(row)"
              text
              type="success"
              size="small"
              :loading="actionId === row.id"
              @click="handleSubmit(row)"
            >
              {{ row.status === 'DRAFT' ? '提交' : '重提' }}
            </el-button>
            <el-button
              v-if="canReview(row)"
              text
              type="warning"
              size="small"
              @click="goDetail(row)"
            >
              去审核
            </el-button>
          </div>
        </template>
      </PageTable>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import SearchBar from '@/components/SearchBar.vue'
import PageTable from '@/components/PageTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { pageActivities, submitActivity, resubmitActivity, exportActivities } from '@/api/activity'
import { getClubOptions } from '@/api/club'
import { useUserStore } from '@/stores/user'
import { useDictStore } from '@/stores/dict'
import { ACTIVITY_STATUS } from '@/utils/constants'
import { formatDateTime, formatMoney } from '@/utils/format'

const router = useRouter()
const userStore = useUserStore()
const dictStore = useDictStore()

const rows = ref([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const exporting = ref(false)
const actionId = ref(null)
const clubOptions = ref([])

const query = reactive({
  keyword: '',
  status: '',
  clubId: '',
  category: '',
  dateRange: [],
  startDate: '',
  endDate: '',
  onlyMine: false,
  pageNum: 1,
  pageSize: 10
})

const pageTitle = computed(() => (userStore.isStudent ? '我的活动' : '全部活动（管理视角）'))

const statusOptions = computed(() =>
  Object.entries(ACTIVITY_STATUS).map(([value, meta]) => ({ value, label: meta.label }))
)

const searchFields = computed(() => {
  const fields = [
    { prop: 'keyword', label: '关键字', placeholder: '活动名称 / 单号 / 地点' },
    { prop: 'status', label: '状态', type: 'select', options: statusOptions.value },
    { prop: 'category', label: '类别', type: 'select', options: dictStore.categories.map((c) => ({ value: c.dictCode, label: c.dictLabel })) },
    { prop: 'dateRange', label: '开始时间', type: 'daterange' }
  ]
  if (!userStore.isStudent) {
    fields.splice(2, 0, {
      prop: 'clubId',
      label: '社团',
      type: 'select',
      options: clubOptions.value.map((c) => ({ value: c.value, label: c.label }))
    })
  }
  return fields
})

const columns = [
  { prop: 'activityNo', label: '业务单号', width: 150 },
  { prop: 'title', label: '活动名称', minWidth: 200 },
  { prop: 'clubName', label: '社团', width: 100 },
  { prop: 'applicantName', label: '申请人', width: 90 },
  { prop: 'categoryLabel', label: '类别', width: 100 },
  { prop: 'startTime', label: '开始时间', width: 150 },
  { prop: 'applyAmount', label: '申请金额', width: 120, align: 'right' },
  { prop: 'status', label: '状态', width: 120 },
  { prop: 'id', label: '操作', width: 150, align: 'center' }
]

function buildParams() {
  const [startDate, endDate] = query.dateRange || []
  return {
    keyword: query.keyword || undefined,
    status: query.status || undefined,
    clubId: query.clubId || undefined,
    category: query.category || undefined,
    startDate: startDate || undefined,
    endDate: endDate || undefined,
    onlyMine: query.onlyMine || undefined,
    pageNum: query.pageNum,
    pageSize: query.pageSize
  }
}

async function loadData() {
  loading.value = true
  error.value = ''
  try {
    const res = await pageActivities(buildParams())
    rows.value = res.records || []
    total.value = res.total || 0
  } catch (err) {
    error.value = err.message || '加载失败，请重试'
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.pageNum = 1
  loadData()
}

function handleReset() {
  query.pageNum = 1
  query.dateRange = []
  loadData()
}

function handlePageChange(page) {
  query.pageNum = page
  loadData()
}

function handleSizeChange(size) {
  query.pageSize = size
  query.pageNum = 1
  loadData()
}

function goDetail(row) {
  router.push(`/activities/${row.id}`)
}

function canSubmit(row) {
  if (!userStore.isStudent) return false
  return ['DRAFT', 'REVIEW_REJECTED', 'FUND_REJECTED'].includes(row.status)
}

function canReview(row) {
  return (userStore.isReviewer || userStore.isAdmin) && row.status === 'PENDING_REVIEW'
}

async function handleSubmit(row) {
  try {
    await ElMessageBox.confirm(`确认提交「${row.title}」进入审核流程？`, '提交确认', { type: 'info' })
  } catch {
    return
  }
  actionId.value = row.id
  try {
    if (row.status === 'DRAFT') {
      await submitActivity(row.id)
    } else {
      await resubmitActivity(row.id)
    }
    ElMessage.success('已提交')
    loadData()
  } catch {
    // 错误提示已由拦截器统一处理
  } finally {
    actionId.value = null
  }
}

async function handleExport() {
  exporting.value = true
  try {
    const blob = await exportActivities(buildParams())
    const url = URL.createObjectURL(new Blob([blob], { type: 'text/csv;charset=utf-8' }))
    const link = document.createElement('a')
    link.href = url
    link.download = `活动单据_${new Date().toISOString().slice(0, 10)}.csv`
    link.click()
    URL.revokeObjectURL(url)
    ElMessage.success('导出成功')
  } catch (err) {
    ElMessage.error(err.message || '导出失败')
  } finally {
    exporting.value = false
  }
}

onMounted(async () => {
  await dictStore.loadDicts()
  if (!userStore.isStudent) {
    try {
      clubOptions.value = await getClubOptions()
    } catch {
      clubOptions.value = []
    }
  }
  loadData()
})
</script>

<style scoped lang="scss">
.ops {
  display: flex;
  gap: 2px;
  justify-content: center;
}
</style>
