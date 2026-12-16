<template>
  <div class="page-header">
    <div class="left">
      <el-button v-if="back" text @click="$emit('back')">
        <el-icon><ArrowLeft /></el-icon>返回
      </el-button>
      <div>
        <h2 class="title">{{ title }}</h2>
        <p v-if="subtitle" class="subtitle">{{ subtitle }}</p>
      </div>
    </div>
    <div class="actions">
      <slot name="actions" />
    </div>
  </div>
</template>

<script setup>
defineProps({
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  back: { type: Boolean, default: false }
})

defineEmits(['back'])
</script>

<style scoped lang="scss">
.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 12px;
  gap: 12px;
}

.left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: #111827;
}

.subtitle {
  margin: 4px 0 0;
  font-size: 12px;
  color: #6b7280;
}

.actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
