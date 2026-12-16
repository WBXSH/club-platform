<template>
  <div class="register-page">
    <div class="register-card">
      <div class="brand">
        <el-icon :size="30" color="#2563eb"><OfficeBuilding /></el-icon>
        <h1>{{ isReviewer ? '审核员注册' : '学生注册' }}</h1>
        <p>{{ isReviewer ? '注册申请提交后需管理员审核，通过后才能登录' : '注册后即可发起活动申请、提交结项并查看本人单据' }}</p>
      </div>

      <el-radio-group v-model="role" class="role-switch" @change="handleRoleChange">
        <el-radio-button value="STUDENT">我是学生</el-radio-button>
        <el-radio-button value="REVIEWER">我是指导老师（审核员）</el-radio-button>
      </el-radio-group>

      <el-alert
        v-if="isReviewer"
        class="role-tip"
        type="warning"
        :closable="false"
        show-icon
        title="审核员账号需要管理员审批：提交后账号为「待审核」状态，审核通过后方可登录并审核活动。"
      />
      <el-alert
        v-else
        class="role-tip"
        type="info"
        :closable="false"
        show-icon
        title="学生账号注册后立即可用；管理员账号不能自助注册，只能由已登录的管理员创建。"
      />

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        size="large"
        @keyup.enter="handleRegister"
      >
        <el-row :gutter="14">
          <el-col :span="12">
            <el-form-item label="用户名" prop="username">
              <el-input v-model.trim="form.username" placeholder="4-50 位字母/数字/下划线" clearable>
                <template #prefix><el-icon><User /></el-icon></template>
              </el-input>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="姓名" prop="realName">
              <el-input v-model.trim="form.realName" placeholder="真实姓名" clearable />
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="14">
          <el-col :span="12">
            <el-form-item label="密码" prop="password">
              <el-input v-model="form.password" type="password" placeholder="6-32 位" show-password>
                <template #prefix><el-icon><Lock /></el-icon></template>
              </el-input>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="确认密码" prop="confirmPassword">
              <el-input v-model="form.confirmPassword" type="password" placeholder="再次输入密码" show-password />
            </el-form-item>
          </el-col>
        </el-row>

        <!-- 学生：学号 + 所属社团；审核员：拟指导社团 + 手机号 -->
        <el-row :gutter="14">
          <el-col v-if="!isReviewer" :span="12">
            <el-form-item label="学号" prop="studentNo">
              <el-input v-model.trim="form.studentNo" placeholder="请输入学号" clearable maxlength="20" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="isReviewer ? '拟指导社团' : '所属社团'" prop="clubId">
              <el-select
                v-model="form.clubId"
                :placeholder="isReviewer ? '请选择拟指导的社团' : '请选择社团'"
                :loading="clubLoading"
                filterable
                style="width: 100%"
              >
                <el-option v-for="club in clubs" :key="club.value" :label="club.label" :value="club.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="手机号（选填）" prop="phone">
              <el-input v-model.trim="form.phone" placeholder="11 位手机号" maxlength="20" clearable />
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="14">
          <el-col :span="12">
            <el-form-item label="邮箱（选填）" prop="email">
              <el-input v-model.trim="form.email" placeholder="用于接收审批通知" maxlength="100" clearable />
            </el-form-item>
          </el-col>
          <el-col :span="12" />
        </el-row>

        <el-form-item>
          <div class="agreement-row">
            <el-checkbox v-model="agreed">我已阅读并同意</el-checkbox>
            <el-link type="primary" underline="never" @click="showAgreement">
              《社团活动平台使用规范》
            </el-link>
          </div>
        </el-form-item>

        <el-button type="primary" class="submit" :loading="submitting" @click="handleRegister">
          {{ isReviewer ? '提交审核申请' : '注 册' }}
        </el-button>
      </el-form>

      <div class="footer-link">
        已有账号？
        <el-link type="primary" underline="never" @click="goLogin">返回登录</el-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { register as registerApi, registerReviewer as registerReviewerApi } from '@/api/auth'
import { getClubOptions } from '@/api/club'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const formRef = ref(null)
const submitting = ref(false)
const clubLoading = ref(false)
const clubs = ref([])
const agreed = ref(false)
const role = ref('STUDENT')

const isReviewer = computed(() => role.value === 'REVIEWER')

const form = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  realName: '',
  studentNo: '',
  clubId: null,
  phone: '',
  email: ''
})

