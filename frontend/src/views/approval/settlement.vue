<template>
  <div>
    <PageHeader title="结项审批" subtitle="核对票据与金额后通过或驳回；驳回会退回执行中状态" />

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
          <el-tag type="warning" effect="plain">待审批 {{ total }} 条</el-tag>
        </template>

        <template #column-settlementNo="{ row }">
          <el-link type="primary" underline="never" @click="router.push(`/activities/${row.activityId}`)">
            {{ row.settlementNo }}
          </el-link>
        </template>
        <template #column-actualAmount="{ row }">
          <span class="money">{{ formatMoney(row.actualAmount) }}</span>
        </template>
        <template #column-approvedAmount="{ row }">{{ formatMoney(row.approvedAmount) }}</template>
        <template #column-submittedAt="{ row }">{{ formatDateTime(row.submittedAt) }}</template>
        <template #column-status="{ row }">
          <StatusTag :status="row.status" namespace="settlement" />
        </template>
        <template #column-id="{ row }">
          <el-button text type="primary" size="small" @click="openDetail(row)">查看</el-button>
          <el-button text type="success" size="small" @click="openAudit(row, 'PASS')">通过</el-button>
          <el-button text type="danger" size="small" @click="openAudit(row, 'REJECT')">驳回</el-button>
        </template>
      </PageTable>
    </div>

    <ApprovalDialog
      v-model:visible="auditVisible"
      :action="auditAction"
      :title="auditAction === 'PASS' ? '结项审批通过' : '结项驳回'"
      :submitting="submitting"
      :tips="current ? `结项单 ${current.settlementNo} ｜ 实际支出 ¥${formatMoney(current.actualAmount)}` : ''"
      @submit="handleAudit"
    />

    <el-drawer v-model="drawerVisible" title="结项单详情" size="480px">
      <el-descriptions v-if="current" :column="1" border size="small">
        <el-descriptions-item label="结项单号">{{ current.settlementNo }}</el-descriptions-item>
        <el-descriptions-item label="关联活动">{{ current.activityTitle }}</el-descriptions-item>
        <el-descriptions-item label="业务单号">{{ current.activityNo }}</el-descriptions-item>
        <el-descriptions-item label="社团">{{ current.clubName }}</el-descriptions-item>
        <el-descriptions-item label="申请人">{{ current.applicantName }}</el-descriptions-item>
        <el-descriptions-item label="批准金额">¥ {{ formatMoney(current.approvedAmount) }}</el-descriptions-item>
        <el-descriptions-item label="实际支出">¥ {{ formatMoney(current.actualAmount) }}</el-descriptions-item>
        <el-descriptions-item label="票据张数">{{ current.invoiceCount }}</el-descriptions-item>
        <el-descriptions-item label="结项总结">{{ current.summary || '—' }}</el-descriptions-item>
        <el-descriptions-item label="票据附件">
          <AttachmentList :files="current.attachments || []" empty-text="无票据附件" />
        </el-descriptions-item>
        <el-descriptions-item label="提交时间">{{ formatDateTime(current.submittedAt) }}</el-descriptions-item>
      </el-descriptions>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import SearchBar from '@/components/SearchBar.vue'
import PageTable from '@/components/PageTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import ApprovalDialog from '@/components/ApprovalDialog.vue'
import AttachmentList from '@/components/AttachmentList.vue'
import { auditSettlement, getSettlement, pageSettlements } from '@/api/settlement'
import { getClubOptions } from '@/api/club'
import { formatDateTime, formatMoney } from '@/utils/format'

const router = useRouter()
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const pageNum = ref(1)
const pageSize = ref(10)
const clubOptions = ref([])

const auditVisible = ref(false)
const drawerVisible = ref(false)
const submitting = ref(false)
const auditAction = ref('PASS')
const current = ref(null)

const query = reactive({ keyword: '', clubId: '' })

const searchFields = computed(() => [
  { prop: 'keyword', label: '关键字', placeholder: '活动名称 / 结项单号' },
  {
    prop: 'clubId',
    label: '社团',
    type: 'select',
    options: clubOptions.value.map((c) => ({ value: c.value, label: c.label }))
  }
])

const columns = [
  { prop: 'settlementNo', label: '结项单号', width: 150 },
  { prop: 'activityTitle', label: '活动名称', minWidth: 170 },
  { prop: 'clubName', label: '社团', width: 95 },
  { prop: 'applicantName', label: '申请人', width: 85 },
  { prop: 'approvedAmount', label: '批准金额', width: 110, align: 'right' },
  { prop: 'actualAmount', label: '实际支出', width: 110, align: 'right' },
  { prop: 'submittedAt', label: '提交时间', width: 145 },
  { prop: 'status', label: '状态', width: 95 },
  { prop: 'id', label: '操作', width: 160, align: 'center' }
]

async function loadData() {
  loading.value = true
  error.value = ''
  try {
    const res = await pageSettlements({
      status: 'PENDING',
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

async function openDetail(row) {
  // 列表行只带 attachmentUrls，attachments 数组要由详情接口拆分后返回
  current.value = row
  drawerVisible.value = true
  try {
    current.value = await getSettlement(row.id)
  } catch {
    // 详情失败时保留列表行，至少能看到单号与金额
  }
}

function openAudit(row, action) {
  current.value = row
  auditAction.value = action
  auditVisible.value = true
}

async function handleAudit(payload) {
  submitting.value = true
  try {
    await auditSettlement(current.value.id, payload)
    ElMessage.success('结项审批完成')
    auditVisible.value = false
    loadData()
  } catch {
    // 统一提示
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

<style scoped lang="scss">
</style>
