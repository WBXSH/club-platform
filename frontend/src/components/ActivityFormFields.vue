<template>
  <el-form ref="formRef" :model="form" :rules="rules" label-width="96px" :disabled="disabled">
    <el-divider content-position="left">基本信息</el-divider>

    <el-row :gutter="16">
      <el-col :span="12">
        <el-form-item label="活动名称" prop="title">
          <el-input v-model="form.title" maxlength="100" show-word-limit placeholder="请输入活动名称" />
        </el-form-item>
      </el-col>
      <el-col :span="12">
        <el-form-item label="活动类别" prop="category">
          <el-select v-model="form.category" placeholder="请选择活动类别" style="width: 100%">
            <el-option
              v-for="c in categories"
              :key="c.dictCode"
              :label="c.dictLabel"
              :value="c.dictCode"
            />
          </el-select>
        </el-form-item>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <el-col :span="12">
        <el-form-item label="活动地点" prop="location">
          <el-input v-model="form.location" maxlength="100" placeholder="请输入活动地点" />
        </el-form-item>
      </el-col>
      <el-col :span="12">
        <el-form-item label="预计人数" prop="expectedParticipants">
          <el-input-number v-model="form.expectedParticipants" :min="1" :max="100000" style="width: 100%" />
        </el-form-item>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <el-col :span="12">
        <el-form-item label="开始时间" prop="startTime">
          <el-date-picker
            v-model="form.startTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="选择开始时间"
            style="width: 100%"
          />
        </el-form-item>
      </el-col>
      <el-col :span="12">
        <el-form-item label="结束时间" prop="endTime">
          <el-date-picker
            v-model="form.endTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="选择结束时间"
            style="width: 100%"
          />
        </el-form-item>
      </el-col>
    </el-row>

    <el-form-item label="活动方案" prop="description">
      <el-input
        v-model="form.description"
        type="textarea"
        :rows="3"
        maxlength="2000"
        show-word-limit
        placeholder="活动目的、流程、预期效果"
      />
    </el-form-item>

    <el-divider content-position="left">经费明细</el-divider>

    <el-form-item label="申请金额" prop="applyAmount">
      <el-input-number
        v-model="form.applyAmount"
        :min="0.01"
        :precision="2"
        :step="100"
        style="width: 220px"
      />
      <span class="sum-hint" :class="sumMatched ? 'ok' : 'bad'">
        明细合计 {{ formatMoney(sumAmount) }} / 申请 {{ formatMoney(form.applyAmount) }}
      </span>
    </el-form-item>

    <el-form-item label="明细" prop="items">
      <div class="items">
        <div v-for="(item, index) in form.items" :key="index" class="item-row">
          <el-input v-model="item.itemName" placeholder="明细名称" maxlength="50" class="col-name" />
          <el-select v-model="item.itemType" placeholder="经费科目" class="col-type">
            <el-option
              v-for="s in fundSubjects"
              :key="s.dictCode"
              :label="s.dictLabel"
              :value="s.dictCode"
            />
          </el-select>
          <el-input-number
            v-model="item.amount"
            :min="0.01"
            :precision="2"
            :step="50"
            class="col-amount"
          />
          <el-input v-model="item.remark" placeholder="备注" maxlength="200" class="col-remark" />
          <el-button
            type="danger"
            text
            :disabled="form.items.length <= 1"
            @click="removeItem(index)"
          >
            删除
          </el-button>
        </div>
        <el-button type="primary" plain size="small" @click="addItem">
          <el-icon><Plus /></el-icon>添加明细
        </el-button>
      </div>
    </el-form-item>

    <slot />
  </el-form>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { formatMoney } from '@/utils/format'

const props = defineProps({
  modelValue: { type: Object, default: () => ({}) },
  categories: { type: Array, default: () => [] },
  fundSubjects: { type: Array, default: () => [] },
  disabled: { type: Boolean, default: false }
})

