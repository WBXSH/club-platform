<template>
  <div>
    <PageHeader title="用户管理" subtitle="三角色账号：学生 / 审核员 / 管理员；审核员需审批后才能登录">
      <template #actions>
        <el-button type="primary" @click="openAdminDialog">
          <el-icon><Plus /></el-icon>新增管理员
        </el-button>
      </template>
    </PageHeader>

    <el-tabs v-model="activeTab" class="user-tabs">
      <!-- ================= 用户列表 ================= -->
      <el-tab-pane name="users">
        <template #label>
          <span>用户列表</span>
        </template>

        <SearchBar v-model="query" :fields="searchFields" :loading="loading" @search="handleSearch" @reset="loadData" />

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
          <template #column-role="{ row }">
            <StatusTag :status="row.role" namespace="role" />
          </template>
          <template #column-status="{ row }">
            <el-tag v-if="row.status === 2" type="warning" size="small">待审核</el-tag>
            <el-switch
              v-else
              :model-value="row.status === 1"
              :loading="switching === row.id"
              @change="(val) => handleToggle(row, val)"
            />
          </template>
          <template #column-createdAt="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </PageTable>
      </el-tab-pane>

      <!-- ================= 审核员申请 ================= -->
      <el-tab-pane name="pending">
        <template #label>
          <span>审核员申请</span>
          <el-tag v-if="pendingCount > 0" type="danger" size="small" effect="dark" class="tab-count">
            {{ pendingCount }}
          </el-tag>
        </template>

        <el-alert
          type="warning"
          :closable="false"
          show-icon
          title="审核员注册后为「待审核」状态，无法登录；通过后立即可用，驳回后账号被禁用（用户名不释放）"
          class="mb-16"
        />

        <PageTable
          :columns="pendingColumns"
          :data="pendingList"
          :loading="pendingLoading"
          :error="pendingError"
          :total="pendingList.length"
          :page-num="1"
          :page-size="10"
          @retry="loadPending"
          @page-change="() => {}"
          @size-change="() => {}"
        >
          <template #toolbar>
            <el-tag type="warning" effect="plain">待审核 {{ pendingList.length }} 条</el-tag>
            <el-button size="small" @click="loadPending">
              <el-icon><Refresh /></el-icon>刷新
            </el-button>
          </template>
          <template #column-clubName="{ row }">{{ row.clubName || '—' }}</template>
          <template #column-createdAt="{ row }">{{ formatDateTime(row.createdAt) }}</template>
          <template #column-ops="{ row }">
            <el-button type="success" size="small" :loading="auditing === row.id" @click="handleApprove(row)">
              通过
            </el-button>
            <el-button type="danger" size="small" plain @click="openReject(row)">驳回</el-button>
          </template>
        </PageTable>
      </el-tab-pane>
    </el-tabs>

    <!-- ================= 新增管理员 ================= -->
    <el-dialog v-model="adminDialogVisible" title="新增管理员" width="520px" :close-on-click-modal="false">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="管理员不能自助注册，只能由已登录的管理员创建；创建后直接启用。"
        class="mb-16"
      />
      <el-form ref="adminFormRef" :model="adminForm" :rules="adminRules" label-width="90px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model.trim="adminForm.username" placeholder="4-50 位字母/数字/下划线" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model.trim="adminForm.realName" placeholder="真实姓名" />
        </el-form-item>
        <el-form-item label="初始密码" prop="password">
          <el-input v-model="adminForm.password" type="password" show-password placeholder="6-32 位" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model.trim="adminForm.phone" placeholder="选填" maxlength="20" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model.trim="adminForm.email" placeholder="选填" maxlength="100" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adminDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="creatingAdmin" @click="handleCreateAdmin">创建</el-button>
      </template>
    </el-dialog>

    <!-- ================= 驳回原因 ================= -->
    <ApprovalDialog
      v-model:visible="rejectVisible"
      action="REJECT"
      title="驳回审核员申请"
      :submitting="auditing !== null"
      :tips="rejectTarget ? `申请人：${rejectTarget.realName}（${rejectTarget.username}）｜ 拟指导：${rejectTarget.clubName || '—'}` : ''"
      @submit="handleReject"
    />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import SearchBar from '@/components/SearchBar.vue'
import PageTable from '@/components/PageTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import ApprovalDialog from '@/components/ApprovalDialog.vue'
import { auditReviewer, createAdmin, getPendingReviewers, pageUsers, updateUserStatus } from '@/api/user'
import { formatDateTime } from '@/utils/format'

const activeTab = ref('users')

// ---------- 用户列表 ----------
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const pageNum = ref(1)
const pageSize = ref(10)
const switching = ref(null)

const query = reactive({ keyword: '', role: '', status: '' })

const searchFields = [
  { prop: 'keyword', label: '关键字', placeholder: '用户名 / 姓名 / 学号' },
  {
    prop: 'role',
    label: '角色',
    type: 'select',
    options: [
      { value: 'STUDENT', label: '学生' },
      { value: 'REVIEWER', label: '审核员' },
      { value: 'ADMIN', label: '管理员' }
    ]
  },
  {
    prop: 'status',
    label: '状态',
    type: 'select',
    options: [
      { value: 1, label: '启用' },
      { value: 0, label: '禁用' },
      { value: 2, label: '待审核' }
    ]
  }
]

