<template>
  <div class="forgot-page">
    <div class="forgot-card">
      <div class="brand">
        <el-icon :size="30" color="#2563eb"><Lock /></el-icon>
        <h1>找回密码</h1>
        <p>通过注册时绑定的手机号接收短信验证码，验证后重设密码</p>
      </div>

      <el-alert
        v-if="devCode"
        class="dev-tip"
        type="success"
        :closable="false"
        show-icon
        :title="`开发模式：本次验证码 ${devCode}（已自动填入，生产环境不会返回）`"
      />
      <el-alert
        v-else
        class="dev-tip"
        type="info"
        :closable="false"
        show-icon
        title="验证码 5 分钟内有效；60 秒内不可重复获取。若未收到，请联系管理员确认手机号是否正确。"
      />

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" size="large">
        <el-form-item label="用户名" prop="username">
          <el-input v-model.trim="form.username" placeholder="注册时的登录名" clearable>
            <template #prefix><el-icon><User /></el-icon></template>
          </el-input>
        </el-form-item>

        <el-form-item label="手机号" prop="phone">
          <div class="phone-row">
            <el-input v-model.trim="form.phone" placeholder="注册时绑定的手机号" maxlength="11" clearable />
            <el-button
              class="code-btn"
              :disabled="countdown > 0"
              :loading="sending"
              @click="handleSendCode"
            >
              {{ countdown > 0 ? `${countdown} 秒后重发` : '获取验证码' }}
            </el-button>
          </div>
        </el-form-item>

        <el-form-item label="验证码" prop="code">
          <el-input v-model.trim="form.code" placeholder="6 位数字" maxlength="6" clearable />
        </el-form-item>

        <el-row :gutter="14">
          <el-col :span="12">
            <el-form-item label="新密码" prop="newPassword">
              <el-input v-model="form.newPassword" type="password" placeholder="6-32 位" show-password />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="确认新密码" prop="confirmPassword">
              <el-input v-model="form.confirmPassword" type="password" placeholder="再次输入新密码" show-password />
            </el-form-item>
          </el-col>
        </el-row>

        <el-button type="primary" class="submit" :loading="submitting" @click="handleReset">
          重置密码
        </el-button>
      </el-form>

      <div class="footer-link">
        想起密码了？
        <el-link type="primary" underline="never" @click="goLogin">返回登录</el-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onBeforeUnmount, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { sendResetCode, resetPassword } from '@/api/auth'

const router = useRouter()

const formRef = ref(null)
const sending = ref(false)
const submitting = ref(false)
const countdown = ref(0)
const devCode = ref('')
let timer = null

const form = reactive({
  username: '',
  phone: '',
  code: '',
  newPassword: '',
  confirmPassword: ''
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }
  ],
  code: [
    { required: true, message: '请输入验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '验证码为 6 位数字', trigger: 'blur' }
  ],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度 6-32 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_r, value, cb) =>
        value === form.newPassword ? cb() : cb(new Error('两次输入的密码不一致')),
      trigger: 'blur'
    }
  ]
}

function startCountdown(seconds = 60) {
  countdown.value = seconds
  timer && clearInterval(timer)
  timer = setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0) {
      clearInterval(timer)
      timer = null
    }
  }, 1000)
}

async function handleSendCode() {
  // 先校验用户名与手机号，避免没填就点
  try {
    await formRef.value.validateField(['username', 'phone'])
  } catch {
    return
  }
  sending.value = true
  try {
    const data = await sendResetCode({ username: form.username, phone: form.phone })
    startCountdown(60)
    if (data && data.devCode) {
      devCode.value = data.devCode
      form.code = data.devCode
      ElMessage.success('开发模式：验证码已自动填入')
    } else {
      ElMessage.success('验证码已发送，请查看手机短信')
    }
  } catch {
    // 节流、手机号不匹配等错误由请求拦截器统一提示
  } finally {
    sending.value = false
  }
}

async function handleReset() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    await resetPassword({
      username: form.username,
      phone: form.phone,
      code: form.code,
      newPassword: form.newPassword
    })
    await ElMessageBox.alert('密码已重置，请使用新密码登录。', '重置成功', {
      confirmButtonText: '去登录',
      type: 'success'
    })
    await router.replace({ path: '/login', query: { username: form.username } })
  } catch {
    // 验证码错误/过期等由拦截器提示
  } finally {
    submitting.value = false
  }
}

function goLogin() {
  router.replace('/login')
}

onBeforeUnmount(() => {
  timer && clearInterval(timer)
})
</script>

<style scoped lang="scss">
.forgot-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 28px 16px;
  box-sizing: border-box;
  background: linear-gradient(135deg, #1e3a8a 0%, #2563eb 45%, #0ea5e9 100%);
}

.forgot-card {
  width: 520px;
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

.dev-tip {
  margin-bottom: 14px;
}

:deep(.el-form-item) {
  margin-bottom: 20px;
}

:deep(.el-form-item__label) {
  padding-bottom: 2px;
  font-size: 13px;
  color: #4b5563;
}

.phone-row {
  display: flex;
  gap: 10px;
  width: 100%;
}

.code-btn {
  flex: none;
  min-width: 118px;
}

.submit {
  width: 100%;
}

.footer-link {
  margin-top: 14px;
  text-align: center;
  font-size: 13px;
  color: #6b7280;
}
</style>
