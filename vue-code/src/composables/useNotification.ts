import { toast } from '@/utils/toast'
import { sseClient } from '@/utils/notificationSse'

const EVENT_TOAST_TYPE: Record<string, 'error' | 'warning' | 'info'> = {
  cookie_expire: 'error',
  ws_disconnect: 'error',
  delivery_fail: 'error',
  kami_low: 'warning',
  captcha: 'warning',
  monitor_alert: 'warning',
  monitor_fail: 'error',
}

// 前端 30s 去重，防 SSE + 本地双弹
const recentKeys = new Map<string, number>()
const FRONTEND_DEDUP_MS = 30000

/**
 * 统一通知入口：所有 7 类事件型 Toast 必须经此。
 * - source='sse'：仅弹 Toast（后端已写日志）
 * - source='local'：弹 Toast + 上报后端写日志（SSE 不回推本连接）
 * - sticky=true：持久化 toast（右上角、点 X 关闭，不自动消失）
 */
export function notify(
  type: string,
  msg: string,
  opts?: { source?: 'local' | 'sse'; contextKey?: string; sticky?: boolean },
) {
  const key = type + ':' + (opts?.contextKey || '')
  const now = Date.now()
  const last = recentKeys.get(key)
  if (last && now - last < FRONTEND_DEDUP_MS) return
  recentKeys.set(key, now)

  const toastType = EVENT_TOAST_TYPE[type] || 'error'
  if (opts?.sticky) {
    toast.sticky(msg, toastType)
  } else {
    toast[toastType](msg)
  }

  // 纯前端检测：上报后端写日志（SSE 跳过本连接，避免双弹）
  if (opts?.source === 'local') {
    sseClient.reportEvent({ type, msg, contextKey: opts?.contextKey, sticky: opts?.sticky })
  }
}

export function useNotification() {
  const start = () => {
    sseClient.start((data) => {
      // SSE 推送的事件：用 content 优先，回退 title
      const msg = data.content || data.title || ''
      notify(data.type, msg, {
        source: 'sse',
        contextKey: data.contextKey || undefined,
        sticky: !!data.sticky,
      })
    })
  }
  const stop = () => sseClient.stop()
  return { start, stop, notify }
}