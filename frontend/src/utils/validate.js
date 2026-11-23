/** 表单校验辅助：与后端 DTO 的 @Valid 规则保持一致，前端先拦一遍 */
import { formatMoney } from './format'

export function requiredRule(message, trigger = 'blur') {
  return { required: true, message, trigger }
}

export function maxLenRule(len, label) {
  return { max: len, message: `${label}长度不能超过 ${len}`, trigger: 'blur' }
}

export function positiveMoneyRule() {
  return {
    validator: (_rule, value, callback) => {
      if (value === null || value === undefined || value === '') {
        callback(new Error('请输入金额'))
      } else if (Number(value) <= 0) {
        callback(new Error('金额必须大于 0'))
      } else {
        callback()
      }
    },
    trigger: 'blur'
  }
}

/** 明细合计必须等于申请金额 */
export function itemsSumRule(items, applyAmount) {
  return {
    validator: (_rule, _value, callback) => {
      const sum = (items || []).reduce((acc, item) => acc + Number(item.amount || 0), 0)
      if (Math.abs(sum - Number(applyAmount || 0)) > 0.001) {
        callback(new Error(`明细合计 ${formatMoney(sum)} 与申请金额 ${formatMoney(applyAmount)} 不一致`))
      } else {
        callback()
      }
    },
    trigger: 'blur'
  }
}

/** 结束时间必须晚于开始时间 */
export function endAfterStartRule(form) {
  return {
    validator: (_rule, value, callback) => {
      if (!value) return callback(new Error('请选择结束时间'))
      if (form.startTime && new Date(value) <= new Date(form.startTime)) {
        return callback(new Error('结束时间必须晚于开始时间'))
      }
      callback()
    },
    trigger: 'change'
  }
}

export function isMoneyEqual(a, b) {
  return Math.abs(Number(a || 0) - Number(b || 0)) < 0.001
}