const emit = defineEmits(['update:modelValue', 'change'])

const formRef = ref(null)

function emptyForm() {
  return {
    title: '',
    category: '',
    location: '',
    startTime: '',
    endTime: '',
    expectedParticipants: 30,
    description: '',
    applyAmount: 500,
    items: [{ itemName: '', itemType: 'MATERIAL', amount: 300, remark: '' }]
  }
}

const form = reactive(emptyForm())

watch(
  () => props.modelValue,
  (val) => {
    if (!val || !Object.keys(val).length) return
    const next = JSON.parse(JSON.stringify(val))
    // 父组件回写的正是子组件刚 emit 的数据；快照相同直接跳过，避免
    // “子 emit → 父更新 → 子监听 → 再 emit” 的回写循环把页面卡死
    if (JSON.stringify(next) === JSON.stringify(form)) return
    Object.assign(form, next)
    if (!form.items || !form.items.length) {
      form.items = [{ itemName: '', itemType: 'MATERIAL', amount: 0, remark: '' }]
    }
  },
  { immediate: true, deep: true }
)

watch(
  form,
  () => emit('update:modelValue', JSON.parse(JSON.stringify(form))),
  { deep: true }
)

const sumAmount = computed(() =>
  (form.items || []).reduce((acc, item) => acc + Number(item.amount || 0), 0)
)
const sumMatched = computed(() => Math.abs(sumAmount.value - Number(form.applyAmount || 0)) < 0.001)

const rules = {
  title: [{ required: true, message: '请输入活动名称', trigger: 'blur' }],
  category: [{ required: true, message: '请选择活动类别', trigger: 'change' }],
  location: [{ required: true, message: '请输入活动地点', trigger: 'blur' }],
  startTime: [{ required: true, message: '请选择开始时间', trigger: 'change' }],
  endTime: [
    { required: true, message: '请选择结束时间', trigger: 'change' },
    {
      validator: (_r, value, cb) => {
        if (value && form.startTime && new Date(value) <= new Date(form.startTime)) {
          return cb(new Error('结束时间必须晚于开始时间'))
        }
        cb()
      },
      trigger: 'change'
    }
  ],
  expectedParticipants: [{ required: true, message: '请输入预计人数', trigger: 'blur' }],
  applyAmount: [
    { required: true, message: '请输入申请金额', trigger: 'blur' },
    {
      validator: (_r, value, cb) => (Number(value) > 0 ? cb() : cb(new Error('金额必须大于 0'))),
      trigger: 'blur'
    }
  ],
  items: [
    {
      validator: (_r, _v, cb) => {
        if (!form.items || !form.items.length) return cb(new Error('至少填写 1 条明细'))
        if (form.items.some((i) => !i.itemName)) return cb(new Error('明细名称不能为空'))
        if (!sumMatched.value) return cb(new Error('明细合计与申请金额不一致'))
        cb()
      },
      trigger: 'blur'
    }
  ]
}

function addItem() {
  form.items.push({ itemName: '', itemType: 'MATERIAL', amount: 0, remark: '' })
}

function removeItem(index) {
  form.items.splice(index, 1)
}

async function validate() {
  return formRef.value.validate()
}

function getPayload() {
  return JSON.parse(JSON.stringify(form))
}

function reset() {
  Object.assign(form, emptyForm())
  formRef.value?.clearValidate()
}

defineExpose({ validate, getPayload, reset, formRef })
</script>

<style scoped lang="scss">
.sum-hint {
  margin-left: 12px;
  font-size: 12px;
}

.sum-hint.ok {
  color: #16a34a;
}

.sum-hint.bad {
  color: #dc2626;
}

.items {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.item-row {
  display: flex;
  gap: 8px;
  align-items: center;
}

.col-name {
  width: 170px;
}

.col-type {
  width: 120px;
}

.col-amount {
  width: 130px;
}

.col-remark {
  flex: 1;
}
</style>