const rules = computed(() => {
  const base = {
    username: [
      { required: true, message: '请输入用户名', trigger: 'blur' },
      { min: 4, max: 50, message: '用户名长度 4-50 位', trigger: 'blur' },
      { pattern: /^[A-Za-z0-9_]+$/, message: '用户名只能包含字母、数字与下划线', trigger: 'blur' }
    ],
    password: [
      { required: true, message: '请输入密码', trigger: 'blur' },
      { min: 6, max: 32, message: '密码长度 6-32 位', trigger: 'blur' }
    ],
    confirmPassword: [
      { required: true, message: '请再次输入密码', trigger: 'blur' },
      {
        validator: (_r, value, cb) => (value === form.password ? cb() : cb(new Error('两次输入的密码不一致'))),
        trigger: 'blur'
      }
    ],
    realName: [
      { required: true, message: '请输入姓名', trigger: 'blur' },
      { max: 50, message: '姓名长度不能超过 50', trigger: 'blur' }
    ],
    clubId: [{ required: true, message: isReviewer.value ? '请选择拟指导社团' : '请选择所属社团', trigger: 'change' }],
    phone: [{ pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
    email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
  }
  // 老师没有学号，审核员模式下不校验该字段
  if (!isReviewer.value) {
    base.studentNo = [
      { required: true, message: '请输入学号', trigger: 'blur' },
      { max: 20, message: '学号长度不能超过 20', trigger: 'blur' }
    ]
  }
  return base
})

async function loadClubs() {
  clubLoading.value = true
  try {
    clubs.value = await getClubOptions()
  } catch {
    clubs.value = []
  } finally {
    clubLoading.value = false
  }
}

function handleRoleChange() {
  // 切换身份后清空校验状态，避免上一角色的错误提示残留
  formRef.value?.clearValidate()
}

function showAgreement() {
  ElMessageBox.alert(
    '1. 注册信息须真实有效，用户名唯一；学生须填写真实学号；\n' +
      '2. 审核员（指导老师）注册后需管理员审批，审批通过前无法登录；\n' +
      '3. 管理员账号不开放自助注册，只能由已登录的管理员创建；\n' +
      '4. 活动经费须按批准金额使用，结项时提交真实票据；平台对每次审批与状态变更留痕。',
    '社团活动平台使用规范',
    { confirmButtonText: '我知道了' }
  )
}

function goLogin() {
  router.replace({ path: '/login', query: route.query.redirect ? { redirect: route.query.redirect } : {} })
}

async function handleRegister() {
  try {
    await formRef.value.validate()
  } catch {
    ElMessage.warning('请先修正表单中的校验错误')
    return
  }
  if (!agreed.value) {
    ElMessage.warning('请先阅读并同意使用规范')
    return
  }

  submitting.value = true
  try {
    if (isReviewer.value) {
      await registerReviewerApi({
        username: form.username,
        password: form.password,
        realName: form.realName,
        clubId: form.clubId,
        phone: form.phone || undefined,
        email: form.email || undefined
      })
      await ElMessageBox.alert(
        `审核员申请已提交。\n管理员审批通过后，即可用「${form.username}」登录并审核活动。`,
        '提交成功',
        { confirmButtonText: '去登录', type: 'success' }
      )
      await router.replace({ path: '/login', query: { username: form.username } })
      return
    }

    await registerApi({
      username: form.username,
      password: form.password,
      realName: form.realName,
      studentNo: form.studentNo,
      clubId: form.clubId,
      phone: form.phone || undefined,
      email: form.email || undefined
    })
    ElMessage.success('注册成功，正在为你登录…')

    // 注册接口只返回用户信息，这里直接用刚填的账号密码登录，省去再输一次
    try {
      await userStore.login({ username: form.username, password: form.password })
      ElMessage.success('欢迎加入，已进入工作台')
      await router.replace(route.query.redirect || '/dashboard')
    } catch {
      await router.replace({ path: '/login', query: { username: form.username } })
    }
  } catch {
    // 40901 用户名重复、40001 参数校验等错误由请求拦截器统一提示
  } finally {
    submitting.value = false
  }
}

onMounted(loadClubs)
</script>

<style scoped lang="scss">
.register-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 28px 16px;
  box-sizing: border-box;
  background: linear-gradient(135deg, #1e3a8a 0%, #2563eb 45%, #0ea5e9 100%);
}

.register-card {
  width: 620px;
  max-width: 100%;
  background: #fff;
  border-radius: 12px;
  padding: 28px 34px 22px;
  box-shadow: 0 20px 50px rgba(15, 23, 42, 0.25);
}

.brand {
  text-align: center;
  margin-bottom: 14px;
}

.brand h1 {
  font-size: 19px;
  margin: 8px 0 6px;
  color: #111827;
}

.brand p {
  margin: 0;
  font-size: 12px;
  color: #6b7280;
}

.role-switch {
  display: flex;
  justify-content: center;
  margin-bottom: 12px;
}

.role-tip {
  margin-bottom: 14px;
}

:deep(.el-form-item) {
  /* Element Plus 的校验提示是绝对定位（top:100%），行距留足避免压住下一行 */
  margin-bottom: 22px;
}

:deep(.el-form-item__label) {
  padding-bottom: 2px;
  font-size: 13px;
  color: #4b5563;
}

.submit {
  width: 100%;
}

.agreement-row {
  display: flex;
  align-items: center;
  gap: 2px;
  flex-wrap: wrap;
}

.footer-link {
  margin-top: 14px;
  text-align: center;
  font-size: 13px;
  color: #6b7280;
}
</style>
