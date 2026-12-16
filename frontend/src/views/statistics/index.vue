<template>
  <div>
    <PageHeader title="数据统计" subtitle="经费使用率 = 已结项实际支出 / 社团预算总额，按角色自动限定数据范围">
      <template #actions>
        <el-radio-group v-model="range" size="default" @change="loadAll">
          <el-radio-button value="month">本月</el-radio-button>
          <el-radio-button value="quarter">本季</el-radio-button>
          <el-radio-button value="year">本年</el-radio-button>
          <el-radio-button value="custom">自定义</el-radio-button>
        </el-radio-group>
        <el-select
          v-if="userStore.isAdmin"
          v-model="clubId"
          placeholder="全部社团"
          clearable
          style="width: 140px"
          @change="loadAll"
        >
          <el-option v-for="c in clubOptions" :key="c.value" :label="c.label" :value="c.value" />
        </el-select>
        <el-date-picker
          v-if="range === 'custom'"
          v-model="customRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 240px"
          @change="loadAll"
        />
      </template>
    </PageHeader>

    <el-skeleton v-if="loading && !overview.activityTotal" :rows="6" animated />

    <template v-else>
      <el-row :gutter="14">
        <el-col :span="6">
          <StatCard title="经费使用率（核心）" :value="overview.fundUsageRate" unit="%" icon="PieChart" color="#16a34a">
            <template #footer>
              实际 ¥{{ formatMoney(overview.totalActual) }} / 预算 ¥{{ formatMoney(overview.totalBudget) }}
            </template>
          </StatCard>
        </el-col>
        <el-col :span="6">
          <StatCard title="预算占用率" :value="overview.budgetOccupiedRate" unit="%" icon="Wallet" color="#f59e0b">
            <template #footer>在途占用 ¥{{ formatMoney(overview.budgetOccupied) }}</template>
          </StatCard>
        </el-col>
        <el-col :span="6">
          <StatCard title="活动总数" :value="overview.activityTotal" unit="个" icon="Tickets" color="#2563eb">
            <template #footer>已结项 {{ overview.settledCount || 0 }} 个</template>
          </StatCard>
        </el-col>
        <el-col :span="6">
          <StatCard title="申请通过率" :value="overview.approveRate" unit="%" icon="CircleCheck" color="#7c3aed">
            <template #footer>平均审批 {{ overview.avgApprovalHours || 0 }} 小时</template>
          </StatCard>
        </el-col>
      </el-row>

      <el-row :gutter="14" class="mt-16">
        <el-col :span="10">
          <div class="page-card">
            <strong>各社团经费使用率</strong>
            <div class="fund-list mt-16">
              <div v-for="club in fundByClub" :key="club.clubId" class="fund-item">
                <div class="fund-head">
                  <span>{{ club.clubName }}</span>
                  <span class="text-secondary">
                    ¥{{ formatMoney(club.actualAmount) }} / ¥{{ formatMoney(club.budgetTotal) }}
                  </span>
                </div>
                <el-progress
                  :percentage="Math.min(100, Number(club.usageRate))"
                  :stroke-width="10"
                  :color="progressColor(club.usageRate)"
                />
              </div>
              <el-empty v-if="!fundByClub.length" description="暂无数据" :image-size="64" />
            </div>
          </div>
        </el-col>

        <el-col :span="14">
          <div class="page-card">
            <strong>各社团实际支出排名（Top 5）</strong>
            <BarChart class="mt-16" :data="topClubs" :formatter="(v) => `¥${Number(v).toLocaleString()}`" />
          </div>
        </el-col>
      </el-row>

      <el-row :gutter="14" class="mt-16">
        <el-col :span="14">
          <div class="page-card">
            <strong>月度活动趋势（近 6 个月）</strong>
            <LineChart class="mt-16" :data="trendData" :height="220" />
          </div>
        </el-col>
        <el-col :span="10">
          <div class="page-card">
            <strong>活动状态分布</strong>
            <div class="ring-wrap">
              <RingChart
                :data="statusRingData"
                :size="150"
                :center-value="overview.activityTotal || 0"
                center-label="活动总数"
              />
            </div>
          </div>
        </el-col>
      </el-row>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import BarChart from '@/components/BarChart.vue'
import LineChart from '@/components/LineChart.vue'
import RingChart from '@/components/RingChart.vue'
import { getFundByClub, getOverview, getStatusDistribution, getTrend } from '@/api/statistics'
import { getClubOptions } from '@/api/club'
import { useUserStore } from '@/stores/user'
import { formatMoney } from '@/utils/format'

const userStore = useUserStore()

const range = ref('year')
const customRange = ref([])
const clubId = ref('')
const clubOptions = ref([])

const loading = ref(false)
const overview = ref({})
const fundByClub = ref([])
const distribution = ref([])

const statusRingData = computed(() =>
  distribution.value
    .filter((item) => item.count > 0)
    .map((item) => ({ label: item.label, value: item.count }))
)

const topClubs = computed(() =>
  [...fundByClub.value]
    .sort((a, b) => Number(b.actualAmount) - Number(a.actualAmount))
    .slice(0, 5)
    .map((item) => ({ label: item.clubName, value: Number(item.actualAmount) }))
)

const trendDataRaw = ref([])

const trendData = computed(() =>
  trendDataRaw.value.map((item) => ({ label: item.month.slice(5), value: item.activityCount }))
)

function progressColor(rate) {
  const value = Number(rate)
  if (value >= 90) return '#dc2626'
  if (value >= 60) return '#f59e0b'
  return '#16a34a'
}

function buildParams() {
  const [start, end] = customRange.value || []
  return {
    range: range.value,
    clubId: clubId.value || undefined,
    startDate: range.value === 'custom' ? start : undefined,
    endDate: range.value === 'custom' ? end : undefined
  }
}

async function loadAll() {
  loading.value = true
  const params = buildParams()
  try {
    const [ov, fund, trend, dist] = await Promise.all([
      getOverview(params),
      getFundByClub(params),
      getTrend(params),
      getStatusDistribution(params)
    ])
    overview.value = ov || {}
    fundByClub.value = fund || []
    trendDataRaw.value = trend || []
    distribution.value = dist || []
  } catch {
    overview.value = {}
    fundByClub.value = []
    trendDataRaw.value = []
    distribution.value = []
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  if (userStore.isAdmin) {
    try {
      clubOptions.value = await getClubOptions()
    } catch {
      clubOptions.value = []
    }
  }
  loadAll()
})
</script>

<style scoped lang="scss">
.fund-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  max-height: 320px;
  overflow-y: auto;
}

.fund-head {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  margin-bottom: 6px;
}

.ring-wrap {
  display: flex;
  justify-content: center;
  padding: 20px 0 6px;
}
</style>
