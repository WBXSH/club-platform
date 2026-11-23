<template>
  <div class="error-page">
    <el-result icon="error" title="403" sub-title="当前账号无权访问该页面">
      <template #extra>
        <p class="hint">前端菜单与路由守卫只做体验优化，真正的权限由后端接口校验。</p>
        <el-button type="primary" @click="goHome">返回工作台</el-button>
        <el-button @click="switchAccount">切换账号</el-button>
      </template>
    </el-result>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()

function goHome() {
  router.replace('/dashboard')
}

async function switchAccount() {
  await userStore.logout()
  router.replace('/login')
}
</script>

<style scoped lang="scss">
.error-page {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f5f7fa;
}

.hint {
  color: #6b7280;
  font-size: 12px;
  margin-bottom: 12px;
}
</style>
