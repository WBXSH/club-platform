<template>
  <div class="bar-chart" :class="{ horizontal }">
    <div
      v-for="(item, index) in normalized"
      :key="index"
      class="row"
      :title="`${item.label}：${formatValue(item.value)}`"
    >
      <span v-if="horizontal" class="label">{{ item.label }}</span>
      <div v-if="horizontal" class="track">
        <div class="fill" :style="{ width: ratio(item.value), background: item.color }" />
      </div>
      <span v-if="horizontal" class="num">{{ formatValue(item.value) }}</span>

      <template v-if="!horizontal">
        <div class="track vertical">
          <div class="fill" :style="{ height: barHeight(item.value), background: item.color }" />
        </div>
        <span class="label">{{ item.label }}</span>
        <span class="num">{{ formatValue(item.value) }}</span>
      </template>
    </div>
    <el-empty v-if="!normalized.length" description="暂无数据" :image-size="60" />
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  data: { type: Array, default: () => [] },
  horizontal: { type: Boolean, default: true },
  color: { type: String, default: '#2563eb' },
  formatter: { type: Function, default: null }
})

const palette = ['#2563eb', '#0891b2', '#16a34a', '#f59e0b', '#7c3aed', '#db2777', '#dc2626', '#64748b']

const normalized = computed(() =>
  props.data.map((item, index) => ({
    ...item,
    value: Number(item.value || 0),
    color: item.color || (props.color !== '#2563eb' ? props.color : palette[index % palette.length])
  }))
)

const max = computed(() => Math.max(1, ...normalized.value.map((i) => i.value)))

const TRACK_HEIGHT = 110

function ratio(value) {
  return `${Math.max(2, (Number(value) / max.value) * 100)}%`
}

/** 竖排柱状图用像素高度，避免百分比高度在 flex 容器里解析为 0 */
function barHeight(value) {
  const h = (Number(value) / max.value) * TRACK_HEIGHT
  return `${Math.max(3, Math.round(h))}px`
}

function formatValue(value) {
  if (props.formatter) return props.formatter(value)
  return Number(value).toLocaleString('zh-CN')
}
</script>

<style scoped lang="scss">
.bar-chart {
  display: flex;
  flex-direction: column;
  gap: 10px;
  width: 100%;
}

.row {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}

.track {
  flex: 1;
  height: 12px;
  background: #f1f5f9;
  border-radius: 6px;
  overflow: hidden;
  min-width: 60px;
}

.fill {
  height: 100%;
  width: 100%;
  border-radius: 6px;
  transition: width 0.4s ease, height 0.4s ease;
}

.label {
  width: 88px;
  color: #4b5563;
  text-align: right;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.num {
  width: 76px;
  color: #111827;
  font-weight: 600;
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.bar-chart:not(.horizontal) {
  flex-direction: row;
  align-items: flex-end;
  justify-content: space-around;
  gap: 14px;
}

.bar-chart:not(.horizontal) .row {
  flex-direction: column;
  gap: 6px;
}

.bar-chart:not(.horizontal) .track.vertical {
  width: 26px;
  min-width: 0;
  height: 110px;
  flex: none;
  align-self: center;
  display: flex;
  align-items: flex-end;
  background: #f1f5f9;
  border-radius: 6px;
  overflow: hidden;
}

.bar-chart:not(.horizontal) .track.vertical .fill {
  width: 100%;
  border-radius: 4px 4px 0 0;
}

.bar-chart:not(.horizontal) .label {
  width: auto;
  text-align: center;
  font-size: 11px;
}

.bar-chart:not(.horizontal) .num {
  width: auto;
  text-align: center;
  font-size: 11px;
}
</style>
