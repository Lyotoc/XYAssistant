import { getAuthToken } from '@/utils/request'

let evtSource: EventSource | null = null
let reconnectTimer: ReturnType<typeof setTimeout> | null = null
let reconnectDelay = 1000
let eventCallback: ((data: { type: string; title: string; content: string; contextKey: string | null; sticky?: boolean }) => void) | null = null

export const sseClient = {
  clientId: localStorage.getItem('sse_client_id') || generateClientId(),

  start(onEvent: (data: { type: string; title: string; content: string; contextKey: string | null; sticky?: boolean }) => void) {
    eventCallback = onEvent
    if (evtSource) return
    const token = getAuthToken() || ''
    evtSource = new EventSource(`/api/notification/stream?clientId=${encodeURIComponent(this.clientId)}&token=${encodeURIComponent(token)}`)

    evtSource.addEventListener('connected', () => {
      reconnectDelay = 1000
    })

    evtSource.addEventListener('event', (e: MessageEvent) => {
      try {
        const data = JSON.parse(e.data)
        if (eventCallback) eventCallback(data)
      } catch {
        // ignore parse errors
      }
    })

    evtSource.onerror = () => {
      this.stop()
      // 指数退避重连（上限 30s）
      reconnectDelay = Math.min(reconnectDelay * 2, 30000)
      reconnectTimer = setTimeout(() => {
        if (eventCallback) this.start(eventCallback)
      }, reconnectDelay)
    }
  },

  stop() {
    if (evtSource) {
      evtSource.close()
      evtSource = null
    }
    if (reconnectTimer) {
      clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
  },

  async reportEvent(payload: { type: string; msg: string; contextKey?: string; sticky?: boolean }) {
    try {
      const token = getAuthToken() || ''
      await fetch('/api/notification/event', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({
          eventType: payload.type,
          title: payload.msg,
          content: payload.msg,
          contextKey: payload.contextKey,
          sticky: !!payload.sticky,
          clientId: this.clientId,
        }),
      })
    } catch {
      // ignore report errors
    }
  },
}

function generateClientId(): string {
  const id = 'c-' + Date.now() + '-' + Math.random().toString(36).slice(2, 8)
  localStorage.setItem('sse_client_id', id)
  return id
}
