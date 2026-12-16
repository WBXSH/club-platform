<template>
  <div class="state-panel" :class="`state-${type}`">
    <div class="icon">
      <slot name="icon">
        <el-icon :size="42">
          <WarningFilled v-if="type === 'error'" />
          <Files v-else />
        </el-icon>
      </slot>
    </div>
    <p class="description">{{ description || defaultText }}</p>
    <slot>
      <el-button v-if="type === 'error'" type="primary" plain @click="$emit('retry')">
        重新加载
      </el-button>
    </slot>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  type: { type: String, default: 'empty' },
  description: { type: String, default: '' }
})

defineEmits(['retry'])

const defaultText = computed(() =>
  props.type === 'error' ? '加载失败，请稍后重试' : '暂无数据'
)
</script>

<style scoped lang="scss">
.state-panel {
  padding: 32px 16px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  color: #6b7280;
}

.state-error .icon {
  color: #dc2626;
}

.state-empty .icon {
  color: #cbd5e1;
}

.description {
  margin: 0;
  font-size: 13px;
}
</style>
