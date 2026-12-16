<template>
  <div>
    <PageHeader title="社团管理" subtitle="社团档案与年度预算额度；预算被在途单据占用后不可删除">
      <template #actions>
        <el-button type="primary" @click="openDialog()">
          <el-icon><Plus /></el-icon>新增社团
        </el-button>
      </template>
    </PageHeader>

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
        <template #column-budgetRate="{ row }">
          <el-progress
            :percentage="Math.min(100, Number(row.budgetRate))"
            :stroke-width="8"
            :color="Number(row.budgetRate) >= 90 ? '#dc2626' : '#2563eb'"
            style="width: 130px"
          />
        </template>
        <template #column-budgetUsed="{ row }">
          <span class="money">{{ formatMoney(row.budgetUsed) }}</span>
          <span class="text-secondary"> / {{ formatMoney(row.budgetTotal) }}</span>
        </template>
        <template #column-status="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
            {{ row.status === 1 ? '启用' : '停用' }}
          </el-tag>
        </template>
        <template #column-ops="{ row }">
          <el-button text type="primary" size="small" @click="openDialog(row)">编辑</el-button>
          <el-button text type="danger" size="small" @click="handleDelete(row)">删除</el-button>
        </template>
      </PageTable>
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑社团' : '新增社团'" width="560px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="社团名称" prop="name">
          <el-input v-model="form.name" maxlength="50" placeholder="请输入社团名称" />
        </el-form-item>
        <el-form-item label="类别" prop="category">
          <el-select v-model="form.category" placeholder="请选择" style="width: 100%">
            <el-option v-for="c in categories" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="社长" prop="leaderUserId">
          <el-select v-model="form.leaderUserId" placeholder="选择学生" clearable filterable style="width: 100%">
            <el-option v-for="u in students" :key="u.value" :label="u.label" :value="u.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="指导老师" prop="advisorUserId">
          <el-select v-model="form.advisorUserId" placeholder="选择审核员" clearable filterable style="width: 100%">
            <el-option v-for="u in teachers" :key="u.value" :label="u.label" :value="u.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="年度预算" prop="budgetTotal">
          <el-input-number v-model="form.budgetTotal" :min="0" :precision="2" :step="1000" style="width: 100%" />
        </el-form-item>
        <el-form-item label="简介" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" active-text="启用" inactive-text="停用" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import SearchBar from '@/components/SearchBar.vue'
import PageTable from '@/components/PageTable.vue'
import { createClub, deleteClub, pageClubs, updateClub } from '@/api/club'
import { getUserOptions } from '@/api/user'
import { formatMoney } from '@/utils/format'

const categories = ['学术', '文艺', '体育', '公益', '实践']

const rows = ref([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const pageNum = ref(1)
const pageSize = ref(10)

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const students = ref([])
const teachers = ref([])

const query = reactive({ keyword: '', category: '' })

const form = reactive({
  id: null,
  name: '',
  category: '文艺',
  leaderUserId: null,
  advisorUserId: null,
  budgetTotal: 10000,
  description: '',
  status: 1
})

const searchFields = [
  { prop: 'keyword', label: '关键字', placeholder: '社团名称' },
  {
    prop: 'category',
    label: '类别',
    type: 'select',
    options: categories.map((c) => ({ value: c, label: c }))
  }
]

const columns = [
  { prop: 'id', label: 'ID', width: 60 },
  { prop: 'name', label: '社团名称', minWidth: 120 },
  { prop: 'category', label: '类别', width: 80 },
  { prop: 'leaderName', label: '社长', width: 90 },
  { prop: 'advisorName', label: '指导老师', width: 100 },
  { prop: 'budgetUsed', label: '预算使用', width: 200 },
  { prop: 'budgetRate', label: '使用率', width: 160 },
  { prop: 'activityCount', label: '活动数', width: 80, align: 'center' },
  { prop: 'status', label: '状态', width: 80 },
  { prop: 'ops', label: '操作', width: 130, align: 'center' }
]

const rules = {
  name: [{ required: true, message: '请输入社团名称', trigger: 'blur' }],
  category: [{ required: true, message: '请选择类别', trigger: 'change' }],
  budgetTotal: [{ required: true, message: '请输入预算', trigger: 'blur' }]
}

async function loadData() {
  loading.value = true
  error.value = ''
  try {
    const res = await pageClubs({
      keyword: query.keyword || undefined,
      category: query.category || undefined,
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

function openDialog(row) {
  if (row) {
    Object.assign(form, {
      id: row.id,
      name: row.name,
      category: row.category,
      leaderUserId: row.leaderUserId,
      advisorUserId: row.advisorUserId,
      budgetTotal: Number(row.budgetTotal),
      description: row.description || '',
      status: row.status
    })
  } else {
    Object.assign(form, {
      id: null,
      name: '',
      category: '文艺',
      leaderUserId: null,
      advisorUserId: null,
      budgetTotal: 10000,
      description: '',
      status: 1
    })
  }
  dialogVisible.value = true
}

async function handleSave() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    const payload = { ...form }
    delete payload.id
    if (form.id) {
      await updateClub(form.id, payload)
      ElMessage.success('保存成功')
    } else {
      await createClub(payload)
      ElMessage.success('新增成功')
    }
    dialogVisible.value = false
    loadData()
  } catch {
    // 统一提示
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除社团「${row.name}」？有在途单据时会被拒绝。`, '删除确认', {
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await deleteClub(row.id)
    ElMessage.success('已删除')
    loadData()
  } catch {
    // 统一提示
  }
}

onMounted(async () => {
  loadData()
  try {
    const [s, t] = await Promise.all([getUserOptions('STUDENT'), getUserOptions('REVIEWER')])
    students.value = s
    teachers.value = t
  } catch {
    students.value = []
    teachers.value = []
  }
})
</script>
