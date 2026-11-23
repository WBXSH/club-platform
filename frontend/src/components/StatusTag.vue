<template>
  <el-tag :type="meta.type" :effect="effect" size="small" class="status-tag">
    {{ meta.label }}
  </el-tag>
</template>

<script setup>
import { computed } from 'vue'
import { ACTIVITY_STATUS, SETTLEMENT_STATUS, ROLE_TAG } from '@/utils/constants'

const props = defineProps({
  status: { type: String, default: '' },
  namespace: { type: String, default: 'activity' },
  effect: { type: String, default: 'light' }
})

const maps = {
  activity: ACTIVITY_STATUS,
  settlement: SETTLEMENT_STATUS,
  role: ROLE_TAG
}

const meta = computed(() => {
  const map = maps[props.namespace] || ACTIVITY_STATUS
  return map[props.status] || { label: props.status || '--', type: 'info' }
})
</script>

<style scoped lang="scss">
.status-tag {
  font-weight: 500;
}
</style>
