import type { EventStreamMessage, EventStreamType } from '~/types/api'

export type EventStreamHandler = (message: EventStreamMessage) => void

const STREAM_EVENT_TYPES: EventStreamType[] = [
  'event.ai_processing',
  'event.ai_completed',
  'event.ai_failed',
]

let eventSource: EventSource | null = null
let activeToken: string | null = null
let reconnectTimer: number | null = null
let reconnectAttempt = 0
const listeners = new Set<EventStreamHandler>()

export function useEventsStream() {
  const { buildApiUrl } = useApi()
  const { token } = useAuth()
  const connected = useState<boolean>('flytodo:sse-connected', () => false)

  const clearReconnect = () => {
    if (reconnectTimer !== null && import.meta.client) {
      window.clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
  }

  const closeSource = () => {
    clearReconnect()
    if (eventSource) {
      eventSource.close()
      eventSource = null
    }
    activeToken = null
    connected.value = false
  }

  const dispatch = (payload: EventStreamMessage) => {
    listeners.forEach((fn) => {
      try {
        fn(payload)
      } catch {
        // 单个回调异常不中断其他监听者
      }
    })
  }

  const parseAndDispatch = (rawData: string, explicitType?: EventStreamType) => {
    if (!rawData) return
    try {
      const parsed = JSON.parse(rawData) as Record<string, unknown>
      const resolvedType = (explicitType || parsed.type) as EventStreamType | undefined
      if (!resolvedType || !STREAM_EVENT_TYPES.includes(resolvedType)) return
      const eventId = String(parsed.event_id || parsed.id || '')
      if (!eventId) return
      dispatch({
        ...parsed,
        type: resolvedType,
        event_id: eventId,
      })
    } catch {
      // 忽略心跳或非 JSON 数据帧
    }
  }

  const connect = () => {
    if (!import.meta.client) return
    const currentToken = token.value
    if (!currentToken) {
      closeSource()
      return
    }
    if (eventSource && activeToken === currentToken && eventSource.readyState !== EventSource.CLOSED) {
      return
    }

    closeSource()
    activeToken = currentToken

    const url = buildApiUrl('/api/v1/events/stream', { token: currentToken })
    const source = new EventSource(url)
    eventSource = source

    source.onopen = () => {
      connected.value = true
      reconnectAttempt = 0
    }

    for (const eventType of STREAM_EVENT_TYPES) {
      source.addEventListener(eventType, (ev: Event) => {
        const msgEvent = ev as MessageEvent<string>
        parseAndDispatch(msgEvent.data, eventType)
      })
    }

    source.onmessage = (ev: MessageEvent<string>) => {
      parseAndDispatch(ev.data)
    }

    source.onerror = () => {
      connected.value = false
      if (eventSource === source) {
        source.close()
        eventSource = null
      }
      if (!token.value || listeners.size === 0) return

      clearReconnect()
      const delay = Math.min(15000, 1500 * Math.pow(2, reconnectAttempt))
      reconnectAttempt = Math.min(reconnectAttempt + 1, 5)
      reconnectTimer = window.setTimeout(() => {
        if (listeners.size > 0 && token.value) {
          connect()
        }
      }, delay)
    }
  }

  const subscribe = (handler: EventStreamHandler): (() => void) => {
    listeners.add(handler)
    if (import.meta.client && token.value) {
      connect()
    }
    return () => {
      listeners.delete(handler)
      if (listeners.size === 0) {
        closeSource()
      }
    }
  }

  const onEventStream = (handler: EventStreamHandler) => {
    const unsubscribe = subscribe(handler)
    if (getCurrentInstance()) {
      onUnmounted(() => {
        unsubscribe()
      })
    }
    return unsubscribe
  }

  return {
    connected,
    connect,
    disconnect: closeSource,
    subscribe,
    onEventStream,
  }
}
