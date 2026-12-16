<template>
  <div>
    <PageHeader title="待我审核" subtitle="审核员只处理所指导社团的活动，管理员可处理全部待审核单据" />

    <SearchBar v-model="query" :fields="searchFields" :loading="loading" @search="handleSearch" @reset="loadData" />

    <div class="page-card">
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
          <el-tag type="warning" effect="plain">待审核 {{ total }} 条</el-tag>
        </template>

        <template #column-activityNo="{ row }">
          <el-link type="primary" underline="never" @click="router.push(`/activities/${row.id}`)">
            {{ row.activityNo }}
          </el-link>
        </template>
        <template #column-title="{ row }">{{ row.title }}</template>
        <template #column-categoryLabel="{ row }">
          {{ row.categoryLabel || dictStore.categoryLabel(row.category) }}
        </template>
        <template #column-startTime="{ row }">{{ formatDateTime(row.startTime) }}</template>
        <template #column-applyAmount="{ row }">
          <span class="money">{{ formatMoney(row.applyAmount) }}</span>
        </template>
        <template #column-id="{ row }">
          <el-button text type="success" size="small" @click="open(row, 'APPROVE')">通过</el-button>
          <el-button text type="danger" size="small" @click="open(row, 'REJECT')">驳回</el-button>
        </template>
      </PageTable>
    </div>

    <ApprovalDialog
      v-model:visible="dialogVisible"
      :action="action"
      :title="action === 'APPROVE' ? '审核通过' : '审核驳回'"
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
import { pageActivities, reviewActivity } from '@/api/activity'
import { getClubOptions } from '@/api/club'
import { useDictStore } from '@/stores/dict'
import { formatDateTime, formatMoney } from '@/utils/format'

const router = useRouter()
const dictStore = useDictStore()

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
  { prop: 'title', label: '活动名称', minWidth: 200 },
  { prop: 'clubName', label: '社团', width: 100 },
  { prop: 'applicantName', label: '申请人', width: 90 },
  { prop: 'categoryLabel', label: '类别', width: 100 },
  { prop: 'startTime', label: '开始时间', width: 150 },
  { prop: 'applyAmount', label: '申请金额', width: 120, align: 'right' },
  { prop: 'id', label: '操作', width: 130, align: 'center' }
]

async function loadData() {
  loading.value = true
  error.value = ''
  try {
    const res = await pageActivities({
      status: 'PENDING_REVIEW',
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
    await reviewActivity(current.value.id, { action: payload.action, comment: payload.comment })
    ElMessage.success('审核完成')
    dialogVisible.value = false
    loadData()
  } catch {
    // 统一提示
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await dictStore.loadDicts()
  try {
    clubOptions.value = await getClubOptions()
  } catch {
    clubOptions.value = []
  }
  loadData()
})
</script>
