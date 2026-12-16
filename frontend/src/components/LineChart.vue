<template>
  <div ref="wrapRef" class="line-chart">
    <svg :width="width" :height="height" :viewBox="`0 0 ${width} ${height}`">
      <defs>
        <linearGradient :id="gradientId" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" :stop-color="color" stop-opacity="0.28" />
          <stop offset="100%" :stop-color="color" stop-opacity="0.02" />
        </linearGradient>
      </defs>

      <line
        v-for="(tick, index) in ticks"
        :key="`g${index}`"
        :x1="pad"
        :x2="width - pad"
        :y1="tick.y"
        :y2="tick.y"
        stroke="#eef2f7"
        stroke-width="1"
      />

      <path v-if="points.length > 1" :d="areaPath" :fill="`url(#${gradientId})`" />
      <path v-if="points.length > 1" :d="linePath" :stroke="color" stroke-width="2" fill="none" />

      <circle
        v-for="(point, index) in points"
        :key="`p${index}`"
        :cx="point.x"
        :cy="point.y"
        r="3.5"
        :fill="color"
        stroke="#fff"
        stroke-width="1.5"
      >
        <title>{{ point.label }}：{{ formatValue(point.value) }}</title>
      </circle>

      <text
        v-for="(point, index) in points"
        :key="`t${index}`"
        :x="point.x"
        :y="height - 6"
        text-anchor="middle"
        font-size="11"
        fill="#94a3b8"
      >
        {{ point.label }}
      </text>

      <text
        v-for="(tick, index) in ticks"
        :key="`v${index}`"
        :x="pad - 8"
        :y="tick.y + 3"
        text-anchor="end"
        font-size="10"
        fill="#cbd5e1"
      >
        {{ tick.value }}
      </text>
    </svg>
    <el-empty v-if="!data.length" description="暂无数据" :image-size="60" />
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'

const props = defineProps({
  data: { type: Array, default: () => [] },
  height: { type: Number, default: 210 },
  color: { type: String, default: '#2563eb' },
  formatter: { type: Function, default: null }
})

const wrapRef = ref(null)
const width = 720
const pad = 42

const gradientId = `g01-grad-${Math.random().toString(36).slice(2, 8)}`

const values = computed(() => props.data.map((d) => Number(d.value || 0)))
const rawMax = computed(() => Math.max(1, ...values.value))
// 取"好看"的坐标上限，保证刻度是整数且不出现 7/5/4/2/0 这种跳变
const niceMax = computed(() => {
  const raw = rawMax.value
  const step = Math.max(1, Math.ceil(raw / 4))
  return step * 4
})
const plotHeight = computed(() => props.height - 34)

const points = computed(() => {
  const n = props.data.length
  if (!n) return []
  const step = n > 1 ? (width - pad * 2) / (n - 1) : 0
  return props.data.map((item, index) => ({
    x: pad + step * index,
    y: props.height - 22 - (Number(item.value || 0) / niceMax.value) * plotHeight.value,
    label: item.label,
    value: Number(item.value || 0)
  }))
})

const ticks = computed(() => {
  const count = 4
  const step = niceMax.value / count
  return Array.from({ length: count + 1 }, (_, i) => ({
    y: props.height - 22 - (plotHeight.value / count) * i,
    value: Math.round(step * i)
  }))
})

const linePath = computed(() => points.value.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x},${p.y}`).join(' '))

const areaPath = computed(() => {
  if (points.value.length < 2) return ''
  const first = points.value[0]
  const last = points.value[points.value.length - 1]
  const bottom = props.height - 22
  return `${linePath.value} L${last.x},${bottom} L${first.x},${bottom} Z`
})

function formatValue(value) {
  if (props.formatter) return props.formatter(value)
  return Number(value).toLocaleString('zh-CN')
}
</script>

<style scoped lang="scss">
.line-chart {
  width: 100%;
  overflow-x: auto;
}

svg {
  max-width: 100%;
  height: auto;
}
</style>
