import dayjs from 'dayjs'

/** 金额千分位，空值显示 -- */
export function formatMoney(value) {
  if (value === null || value === undefined || value === '') return '--'
  const num = Number(value)
  if (Number.isNaN(num)) return '--'
  return num.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

/** 日期时间：yyyy-MM-dd HH:mm，空值 -- */
export function formatDateTime(value) {
  if (!value) return '--'
  const d = dayjs(value)
  return d.isValid() ? d.format('YYYY-MM-DD HH:mm') : '--'
}

/** 日期：yyyy-MM-dd */
export function formatDate(value) {
  if (!value) return '--'
  const d = dayjs(value)
  return d.isValid() ? d.format('YYYY-MM-DD') : '--'
}

/** 百分比展示 */
export function formatPercent(value, digits = 2) {
  if (value === null || value === undefined || value === '') return '--'
  return `${Number(value).toFixed(digits)}%`
}

/** 相对时间（列表辅助信息） */
export function fromNow(value) {
  if (!value) return '--'
  const diff = dayjs().diff(dayjs(value), 'minute')
  if (diff < 1) return '刚刚'
  if (diff < 60) return `${diff} 分钟前`
  if (diff < 60 * 24) return `${Math.floor(diff / 60)} 小时前`
  return `${Math.floor(diff / 60 / 24)} 天前`
}

/** 供 el-date-picker 绑定的字符串转为后端可解析格式 */
export function toDateTimeString(value) {
  if (!value) return null
  const d = dayjs(value)
  return d.isValid() ? d.format('YYYY-MM-DD HH:mm:ss') : null
}
