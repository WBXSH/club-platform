<template>
  <div>
    <PageHeader title="个人中心" subtitle="维护个人资料与登录密码" />

    <el-row :gutter="14">
      <el-col :span="9">
        <div class="page-card profile-card">
          <el-avatar :size="64" class="avatar">{{ initial }}</el-avatar>
          <h3>{{ userStore.displayName }}</h3>
          <p class="text-secondary">{{ userStore.userInfo?.username }}</p>
          <div class="tags">
            <StatusTag :status="userStore.role" namespace="role" />
            <el-tag v-if="userStore.clubName" type="info" size="small">{{ userStore.clubName }}</el-tag>
          </div>

          <el-divider />

          <el-row :gutter="8">
            <el-col :span="12">
              <StatCard title="我的申请" :value="userStore.userInfo?.myActivityCount || 0" unit="个" icon="Tickets" color="#2563eb" />
            </el-col>
            <el-col :span="12">
              <StatCard title="已结项" :value="userStore.userInfo?.mySettledCount || 0" unit="个" icon="CircleCheck" color="#16a34a" />
            </el-col>
          </el-row>
        </div>
      </el-col>

      <el-col :span="15">
        <div class="page-card">
          <strong>资料编辑</strong>
          <el-form ref="profileRef" :model="profileForm" :rules="profileRules" label-width="90px" class="mt-16">
            <el-form-item label="登录名">
              <el-input :model-value="userStore.userInfo?.username" disabled />
            </el-form-item>
            <el-form-item label="学号">
              <el-input :model-value="userStore.userInfo?.studentNo || '—'" disabled />
            </el-form-item>
            <el-form-item label="姓名" prop="realName">
              <el-input v-model="profileForm.realName" maxlength="50" />
            </el-form-item>
            <el-form-item label="手机号" prop="phone">
              <el-input v-model="profileForm.phone" maxlength="20" />
            </el-form-item>
            <el-form-item label="邮箱" prop="email">
              <el-input v-model="profileForm.email" maxlength="100" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="savingProfile" @click="handleSaveProfile">保存资料</el-button>
            </el-form-item>
          </el-form>
        </div>

        <div class="page-card">
          <strong>修改密码</strong>
          <el-form ref="pwdRef" :model="pwdForm" :rules="pwdRules" label-width="90px" class="mt-16">
            <el-form-item label="原密码" prop="oldPassword">
              <el-input v-model="pwdForm.oldPassword" type="password" show-password />
            </el-form-item>
            <el-form-item label="新密码" prop="newPassword">
              <el-input v-model="pwdForm.newPassword" type="password" show-password />
            </el-form-item>
            <el-form-item label="确认密码" prop="confirmPassword">
              <el-input v-model="pwdForm.confirmPassword" type="password" show-password />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="savingPassword" @click="handleChangePassword">
                修改密码
              </el-button>
            </el-form-item>
          </el-form>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import StatusTag from '@/components/StatusTag.vue'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()

const initial = computed(() => (userStore.displayName || 'U').substring(0, 1))
const savingProfile = ref(false)
const savingPassword = ref(false)

const profileRef = ref(null)
const pwdRef = ref(null)

const profileForm = reactive({ realName: '', phone: '', email: '' })
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

const profileRules = {
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
}

const pwdRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度 6-32 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_r, value, cb) =>
        value === pwdForm.newPassword ? cb() : cb(new Error('两次输入的密码不一致')),
      trigger: 'blur'
    }
  ]
}

async function handleSaveProfile() {
  try {
    await profileRef.value.validate()
  } catch {
    return
  }
  savingProfile.value = true
  try {
    await userStore.updateProfile({ ...profileForm })
    ElMessage.success('资料已更新')
  } catch {
    // 统一提示
  } finally {
    savingProfile.value = false
  }
}

async function handleChangePassword() {
  try {
    await pwdRef.value.validate()
  } catch {
    return
  }
  savingPassword.value = true
  try {
    await userStore.changePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    ElMessage.success('密码修改成功，请重新登录')
    await userStore.logout()
    window.location.replace('/login')
  } catch {
    // 统一提示
  } finally {
    savingPassword.value = false
  }
}

onMounted(async () => {
  try {
    await userStore.fetchMe()
  } catch {
    // 忽略
  }
  profileForm.realName = userStore.userInfo?.realName || ''
  profileForm.phone = userStore.userInfo?.phone || ''
  profileForm.email = userStore.userInfo?.email || ''
})
</script>

<style scoped lang="scss">
.profile-card {
  text-align: center;
}

.avatar {
  background: #2563eb;
  font-size: 24px;
  margin-bottom: 10px;
}

.profile-card h3 {
  margin: 0 0 4px;
  font-size: 16px;
}

.tags {
  margin-top: 10px;
  display: flex;
  gap: 6px;
  justify-content: center;
}
</style>
