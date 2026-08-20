const SECOND_TIMESTAMP_LIMIT = 100_000_000_000

export const parseMessageTime = (timestamp: string | number): Date | null => {
  let value = Number(timestamp)
  if (!Number.isFinite(value) || value <= 0) return null
  if (value < SECOND_TIMESTAMP_LIMIT) value *= 1000
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? null : date
}

export const formatMessageTime = (timestamp: string | number): string => {
  const date = parseMessageTime(timestamp)
  if (!date) return '-'

  const diff = Date.now() - date.getTime()
  if (diff >= 0 && diff < 60_000) return '刚刚'
  if (diff >= 60_000 && diff < 3_600_000) return `${Math.floor(diff / 60_000)}分钟前`
  if (diff >= 3_600_000 && diff < 86_400_000) return `${Math.floor(diff / 3_600_000)}小时前`
  return date.toLocaleString('zh-CN', {
    year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit'
  })
}
