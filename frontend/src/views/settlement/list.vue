<template>
  <div>
    <PageHeader
      :title="userStore.isStudent ? '我的结项报销' : '结项报销'"
      subtitle="结项单与活动一一对应，唯一索引保证不会重复结项"
    />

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
        <template #column-settlementNo="{ row }">
          <el-link type="primary" underline="never" @click="router.push(`/activities/${row.activityId}`)">
            {{ row.settlementNo }}
          </el-link>
        </template>
        <template #column-actualAmount="{ row }">
          <span class="money">{{ formatMoney(row.actualAmount) }}</span>
        </template>
        <template #column-submittedAt="{ row }">{{ formatDateTime(row.submittedAt) }}</template>
        <template #column-auditedAt="{ row }">{{ formatDateTime(row.auditedAt) }}</template>
        <template #column-status="{ row }">
          <StatusTag :status="row.status" namespace="settlement" />
        </template>
        <template #column-auditComment="{ row }">
          <span class="text-secondary">{{ row.auditComment || '—' }}</span>
        </template>
      </PageTable>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import PageHeader from '@/components/PageHeader.vue'
import SearchBar from '@/components/SearchBar.vue'
import PageTable from '@/components/PageTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { pageSettlements } from '@/api/settlement'
import { getClubOptions } from '@/api/club'
import { useUserStore } from '@/stores/user'
import { SETTLEMENT_STATUS } from '@/utils/constants'
import { formatDateTime, formatMoney } from '@/utils/format'

const router = useRouter()
const userStore = useUserStore()

const rows = ref([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const pageNum = ref(1)
const pageSize = ref(10)
const clubOptions = ref([])

const query = reactive({ keyword: '', status: '', clubId: '' })

const statusOptions = Object.entries(SETTLEMENT_STATUS).map(([value, meta]) => ({ value, label: meta.label }))

const searchFields = computed(() => {
  const fields = [
    { prop: 'keyword', label: '关键字', placeholder: '活动名称 / 结项单号' },
    { prop: 'status', label: '状态', type: 'select', options: statusOptions }
  ]
  if (userStore.isAdmin) {
    fields.push({
      prop: 'clubId',
      label: '社团',
      type: 'select',
      options: clubOptions.value.map((c) => ({ value: c.value, label: c.label }))
    })
  }
  return fields
})

const columns = [
  { prop: 'settlementNo', label: '结项单号', width: 150 },
  { prop: 'activityTitle', label: '活动名称', minWidth: 170 },
  { prop: 'clubName', label: '社团', width: 95 },
  { prop: 'actualAmount', label: '实际支出', width: 110, align: 'right' },
  { prop: 'invoiceCount', label: '票据', width: 70, align: 'center' },
  { prop: 'submittedAt', label: '提交时间', width: 145 },
  { prop: 'auditedAt', label: '审批时间', width: 145 },
  { prop: 'status', label: '状态', width: 95 },
  { prop: 'auditComment', label: '审批意见', minWidth: 160 }
]

async function loadData() {
  loading.value = true
  error.value = ''
  try {
    const res = await pageSettlements({
      keyword: query.keyword || undefined,
      status: query.status || undefined,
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

onMounted(async () => {
  if (userStore.isAdmin) {
    try {
      clubOptions.value = await getClubOptions()
    } catch {
      clubOptions.value = []
    }
  }
  loadData()
})
</script>
