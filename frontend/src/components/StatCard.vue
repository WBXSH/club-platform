<template>
  <div class="stat-card" :style="{ '--accent': color }" @click="$emit('click')">
    <div class="head">
      <span class="title">{{ title }}</span>
      <el-icon v-if="icon" :size="18" class="icon">
        <component :is="icon" />
      </el-icon>
    </div>

    <div class="value-row">
      <span class="value">{{ displayValue }}</span>
      <span v-if="unit" class="unit">{{ unit }}</span>
    </div>

    <div v-if="trend !== null && trend !== undefined" class="trend">
      <el-icon :size="13">
        <Top v-if="Number(trend) >= 0" />
        <Bottom v-else />
      </el-icon>
      <span :class="Number(trend) >= 0 ? 'up' : 'down'">{{ Math.abs(Number(trend)) }}%</span>
      <span class="trend-label">较上期</span>
    </div>

    <div class="extra">
      <slot />
    </div>
    <div v-if="$slots.footer" class="footer">
      <slot name="footer" />
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  title: { type: String, default: '' },
  value: { type: [String, Number], default: '' },
  unit: { type: String, default: '' },
  trend: { type: [String, Number], default: null },
  icon: { type: [String, Object], default: '' },
  color: { type: String, default: '#2563eb' }
})

defineEmits(['click'])

const displayValue = computed(() =>
  props.value === null || props.value === undefined || props.value === '' ? '--' : props.value
)
</script>

<style scoped lang="scss">
.stat-card {
  position: relative;
  background: #fff;
  border-radius: 8px;
  padding: 16px 18px;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.08);
  border-left: 3px solid var(--accent);
  cursor: default;
  transition: box-shadow 0.2s ease, transform 0.2s ease;
}

.stat-card:hover {
  box-shadow: 0 4px 12px rgba(15, 23, 42, 0.12);
  transform: translateY(-1px);
}

.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: #6b7280;
  font-size: 13px;
}

.icon {
  color: var(--accent);
}

.value-row {
  margin-top: 8px;
  display: flex;
  align-items: baseline;
  gap: 4px;
}

.value {
  font-size: 26px;
  font-weight: 700;
  color: #111827;
  font-variant-numeric: tabular-nums;
}

.unit {
  font-size: 13px;
  color: #6b7280;
}

.trend {
  margin-top: 6px;
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: #6b7280;
}

.up {
  color: #16a34a;
}

.down {
  color: #dc2626;
}

.trend-label {
  color: #9ca3af;
}

.footer {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed #e5e7eb;
  font-size: 12px;
  color: #6b7280;
}
</style>
