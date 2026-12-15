import { util } from '@kit.ArkTS'
import { http } from '@kit.NetworkKit'
import { SseEventPayload } from '../model/ApiModels'
import { Logger } from '../utils/Logger'
import { FlyTodoApiClient } from './FlyTodoApiClient'

export type SseEventListener = (eventName: string, payload: SseEventPayload) => void

export class EventSseClient {
  private static instance: EventSseClient | undefined = undefined
  private httpRequest: http.HttpRequest | undefined = undefined
  private connected: boolean = false
  private shouldRun: boolean = false
  private reconnectTimer: number = -1
  private bgDisconnectTimer: number = -1
  private backoffMs: number = 2000
  private buffer: string = ''
  private currentEventName: string = 'message'
  private listeners: SseEventListener[] = []
  private readonly decoder: util.TextDecoder = util.TextDecoder.create('utf-8')

  static getInstance(): EventSseClient {
    if (!EventSseClient.instance) {
      EventSseClient.instance = new EventSseClient()
    }
    return EventSseClient.instance
  }

  addListener(listener: SseEventListener): void {
    if (this.listeners.indexOf(listener) < 0) {
      this.listeners.push(listener)
    }
  }

  removeListener(listener: SseEventListener): void {
    const idx = this.listeners.indexOf(listener)
    if (idx >= 0) {
      this.listeners.splice(idx, 1)
    }
  }

  start(): void {
    this.clearBgDisconnectTimer()
    this.shouldRun = true
    if (this.connected || this.httpRequest !== undefined) {
      return
    }
    this.connectNow()
  }

  onForeground(): void {
    this.clearBgDisconnectTimer()
    this.backoffMs = 2000
    if (FlyTodoApiClient.getInstance().getToken().length > 0) {
      this.start()
    }
  }

  onBackground(): void {
    this.clearBgDisconnectTimer()
    this.bgDisconnectTimer = setTimeout((): void => {
      this.bgDisconnectTimer = -1
      Logger.info('EventSse', 'App in background 30s, closing SSE cleanly')
      this.stop()
    }, 30000)
  }

  stop(): void {
    this.shouldRun = false
    this.clearReconnectTimer()
    this.clearBgDisconnectTimer()
    this.closeCurrentRequest()
  }

  private clearReconnectTimer(): void {
    if (this.reconnectTimer >= 0) {
      clearTimeout(this.reconnectTimer)
      this.reconnectTimer = -1
    }
  }

  private clearBgDisconnectTimer(): void {
    if (this.bgDisconnectTimer >= 0) {
      clearTimeout(this.bgDisconnectTimer)
      this.bgDisconnectTimer = -1
    }
  }

  private closeCurrentRequest(): void {
    this.connected = false
    if (this.httpRequest) {
      try {
        this.httpRequest.off('dataReceive')
        this.httpRequest.off('dataEnd')
        this.httpRequest.destroy()
      } catch (_) {
      }
      this.httpRequest = undefined
    }
  }

  private connectNow(): void {
    if (!this.shouldRun) {
      return
    }
    const client = FlyTodoApiClient.getInstance()
    const baseUrl = client.getBaseUrl()
    const token = client.getToken()
    if (!baseUrl || !token) {
      return
    }

    this.closeCurrentRequest()
    this.buffer = ''
    this.currentEventName = 'message'

    const req = http.createHttp()
    this.httpRequest = req

    req.on('dataReceive', (chunk: ArrayBuffer): void => {
      try {
        const text = this.decoder.decodeToString(new Uint8Array(chunk))
        this.processChunk(text)
      } catch (err) {
        Logger.warn('EventSse', `decode chunk failed: ${JSON.stringify(err)}`)
      }
    })

    req.on('dataEnd', (): void => {
      this.connected = false
      this.scheduleReconnect()
    })

    const url = `${baseUrl}/api/v1/events/stream`
    const headers: Record<string, string> = {
      'Authorization': `Bearer ${token}`,
      'Accept': 'text/event-stream',
      'Cache-Control': 'no-cache'
    }

    req.requestInStream(url, {
      method: http.RequestMethod.GET,
      header: headers,
      connectTimeout: 15000,
      readTimeout: 45000
    }).then((responseCode: number): void => {
      if (responseCode === 200) {
        this.connected = true
        this.backoffMs = 2000
      } else {
        this.connected = false
        this.scheduleReconnect()
      }
    }).catch((err: Object): void => {
      Logger.debug('EventSse', `stream ended/error: ${JSON.stringify(err)}`)
      this.connected = false
      this.scheduleReconnect()
    })
  }

  private scheduleReconnect(): void {
    this.closeCurrentRequest()
    if (!this.shouldRun) {
      return
    }
    this.clearReconnectTimer()
    const delay = this.backoffMs
    this.backoffMs = Math.min(30000, this.backoffMs * 2)
    this.reconnectTimer = setTimeout((): void => {
      this.reconnectTimer = -1
      this.connectNow()
    }, delay)
  }

  private processChunk(chunk: string): void {
    this.buffer += chunk
    let lineEnd = this.buffer.indexOf('\n')
    while (lineEnd >= 0) {
      let line = this.buffer.substring(0, lineEnd)
      this.buffer = this.buffer.substring(lineEnd + 1)
      if (line.endsWith('\r')) {
        line = line.substring(0, line.length - 1)
      }

      if (line.length === 0) {
        this.currentEventName = 'message'
      } else if (line.startsWith(':')) {
        // keepalive heartbeat comment
      } else if (line.startsWith('event:')) {
        this.currentEventName = line.substring(6).trim()
      } else if (line.startsWith('data:')) {
        const dataRaw = line.substring(5).trim()
        this.emitEvent(this.currentEventName, dataRaw)
      }
      lineEnd = this.buffer.indexOf('\n')
    }
  }

  private emitEvent(eventName: string, dataRaw: string): void {
    let payload: SseEventPayload = {}
    if (dataRaw.length > 0) {
      try {
        payload = JSON.parse(dataRaw) as SseEventPayload
      } catch (_) {
      }
    }
    if (eventName === 'connected') {
      this.connected = true
      this.backoffMs = 2000
    }
    for (let i = 0; i < this.listeners.length; i++) {
      try {
        this.listeners[i](eventName, payload)
      } catch (err) {
        Logger.warn('EventSse', `listener error: ${JSON.stringify(err)}`)
      }
    }
  }
}
