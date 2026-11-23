<template>
  <div class="page-table">
    <div v-if="$slots.toolbar" class="toolbar">
      <slot name="toolbar" />
    </div>

    <el-table
      v-loading="loading"
      :data="data"
      :row-key="rowKey"
      border
      stripe
      size="default"
      element-loading-text="加载中..."
      @selection-change="(rows) => $emit('selection-change', rows)"
    >
      <el-table-column v-if="selection" type="selection" width="46" />
      <el-table-column
        v-for="col in columns"
        :key="col.prop || col.label"
        :prop="col.prop"
        :label="col.label"
        :width="col.width"
        :min-width="col.minWidth"
        :align="col.align || 'left'"
        :show-overflow-tooltip="col.tooltip !== false"
      >
        <template #default="scope">
          <slot :name="`column-${col.prop}`" :row="scope.row" :index="scope.$index">
            {{ scope.row[col.prop] === null || scope.row[col.prop] === undefined ? '--' : scope.row[col.prop] }}
          </slot>
        </template>
      </el-table-column>

      <template #empty>
        <StatePanel
          v-if="error"
          type="error"
          :description="error"
          @retry="$emit('retry')"
        />
        <el-empty v-else description="暂无数据" :image-size="72" />
      </template>
    </el-table>

    <div class="pager">
      <el-pagination
        background
        layout="total, sizes, prev, pager, next, jumper"
        :total="total"
        :current-page="pageNum"
        :page-size="pageSize"
        :page-sizes="[10, 20, 50, 100]"
        @current-change="(val) => $emit('page-change', val)"
        @size-change="(val) => $emit('size-change', val)"
      />
    </div>
  </div>
</template>

<script setup>
import StatePanel from './StatePanel.vue'

defineProps({
  columns: { type: Array, default: () => [] },
  data: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  total: { type: Number, default: 0 },
  pageNum: { type: Number, default: 1 },
  pageSize: { type: Number, default: 10 },
  selection: { type: Boolean, default: false },
  rowKey: { type: String, default: 'id' }
})

defineEmits(['page-change', 'size-change', 'retry', 'selection-change'])
</script>

<style scoped lang="scss">
.page-table {
  width: 100%;
}

.toolbar {
  margin-bottom: 12px;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.pager {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}
</style>
