<template>
  <div class="sidebar">
    <div class="logo">
      <el-icon :size="22" color="#60a5fa"><OfficeBuilding /></el-icon>
      <span v-show="!appStore.sidebarCollapsed" class="logo-text">社团活动平台</span>
    </div>

    <el-menu
      :default-active="activePath"
      :collapse="appStore.sidebarCollapsed"
      :collapse-transition="false"
      background-color="#111827"
      text-color="#cbd5e1"
      active-text-color="#ffffff"
      router
      class="sidebar-menu"
    >
      <el-menu-item v-for="item in menus" :key="item.path" :index="item.path">
        <el-icon><component :is="item.icon" /></el-icon>
        <template #title>{{ item.title }}</template>
      </el-menu-item>
    </el-menu>

    <div v-show="!appStore.sidebarCollapsed" class="role-hint">
      <el-tag :type="roleTag.type" size="small" effect="dark">{{ roleTag.label }}</el-tag>
      <span class="role-name">{{ userStore.clubName || '—' }}</span>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useAppStore } from '@/stores/app'
import { useUserStore } from '@/stores/user'
import { routes } from '@/router/routes'
import { ROLE_TAG } from '@/utils/constants'

const appStore = useAppStore()
const userStore = useUserStore()
const route = useRoute()

const roleTag = computed(() => ROLE_TAG[userStore.role] || { label: '未知', type: 'info' })

/** 菜单按角色渲染：role 不在 meta.roles 中不显示 */
const menus = computed(() => {
  const layoutRoute = routes.find((r) => r.path === '/')
  const children = layoutRoute?.children || []
  return children
    .filter((child) => !child.meta?.hidden)
    .filter((child) => {
      const roles = child.meta?.roles
      return !roles || roles.includes(userStore.role)
    })
    .map((child) => ({
      path: '/' + child.path,
      title: child.meta.title,
      icon: child.meta.icon
    }))
})

const activePath = computed(() => {
  if (route.path.startsWith('/activities/')) return '/activities'
  return route.path
})
</script>

<style scoped lang="scss">
.sidebar {
  height: 100%;
  display: flex;
  flex-direction: column;
}

.logo {
  height: 56px;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 16px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  color: #f8fafc;
  font-weight: 600;
  font-size: 14px;
  white-space: nowrap;
  overflow: hidden;
}

.logo-text {
  letter-spacing: 0.5px;
}

.sidebar-menu {
  border-right: none;
  flex: 1;
  overflow-y: auto;
}

:deep(.el-menu-item.is-active) {
  background: #2563eb !important;
}

:deep(.el-menu-item:hover) {
  background: #1f2937 !important;
}

.role-hint {
  padding: 12px 16px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  display: flex;
  align-items: center;
  gap: 8px;
  overflow: hidden;
}

.role-name {
  color: #94a3b8;
  font-size: 12px;
  white-space: nowrap;
  text-overflow: ellipsis;
  overflow: hidden;
}
</style>
