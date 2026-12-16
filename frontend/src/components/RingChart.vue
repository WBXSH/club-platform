<template>
  <div class="ring-chart">
    <svg :width="size" :height="size" :viewBox="`0 0 ${size} ${size}`">
      <circle :cx="c" :cy="c" :r="r" fill="none" stroke="#eef2f7" :stroke-width="thickness" />
      <circle
        v-for="(seg, index) in segments"
        :key="index"
        :cx="c"
        :cy="c"
        :r="r"
        fill="none"
        :stroke="seg.color"
        :stroke-width="thickness"
        :stroke-dasharray="`${seg.length} ${circumference}`"
        :stroke-dashoffset="-seg.offset"
        :transform="`rotate(-90 ${c} ${c})`"
      />
    </svg>
    <div class="center">
      <span class="value">{{ centerValue }}</span>
      <span class="label">{{ centerLabel }}</span>
    </div>

    <ul v-if="showLegend" class="legend">
      <li v-for="(item, index) in normalized" :key="index">
        <i :style="{ background: item.color }" />
        <span class="name">{{ item.label }}</span>
        <span class="num">{{ formatValue(item.value) }}</span>
      </li>
    </ul>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  data: { type: Array, default: () => [] },
  size: { type: Number, default: 160 },
  thickness: { type: Number, default: 18 },
  centerValue: { type: [String, Number], default: '' },
  centerLabel: { type: String, default: '' },
  showLegend: { type: Boolean, default: true }
})

const palette = ['#2563eb', '#16a34a', '#f59e0b', '#dc2626', '#0891b2', '#7c3aed', '#db2777', '#64748b', '#0ea5e9', '#84cc16']

const c = computed(() => props.size / 2)
const r = computed(() => (props.size - props.thickness) / 2)
const circumference = computed(() => 2 * Math.PI * r.value)

const normalized = computed(() =>
  props.data.map((item, index) => ({
    ...item,
    color: item.color || palette[index % palette.length],
    value: Number(item.value || 0)
  }))
)

const total = computed(() => normalized.value.reduce((acc, item) => acc + item.value, 0))

const segments = computed(() => {
  if (!total.value) return []
  let offset = 0
  return normalized.value.map((item) => {
    const length = (item.value / total.value) * circumference.value
    const seg = { color: item.color, length, offset }
    offset += length
    return seg
  })
})

function formatValue(value) {
  return Number(value).toLocaleString('zh-CN')
}
</script>

<style scoped lang="scss">
.ring-chart {
  display: flex;
  align-items: center;
  gap: 18px;
  position: relative;
}

.center {
  position: absolute;
  left: 0;
  top: 0;
  width: v-bind('`${size}px`');
  height: v-bind('`${size}px`');
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}

.value {
  font-size: 20px;
  font-weight: 700;
  color: #111827;
}

.label {
  font-size: 12px;
  color: #6b7280;
}

.legend {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 12px;
}

.legend li {
  display: flex;
  align-items: center;
  gap: 6px;
}

.legend i {
  width: 8px;
  height: 8px;
  border-radius: 2px;
  display: inline-block;
}

.name {
  color: #4b5563;
  min-width: 66px;
}

.num {
  color: #111827;
  font-weight: 600;
}
</style>
