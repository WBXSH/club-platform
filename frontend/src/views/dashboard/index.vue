<template>
  <div>
    <PageHeader title="工作台" :subtitle="subtitle">
      <template #actions>
        <el-button v-if="userStore.isStudent" type="primary" @click="router.push('/activities/create')">
          <el-icon><DocumentAdd /></el-icon>发起申请
        </el-button>
        <el-button v-if="userStore.isAdmin" @click="router.push('/approvals/fund')">
          待办 {{ overview.pendingCount || 0 }}
        </el-button>
      </template>
    </PageHeader>

    <el-row :gutter="14">
      <el-col :span="6">
        <StatCard title="活动总数" :value="overview.activityTotal" icon="Tickets" color="#2563eb">
          <template #footer>已结项 {{ overview.settledCount || 0 }} 个</template>
        </StatCard>
      </el-col>
      <el-col :span="6">
        <StatCard title="经费使用率" :value="overview.fundUsageRate" unit="%" icon="PieChart" color="#16a34a">
          <template #footer>实际支出 {{ formatMoney(overview.totalActual) }} 元</template>
        </StatCard>
      </el-col>
      <el-col :span="6">
        <StatCard title="预算占用率" :value="overview.budgetOccupiedRate" unit="%" icon="Wallet" color="#f59e0b">
          <template #footer>在途 {{ formatMoney(overview.budgetOccupied) }} 元</template>
        </StatCard>
      </el-col>
      <el-col :span="6">
        <StatCard title="待我处理" :value="overview.pendingCount" unit="项" icon="Bell" color="#dc2626">
          <template #footer>平均审批 {{ overview.avgApprovalHours || 0 }} 小时</template>
        </StatCard>
      </el-col>
    </el-row>

    <el-row :gutter="14" class="mt-16">
      <el-col :span="15">
        <div class="page-card">
          <div class="flex-between mb-16">
            <strong>我的待办</strong>
            <el-button text type="primary" @click="goTodoList">查看全部</el-button>
          </div>
          <PageTable
            :columns="todoColumns"
            :data="todoList"
            :loading="loading"
            :error="error"
            :total="todoTotal"
            :page-num="1"
            :page-size="6"
            @retry="loadTodo"
            @page-change="() => {}"
            @size-change="() => {}"
          >
            <template #column-title="{ row }">
              <el-link type="primary" underline="never" @click="router.push(`/activities/${row.id}`)">
                {{ row.title }}
              </el-link>
            </template>
            <template #column-status="{ row }">
              <StatusTag :status="row.status" />
            </template>
            <template #column-applyAmount="{ row }">{{ formatMoney(row.applyAmount) }}</template>
            <template #column-createdAt="{ row }">{{ formatDateTime(row.createdAt) }}</template>
          </PageTable>
        </div>
      </el-col>

      <el-col :span="9">
        <div class="page-card">
          <strong>快捷入口</strong>
          <div class="shortcuts">
            <div v-for="item in shortcuts" :key="item.path" class="shortcut" @click="router.push(item.path)">
              <el-icon :size="20" :color="item.color"><component :is="item.icon" /></el-icon>
              <span>{{ item.label }}</span>
            </div>
          </div>
        </div>

        <div class="page-card">
          <strong>状态分布</strong>
          <BarChart class="mt-16" :data="statusBars" :horizontal="false" />
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import PageTable from '@/components/PageTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import BarChart from '@/components/BarChart.vue'
import { getOverview } from '@/api/statistics'
import { pageActivities } from '@/api/activity'
import { useUserStore } from '@/stores/user'
import { formatDateTime, formatMoney } from '@/utils/format'

const router = useRouter()
const userStore = useUserStore()

const overview = ref({})
const todoList = ref([])
const todoTotal = ref(0)
const loading = ref(false)
const error = ref('')

const subtitle = computed(() => {
  const role = { STUDENT: '学生', REVIEWER: '审核员', ADMIN: '管理员' }[userStore.role]
  return `${userStore.displayName}（${role}）· ${userStore.clubName || '全平台'}`
})

const todoColumns = [
  { prop: 'title', label: '活动名称', minWidth: 200 },
  { prop: 'status', label: '状态', width: 120 },
  { prop: 'applyAmount', label: '申请金额', width: 120, align: 'right' },
  { prop: 'createdAt', label: '创建时间', width: 150 }
]

const shortcuts = computed(() => {
  const common = [
    { label: '数据统计', path: '/statistics', icon: 'DataLine', color: '#2563eb' },
    { label: '个人中心', path: '/profile', icon: 'Setting', color: '#64748b' }
  ]
  if (userStore.isStudent) {
    return [
      { label: '发起申请', path: '/activities/create', icon: 'DocumentAdd', color: '#16a34a' },
      { label: '我的活动', path: '/activities', icon: 'Tickets', color: '#f59e0b' },
      ...common
    ]
  }
  if (userStore.isReviewer) {
    return [
      { label: '待我审核', path: '/approvals/review', icon: 'Stamp', color: '#f59e0b' },
      { label: '全部活动', path: '/activities', icon: 'Tickets', color: '#2563eb' },
      ...common
    ]
  }
  return [
    { label: '经费审批', path: '/approvals/fund', icon: 'Money', color: '#f59e0b' },
    { label: '结项审批', path: '/approvals/settlement', icon: 'Files', color: '#16a34a' },
    { label: '社团管理', path: '/clubs', icon: 'OfficeBuilding', color: '#2563eb' },
    { label: '用户管理', path: '/users', icon: 'User', color: '#7c3aed' }
  ]
})

const statusBars = computed(() =>
  (overview.value.statusDistribution || [])
    .filter((item) => Number(item.count) > 0)
    .map((item) => ({ label: item.label, value: Number(item.count) }))
)

function todoQuery() {
  if (userStore.isStudent) return { statusList: 'DRAFT,REVIEW_REJECTED,FUND_REJECTED', onlyMine: true }
  if (userStore.isReviewer) return { statusList: 'PENDING_REVIEW' }
  return { statusList: 'PENDING_FUND,PENDING_SETTLEMENT' }
}

async function loadOverview() {
  try {
    overview.value = await getOverview({ range: 'year' })
  } catch {
    overview.value = {}
  }
}

async function loadTodo() {
  loading.value = true
  error.value = ''
  try {
    const res = await pageActivities({ ...todoQuery(), pageNum: 1, pageSize: 6 })
    todoList.value = res.records || []
    todoTotal.value = res.total || 0
  } catch (err) {
    error.value = err.message || '加载失败'
    todoList.value = []
  } finally {
    loading.value = false
  }
}

function goTodoList() {
  if (userStore.isStudent) router.push('/activities')
  else if (userStore.isReviewer) router.push('/approvals/review')
  else router.push('/approvals/fund')
}

onMounted(() => {
  loadOverview()
  loadTodo()
})
</script>

<style scoped lang="scss">
.shortcuts {
  margin-top: 14px;
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.shortcut {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border: 1px solid #eef2f7;
  border-radius: 6px;
  cursor: pointer;
  font-size: 13px;
  color: #374151;
  transition: all 0.2s;
}

.shortcut:hover {
  border-color: #2563eb;
  background: #f8fafc;
}
</style>
