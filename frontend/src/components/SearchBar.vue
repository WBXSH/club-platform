<template>
  <div class="search-bar">
    <el-form :inline="true" :model="local" size="default" @submit.prevent>
      <el-form-item v-for="field in fields" :key="field.prop" :label="field.label">
        <el-input
          v-if="!field.type || field.type === 'input'"
          v-model="local[field.prop]"
          :placeholder="field.placeholder || `请输入${field.label}`"
          clearable
          :style="{ width: field.width || '180px' }"
          @keyup.enter="handleSearch"
        />
        <el-select
          v-else-if="field.type === 'select'"
          v-model="local[field.prop]"
          :placeholder="field.placeholder || '全部'"
          clearable
          :style="{ width: field.width || '160px' }"
        >
          <el-option
            v-for="opt in field.options || []"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </el-select>
        <el-date-picker
          v-else-if="field.type === 'date'"
          v-model="local[field.prop]"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="选择日期"
          :style="{ width: field.width || '160px' }"
        />
        <el-date-picker
          v-else-if="field.type === 'daterange'"
          v-model="local[field.prop]"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          :style="{ width: field.width || '260px' }"
        />
      </el-form-item>

      <el-form-item>
        <el-button type="primary" :loading="loading" @click="handleSearch">
          <el-icon><Search /></el-icon>查询
        </el-button>
        <el-button @click="handleReset">重置</el-button>
        <slot name="extra" />
      </el-form-item>
    </el-form>
  </div>
</template>

<script setup>
import { reactive, watch } from 'vue'

const props = defineProps({
  modelValue: { type: Object, default: () => ({}) },
  fields: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false }
})

const emit = defineEmits(['update:modelValue', 'search', 'reset'])

const local = reactive({ ...props.modelValue })

watch(
  () => props.modelValue,
  (val) => Object.assign(local, val || {}),
  { deep: true }
)

function sync() {
  emit('update:modelValue', { ...local })
}

function handleSearch() {
  sync()
  emit('search', { ...local })
}

function handleReset() {
  for (const key of Object.keys(local)) {
    local[key] = Array.isArray(local[key]) ? [] : ''
  }
  sync()
  emit('reset')
  emit('search', { ...local })
}
</script>

<style scoped lang="scss">
.search-bar {
  background: #fff;
  border-radius: 8px;
  padding: 14px 16px 0;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.08);
  margin-bottom: 12px;
}

:deep(.el-form-item) {
  margin-bottom: 14px;
}
</style>
