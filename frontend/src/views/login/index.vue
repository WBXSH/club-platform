<template>
  <div class="login-page">
    <div class="login-card">
      <div class="brand">
        <el-icon :size="34" color="#2563eb"><OfficeBuilding /></el-icon>
        <h1>社团活动与经费申请平台</h1>
        <p>活动申请 · 审核 · 经费审批 · 结项报销 全流程线上化</p>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" size="large" @keyup.enter="handleLogin">
        <el-form-item prop="username">
          <el-input v-model="form.username" placeholder="用户名" clearable>
            <template #prefix><el-icon><User /></el-icon></template>
          </el-input>
        </el-form-item>
        <el-form-item prop="password">
          <el-input v-model="form.password" type="password" placeholder="密码" show-password>
            <template #prefix><el-icon><Lock /></el-icon></template>
          </el-input>
        </el-form-item>

        <div class="options">
          <el-checkbox v-model="remember">记住账号</el-checkbox>
          <el-link type="primary" underline="never" @click="goForgot">忘记密码？</el-link>
        </div>

        <el-button type="primary" class="submit" :loading="loading" @click="handleLogin">
          登 录
        </el-button>

        <div class="register-entry">
          还没有账号？
          <el-link type="primary" underline="never" @click="goRegister">立即注册</el-link>
        </div>
      </el-form>

      <el-divider>演示账号（密码均为 123456）</el-divider>
      <div class="demo-accounts">
        <div v-for="acc in demoAccounts" :key="acc.username" class="demo-item" @click="fill(acc)">
          <el-tag :type="acc.type" size="small">{{ acc.role }}</el-tag>
          <span class="name">{{ acc.username }}</span>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const formRef = ref(null)
const loading = ref(false)
const remember = ref(false)

const form = reactive({ username: '', password: '' })

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度 6-32 位', trigger: 'blur' }
  ]
}

const demoAccounts = [
  { username: 'student01', role: '学生', type: 'success' },
  { username: 'teacher01', role: '审核员', type: 'warning' },
  { username: 'admin01', role: '管理员', type: 'danger' }
]

onMounted(() => {
  // 从注册页回跳时带上用户名，免去再输一次
  if (route.query.username) {
    form.username = String(route.query.username)
    return
  }
  const saved = localStorage.getItem('g01_remember_username')
  if (saved) {
    form.username = saved
    remember.value = true
  }
})

function goRegister() {
  router.push({ path: '/register', query: route.query.redirect ? { redirect: route.query.redirect } : {} })
}

function goForgot() {
  router.push('/forgot')
}

function fill(acc) {
  form.username = acc.username
  form.password = '123456'
}


async function handleLogin() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  loading.value = true
  try {
    await userStore.login({ ...form })
    if (remember.value) {
      localStorage.setItem('g01_remember_username', form.username)
    } else {
      localStorage.removeItem('g01_remember_username')
    }
    ElMessage.success('登录成功')
    const redirect = route.query.redirect
    await router.replace(redirect || '/dashboard')
  } catch {
    // 登录失败（40100/40300）由请求拦截器统一提示，这里吞掉避免未处理拒绝
  } finally {
    loading.value = false
  }
}
</script>

<style scoped lang="scss">
.login-page {
  height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #1e3a8a 0%, #2563eb 45%, #0ea5e9 100%);
}

.login-card {
  width: 400px;
  background: #fff;
  border-radius: 12px;
  padding: 32px 34px 24px;
  box-shadow: 0 20px 50px rgba(15, 23, 42, 0.25);
}

.brand {
  text-align: center;
  margin-bottom: 22px;
}

.brand h1 {
  font-size: 18px;
  margin: 10px 0 6px;
  color: #111827;
}

.brand p {
  margin: 0;
  font-size: 12px;
  color: #6b7280;
}

.options {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.submit {
  width: 100%;
}

.register-entry {
  margin-top: 12px;
  text-align: center;
  font-size: 13px;
  color: #6b7280;
}

.demo-accounts {
  display: flex;
  gap: 8px;
}

.demo-item {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 8px 0;
  border: 1px dashed #e5e7eb;
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s;
}

.demo-item:hover {
  border-color: #2563eb;
  background: #f8fafc;
}

.demo-item .name {
  font-size: 12px;
  color: #4b5563;
}
</style>