const columns = [
  { prop: 'id', label: 'ID', width: 60 },
  { prop: 'username', label: '登录名', width: 110 },
  { prop: 'realName', label: '姓名', width: 90 },
  { prop: 'studentNo', label: '学号', width: 110 },
  { prop: 'role', label: '角色', width: 90 },
  { prop: 'clubName', label: '所属社团', width: 110 },
  { prop: 'phone', label: '手机号', width: 120 },
  { prop: 'email', label: '邮箱', minWidth: 170 },
  { prop: 'status', label: '状态', width: 90 },
  { prop: 'createdAt', label: '创建时间', width: 145 }
]

// ---------- 审核员申请 ----------
const pendingList = ref([])
const pendingCount = computed(() => pendingList.value.length)
const pendingLoading = ref(false)
const pendingError = ref('')
const auditing = ref(null)
const rejectVisible = ref(false)
const rejectTarget = ref(null)

const pendingColumns = [
  { prop: 'id', label: 'ID', width: 60 },
  { prop: 'username', label: '登录名', width: 120 },
  { prop: 'realName', label: '姓名', width: 100 },
  { prop: 'clubName', label: '拟指导社团', width: 130 },
  { prop: 'phone', label: '手机号', width: 130 },
  { prop: 'email', label: '邮箱', minWidth: 170 },
  { prop: 'createdAt', label: '申请时间', width: 150 },
  { prop: 'ops', label: '操作', width: 160, align: 'center' }
]

// ---------- 新增管理员 ----------
const adminDialogVisible = ref(false)
const creatingAdmin = ref(false)
const adminFormRef = ref(null)
const adminForm = reactive({ username: '', realName: '', password: '', phone: '', email: '' })

const adminRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 4, max: 50, message: '用户名长度 4-50 位', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]+$/, message: '用户名只能包含字母、数字与下划线', trigger: 'blur' }
  ],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度 6-32 位', trigger: 'blur' }
  ],
  phone: [{ pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
}

async function loadData() {
  loading.value = true
  error.value = ''
  try {
    const res = await pageUsers({
      keyword: query.keyword || undefined,
      role: query.role || undefined,
      status: query.status === '' ? undefined : query.status,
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

async function loadPending() {
  pendingLoading.value = true
  pendingError.value = ''
  try {
    pendingList.value = (await getPendingReviewers()) || []
  } catch (err) {
    pendingError.value = err.message || '加载失败'
    pendingList.value = []
  } finally {
    pendingLoading.value = false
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

async function handleToggle(row, enabled) {
  const target = enabled ? 1 : 0
  try {
    await ElMessageBox.confirm(`确认${enabled ? '启用' : '禁用'}用户「${row.realName}」？`, '状态变更', {
      type: 'warning'
    })
  } catch {
    return
  }
  switching.value = row.id
  try {
    await updateUserStatus(row.id, target)
    ElMessage.success('状态已更新')
    loadData()
  } catch {
    // 统一提示
  } finally {
    switching.value = null
  }
}

async function handleApprove(row) {
  try {
    await ElMessageBox.confirm(
      `确认通过「${row.realName}」的审核员申请？通过后该账号可立即登录并审核所指导社团的活动。`,
      '审核通过',
      { type: 'success' }
    )
  } catch {
    return
  }
  auditing.value = row.id
  try {
    await auditReviewer(row.id, { action: 'APPROVE', comment: '资质符合要求，同意开通审核权限' })
    ElMessage.success('已通过，该审核员现在可以登录')
    await Promise.all([loadPending(), loadData()])
  } catch {
    // 统一提示
  } finally {
    auditing.value = null
  }
}

function openReject(row) {
  rejectTarget.value = row
  rejectVisible.value = true
}

async function handleReject(payload) {
  if (!rejectTarget.value) return
  auditing.value = rejectTarget.value.id
  try {
    await auditReviewer(rejectTarget.value.id, { action: 'REJECT', comment: payload.comment })
    ElMessage.success('已驳回该申请')
    rejectVisible.value = false
    await Promise.all([loadPending(), loadData()])
  } catch {
    // 统一提示
  } finally {
    auditing.value = null
  }
}

function openAdminDialog() {
  Object.assign(adminForm, { username: '', realName: '', password: '', phone: '', email: '' })
  adminFormRef.value?.clearValidate()
  adminDialogVisible.value = true
}

async function handleCreateAdmin() {
  try {
    await adminFormRef.value.validate()
  } catch {
    return
  }
  creatingAdmin.value = true
  try {
    await createAdmin({
      username: adminForm.username,
      realName: adminForm.realName,
      password: adminForm.password,
      phone: adminForm.phone || undefined,
      email: adminForm.email || undefined
    })
    ElMessage.success('管理员创建成功，可使用该账号直接登录')
    adminDialogVisible.value = false
    await loadData()
  } catch {
    // 统一提示
  } finally {
    creatingAdmin.value = false
  }
}

onMounted(() => {
  loadData()
  loadPending()
})
</script>

<style scoped lang="scss">
.user-tabs {
  background: #fff;
  border-radius: 8px;
  padding: 10px 16px 16px;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.08);
}

:deep(.el-tabs__header) {
  margin-bottom: 14px;
}

.tab-count {
  margin-left: 6px;
  height: 18px;
  padding: 0 5px;
}
</style>
