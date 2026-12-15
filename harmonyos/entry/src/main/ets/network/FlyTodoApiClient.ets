import { rcp } from '@kit.RemoteCommunicationKit'
import {
  ApiOkResponse,
  AuthTokenResponse,
  EventAnalyzeRequest,
  EventBookCreateRequest,
  EventBookDetailResponse,
  EventBookItem,
  EventBookUpdateRequest,
  EventItem,
  EventListResponse,
  EventUpdateRequest,
  LlmProviderOption,
  LoginRequest,
  RegisterRequest,
  ReorderImagesRequest,
  SessionItem,
  SystemInfoResponse,
  TagCreateRequest,
  TagItem,
  TagUpdateRequest,
  TodoCreateRequest,
  TodoItem,
  TodoListResponse,
  TodoUpdateRequest,
  UpdateProfileRequest,
  UserProfile
} from '../model/ApiModels'
import { DraftAttachment, DraftEvent, ServerProbeResult } from '../model/LocalModels'
import { Logger } from '../utils/Logger'
import { ServerUrlNormalizer } from '../utils/ServerUrlNormalizer'

export class ApiError extends Error {
  statusCode: number
  isNetworkError: boolean

  constructor(message: string, statusCode: number = 0, isNetworkError: boolean = false) {
    super(message)
    this.statusCode = statusCode
    this.isNetworkError = isNetworkError
  }
}

export interface EventQueryParams {
  bookId?: string
  tagIds?: string[]
  aiStatus?: string
  saveMode?: string
  entryType?: string
  archived?: string
  q?: string
  page?: number
  pageSize?: number
}

export interface TodoQueryParams {
  bookId?: string
  eventId?: string
  view?: string
  status?: string
  priority?: string
  q?: string
  updatedSince?: string
}

interface ErrorBodyShape {
  detail?: string
  message?: string
}

export class FlyTodoApiClient {
  private static instance: FlyTodoApiClient | undefined = undefined
  private baseUrl: string = ''
  private token: string = ''
  private session: rcp.Session | undefined = undefined
  private onUnauthorized: (() => void) | undefined = undefined

  static getInstance(): FlyTodoApiClient {
    if (!FlyTodoApiClient.instance) {
      FlyTodoApiClient.instance = new FlyTodoApiClient()
    }
    return FlyTodoApiClient.instance
  }

  configure(baseUrl: string, token: string): void {
    this.baseUrl = baseUrl.endsWith('/') ? baseUrl.substring(0, baseUrl.length - 1) : baseUrl
    this.token = token
  }

  setUnauthorizedHandler(handler: () => void): void {
    this.onUnauthorized = handler
  }

  getBaseUrl(): string {
    return this.baseUrl
  }

  getToken(): string {
    return this.token
  }

  private getSession(): rcp.Session {
    if (!this.session) {
      this.session = rcp.createSession({
        requestConfiguration: {
          transfer: {
            timeout: {
              connectMs: 15000,
              transferMs: 60000
            }
          }
        }
      })
    }
    return this.session
  }

  private buildHeaders(includeAuth: boolean, contentType?: string): rcp.RequestHeaders {
    const headers: rcp.RequestHeaders = {
      'Accept': 'application/json'
    }
    if (contentType) {
      headers['Content-Type'] = contentType
    }
    if (includeAuth && this.token.length > 0) {
      headers['Authorization'] = `Bearer ${this.token}`
    }
    return headers
  }

  private extractErrorMessage(bodyText: string, statusCode: number): string {
    if (bodyText && bodyText.trim().length > 0) {
      try {
        const parsed = JSON.parse(bodyText) as ErrorBodyShape
        if (parsed.detail && parsed.detail.length > 0) {
          return parsed.detail
        }
        if (parsed.message && parsed.message.length > 0) {
          return parsed.message
        }
      } catch (_) {
      }
    }
    if (statusCode === 401) {
      return '登录状态已过期，请重新登录'
    }
    if (statusCode === 403) {
      return '无权限执行此操作'
    }
    if (statusCode === 404) {
      return '请求的资源不存在'
    }
    if (statusCode === 413) {
      return '上传文件超出服务端限制'
    }
    if (statusCode >= 500) {
      return `服务端异常 (${statusCode})`
    }
    return `请求失败 (${statusCode})`
  }

  private async requestJson<T>(
    method: string,
    path: string,
    bodyObj?: Object,
    includeAuth: boolean = true,
    overrideBaseUrl?: string
  ): Promise<T> {
    const root = overrideBaseUrl ?? this.baseUrl
    if (!root) {
      throw new ApiError('尚未配置服务器地址', 0, true)
    }
    const url = `${root}${path}`
    const headers = this.buildHeaders(includeAuth, bodyObj !== undefined ? 'application/json' : undefined)
    const content = bodyObj !== undefined ? JSON.stringify(bodyObj) : undefined
    const req = new rcp.Request(url, method, headers, content)

    let resp: rcp.Response
    try {
      resp = await this.getSession().fetch(req)
    } catch (err) {
      Logger.warn('ApiClient', `${method} ${path} network error: ${JSON.stringify(err)}`)
      throw new ApiError('网络连接失败，请检查服务器地址与网络状态', 0, true)
    }

    const statusCode = resp.statusCode
    const text = resp.toString() ?? ''
    if (statusCode === 401 && includeAuth) {
      this.onUnauthorized?.()
    }
    if (statusCode < 200 || statusCode >= 300) {
      throw new ApiError(this.extractErrorMessage(text, statusCode), statusCode, false)
    }
    if (!text || text.trim().length === 0) {
      const empty: Record<string, Object> = {}
      return empty as Object as T
    }
    try {
      return JSON.parse(text) as T
    } catch (_) {
      throw new ApiError('服务端返回数据格式异常', statusCode, false)
    }
  }

  private async requestMultipart<T>(
    method: string,
    path: string,
    fields: rcp.MultipartFormFields
  ): Promise<T> {
    if (!this.baseUrl) {
      throw new ApiError('尚未配置服务器地址', 0, true)
    }
    const url = `${this.baseUrl}${path}`
    const form = new rcp.MultipartForm(fields)
    const headers: rcp.RequestHeaders = {
      'Accept': 'application/json'
    }
    if (this.token.length > 0) {
      headers['Authorization'] = `Bearer ${this.token}`
    }
    const req = new rcp.Request(url, method, headers, form)

    let resp: rcp.Response
    try {
      resp = await this.getSession().fetch(req)
    } catch (err) {
      Logger.warn('ApiClient', `Multipart ${method} ${path} error: ${JSON.stringify(err)}`)
      throw new ApiError('上传失败，请检查网络连接', 0, true)
    }

    const statusCode = resp.statusCode
    const text = resp.toString() ?? ''
    if (statusCode === 401) {
      this.onUnauthorized?.()
    }
    if (statusCode < 200 || statusCode >= 300) {
      throw new ApiError(this.extractErrorMessage(text, statusCode), statusCode, false)
    }
    try {
      return JSON.parse(text) as T
    } catch (_) {
      throw new ApiError('服务端返回数据格式异常', statusCode, false)
    }
  }

  // -------------------- Server Probe & System --------------------

  private async probeSingleUrl(url: string): Promise<ServerProbeResult> {
    const startMs = Date.now()
    try {
      const info = await this.requestJson<SystemInfoResponse>('GET', '/api/v1/system/info', undefined, false, url)
      const latency = Math.max(1, Date.now() - startMs)
      if (!info || info.app_name !== 'FlyTodo') {
        return {
          ok: false,
          normalizedUrl: url,
          latencyMs: latency,
          errorCategory: 'NOT_FLYTODO',
          errorMessage: '目标地址可连通，但不是有效的 FlyTodo 服务',
          needsHttpConfirm: false
        }
      }
      return {
        ok: true,
        normalizedUrl: url,
        latencyMs: latency,
        info: info,
        errorCategory: '',
        errorMessage: '',
        needsHttpConfirm: false
      }
    } catch (err) {
      const latency = Math.max(1, Date.now() - startMs)
      const apiErr = err instanceof ApiError ? err : new ApiError('无法连接到服务器', 0, true)
      return {
        ok: false,
        normalizedUrl: url,
        latencyMs: latency,
        errorCategory: apiErr.isNetworkError ? 'NETWORK' : 'HTTP',
        errorMessage: apiErr.message,
        needsHttpConfirm: false
      }
    }
  }

  async probeServer(rawInput: string, allowPublicHttpFallback: boolean = false): Promise<ServerProbeResult> {
    const plan = ServerUrlNormalizer.buildPlan(rawInput)
    if (!plan.primaryUrl) {
      return {
        ok: false,
        normalizedUrl: '',
        latencyMs: 0,
        errorCategory: 'INVALID_URL',
        errorMessage: '请输入有效的服务器地址',
        needsHttpConfirm: false
      }
    }

    const first = await this.probeSingleUrl(plan.primaryUrl)
    if (first.ok) {
      return first
    }

    if (plan.fallbackUrl) {
      if (plan.isPrivateHost || allowPublicHttpFallback) {
        const second = await this.probeSingleUrl(plan.fallbackUrl)
        if (second.ok) {
          return second
        }
        return first
      }
      // Public domain without protocol where https failed: ask user whether to try insecure http
      return {
        ok: false,
        normalizedUrl: plan.primaryUrl,
        latencyMs: first.latencyMs,
        errorCategory: first.errorCategory,
        errorMessage: `HTTPS 连接失败（${first.errorMessage}），是否尝试 HTTP 明文连接？`,
        needsHttpConfirm: true
      }
    }

    return first
  }

  async getSystemInfo(): Promise<SystemInfoResponse> {
    return this.requestJson<SystemInfoResponse>('GET', '/api/v1/system/info', undefined, false)
  }

  async listLlmOptions(): Promise<LlmProviderOption[]> {
    return this.requestJson<LlmProviderOption[]>('GET', '/api/v1/system/llm-options')
  }

  // -------------------- Auth & Sessions --------------------

  async login(req: LoginRequest): Promise<AuthTokenResponse> {
    return this.requestJson<AuthTokenResponse>('POST', '/api/v1/auth/login', req, false)
  }

  async register(req: RegisterRequest): Promise<AuthTokenResponse> {
    return this.requestJson<AuthTokenResponse>('POST', '/api/v1/auth/register', req, false)
  }

  async logout(): Promise<ApiOkResponse> {
    return this.requestJson<ApiOkResponse>('POST', '/api/v1/auth/logout')
  }

  async getMe(): Promise<UserProfile> {
    return this.requestJson<UserProfile>('GET', '/api/v1/auth/me')
  }

  async updateMe(req: UpdateProfileRequest): Promise<UserProfile> {
    return this.requestJson<UserProfile>('PATCH', '/api/v1/auth/me', req)
  }

  async listSessions(): Promise<SessionItem[]> {
    return this.requestJson<SessionItem[]>('GET', '/api/v1/auth/sessions')
  }

  async revokeSession(sessionId: string): Promise<ApiOkResponse> {
    return this.requestJson<ApiOkResponse>('DELETE', `/api/v1/auth/sessions/${encodeURIComponent(sessionId)}`)
  }

  // -------------------- Books & Tags --------------------

  async listBooks(): Promise<EventBookItem[]> {
    return this.requestJson<EventBookItem[]>('GET', '/api/v1/books')
  }

  async createBook(req: EventBookCreateRequest): Promise<EventBookItem> {
    return this.requestJson<EventBookItem>('POST', '/api/v1/books', req)
  }

  async getBookDetail(bookId: string): Promise<EventBookDetailResponse> {
    return this.requestJson<EventBookDetailResponse>('GET', `/api/v1/books/${encodeURIComponent(bookId)}`)
  }

  async updateBook(bookId: string, req: EventBookUpdateRequest): Promise<EventBookItem> {
    return this.requestJson<EventBookItem>('PATCH', `/api/v1/books/${encodeURIComponent(bookId)}`, req)
  }

  async uploadBookCover(bookId: string, sandboxPath: string, fileName: string, mimeType: string): Promise<EventBookItem> {
    const fileField: rcp.FormFieldFileValue = {
      contentType: mimeType || 'image/jpeg',
      remoteFileName: fileName || 'cover.jpg',
      contentOrPath: sandboxPath
    }
    const fields: rcp.MultipartFormFields = {
      'file': fileField
    }
    return this.requestMultipart<EventBookItem>('POST', `/api/v1/books/${encodeURIComponent(bookId)}/cover`, fields)
  }

  async deleteBookCover(bookId: string): Promise<EventBookItem> {
    return this.requestJson<EventBookItem>('DELETE', `/api/v1/books/${encodeURIComponent(bookId)}/cover`)
  }

  async deleteBook(bookId: string, strategy: string): Promise<ApiOkResponse> {
    return this.requestJson<ApiOkResponse>(
      'DELETE',
      `/api/v1/books/${encodeURIComponent(bookId)}?strategy=${encodeURIComponent(strategy)}`
    )
  }

  async listBookTags(bookId: string): Promise<TagItem[]> {
    return this.requestJson<TagItem[]>('GET', `/api/v1/books/${encodeURIComponent(bookId)}/tags`)
  }

  async createBookTag(bookId: string, req: TagCreateRequest): Promise<TagItem> {
    return this.requestJson<TagItem>('POST', `/api/v1/books/${encodeURIComponent(bookId)}/tags`, req)
  }

  async updateBookTag(bookId: string, tagId: string, req: TagUpdateRequest): Promise<TagItem> {
    return this.requestJson<TagItem>(
      'PATCH',
      `/api/v1/books/${encodeURIComponent(bookId)}/tags/${encodeURIComponent(tagId)}`,
      req
    )
  }

  async deleteBookTag(bookId: string, tagId: string): Promise<ApiOkResponse> {
    return this.requestJson<ApiOkResponse>(
      'DELETE',
      `/api/v1/books/${encodeURIComponent(bookId)}/tags/${encodeURIComponent(tagId)}`
    )
  }

  // -------------------- Events --------------------

  async listEvents(params: EventQueryParams): Promise<EventListResponse> {
    const pairs: string[] = []
    if (params.bookId) {
      pairs.push(`book_id=${encodeURIComponent(params.bookId)}`)
    }
    if (params.tagIds && params.tagIds.length > 0) {
      pairs.push(`tag_ids=${encodeURIComponent(params.tagIds.join(','))}`)
    }
    if (params.aiStatus) {
      pairs.push(`ai_status=${encodeURIComponent(params.aiStatus)}`)
    }
    if (params.saveMode) {
      pairs.push(`save_mode=${encodeURIComponent(params.saveMode)}`)
    }
    if (params.entryType) {
      pairs.push(`entry_type=${encodeURIComponent(params.entryType)}`)
    }
    if (params.archived) {
      pairs.push(`archived=${encodeURIComponent(params.archived)}`)
    }
    if (params.q && params.q.trim().length > 0) {
      pairs.push(`q=${encodeURIComponent(params.q.trim())}`)
    }
    pairs.push(`page=${params.page ?? 1}`)
    pairs.push(`page_size=${params.pageSize ?? 30}`)
    return this.requestJson<EventListResponse>('GET', `/api/v1/events?${pairs.join('&')}`)
  }

  async getEventDetail(eventId: string): Promise<EventItem> {
    return this.requestJson<EventItem>('GET', `/api/v1/events/${encodeURIComponent(eventId)}`)
  }

  async createEventFromDraft(draft: DraftEvent): Promise<EventItem> {
    const fields: rcp.MultipartFormFields = {}
    if (draft.bookId) {
      fields['book_id'] = draft.bookId
    }
    fields['title'] = draft.title
    fields['note'] = draft.note
    fields['save_mode'] = draft.saveMode || 'ai'
    fields['entry_type'] = draft.entryType || 'event'
    if (draft.providerId) {
      fields['provider_id'] = draft.providerId
    }
    if (draft.tagIds.length > 0) {
      fields['tag_ids'] = JSON.stringify(draft.tagIds)
    }
    if (draft.newTags.length > 0) {
      fields['new_tags'] = JSON.stringify(draft.newTags)
    }
    fields['source'] = draft.source || 'harmony_app'
    fields['client_request_id'] = draft.clientRequestId

    const imageFiles: rcp.FormFieldFileValue[] = []
    const audioFiles: rcp.FormFieldFileValue[] = []
    for (let i = 0; i < draft.attachments.length; i++) {
      const att = draft.attachments[i]
      const fileVal: rcp.FormFieldFileValue = {
        contentType: att.mimeType || (att.type === 'audio' ? 'audio/mp4' : 'image/jpeg'),
        remoteFileName: att.fileName,
        contentOrPath: att.sandboxPath
      }
      if (att.type === 'audio') {
        audioFiles.push(fileVal)
      } else {
        imageFiles.push(fileVal)
      }
    }
    if (imageFiles.length > 0) {
      fields['images'] = imageFiles
    }
    if (audioFiles.length > 0) {
      fields['audios'] = audioFiles
    }
    return this.requestMultipart<EventItem>('POST', '/api/v1/events', fields)
  }

  async updateEvent(eventId: string, req: EventUpdateRequest): Promise<EventItem> {
    return this.requestJson<EventItem>('PATCH', `/api/v1/events/${encodeURIComponent(eventId)}`, req)
  }

  async deleteEvent(eventId: string, deleteTodos: boolean): Promise<ApiOkResponse> {
    return this.requestJson<ApiOkResponse>(
      'DELETE',
      `/api/v1/events/${encodeURIComponent(eventId)}?delete_todos=${deleteTodos ? 'true' : 'false'}`
    )
  }

  async analyzeEvent(eventId: string, req: EventAnalyzeRequest): Promise<EventItem> {
    return this.requestJson<EventItem>('POST', `/api/v1/events/${encodeURIComponent(eventId)}/analyze`, req)
  }

  async convertEventToNote(eventId: string): Promise<EventItem> {
    return this.requestJson<EventItem>('POST', `/api/v1/events/${encodeURIComponent(eventId)}/convert-to-note`)
  }

  async appendEventImages(eventId: string, attachments: DraftAttachment[]): Promise<EventItem> {
    const files: rcp.FormFieldFileValue[] = []
    for (let i = 0; i < attachments.length; i++) {
      const att = attachments[i]
      files.push({
        contentType: att.mimeType || 'image/jpeg',
        remoteFileName: att.fileName,
        contentOrPath: att.sandboxPath
      })
    }
    const fields: rcp.MultipartFormFields = {
      'images': files
    }
    return this.requestMultipart<EventItem>('POST', `/api/v1/events/${encodeURIComponent(eventId)}/images`, fields)
  }

  async reorderEventImages(eventId: string, imageIds: string[]): Promise<EventItem> {
    const req: ReorderImagesRequest = { image_ids: imageIds }
    return this.requestJson<EventItem>('PATCH', `/api/v1/events/${encodeURIComponent(eventId)}/images/reorder`, req)
  }

  async deleteEventImage(eventId: string, imageId: string): Promise<EventItem> {
    return this.requestJson<EventItem>(
      'DELETE',
      `/api/v1/events/${encodeURIComponent(eventId)}/images/${encodeURIComponent(imageId)}`
    )
  }

  async appendEventAudios(eventId: string, attachments: DraftAttachment[]): Promise<EventItem> {
    const files: rcp.FormFieldFileValue[] = []
    for (let i = 0; i < attachments.length; i++) {
      const att = attachments[i]
      files.push({
        contentType: att.mimeType || 'audio/mp4',
        remoteFileName: att.fileName,
        contentOrPath: att.sandboxPath
      })
    }
    const fields: rcp.MultipartFormFields = {
      'audios': files
    }
    return this.requestMultipart<EventItem>('POST', `/api/v1/events/${encodeURIComponent(eventId)}/audios`, fields)
  }

  async deleteEventAudio(eventId: string, audioId: string): Promise<EventItem> {
    return this.requestJson<EventItem>(
      'DELETE',
      `/api/v1/events/${encodeURIComponent(eventId)}/audios/${encodeURIComponent(audioId)}`
    )
  }

  // -------------------- Todos --------------------

  async listTodos(params: TodoQueryParams): Promise<TodoListResponse> {
    const pairs: string[] = []
    if (params.bookId) {
      pairs.push(`book_id=${encodeURIComponent(params.bookId)}`)
    }
    if (params.eventId) {
      pairs.push(`event_id=${encodeURIComponent(params.eventId)}`)
    }
    if (params.view) {
      pairs.push(`view=${encodeURIComponent(params.view)}`)
    }
    if (params.status) {
      pairs.push(`status=${encodeURIComponent(params.status)}`)
    }
    if (params.priority) {
      pairs.push(`priority=${encodeURIComponent(params.priority)}`)
    }
    if (params.q && params.q.trim().length > 0) {
      pairs.push(`q=${encodeURIComponent(params.q.trim())}`)
    }
    if (params.updatedSince) {
      pairs.push(`updated_since=${encodeURIComponent(params.updatedSince)}`)
    }
    const query = pairs.length > 0 ? `?${pairs.join('&')}` : ''
    return this.requestJson<TodoListResponse>('GET', `/api/v1/todos${query}`)
  }

  async listTodoReminders(withinHours: number = 168): Promise<TodoItem[]> {
    return this.requestJson<TodoItem[]>('GET', `/api/v1/todos/reminders?within_hours=${withinHours}`)
  }

  async createTodo(req: TodoCreateRequest): Promise<TodoItem> {
    return this.requestJson<TodoItem>('POST', '/api/v1/todos', req)
  }

  async getTodo(todoId: string): Promise<TodoItem> {
    return this.requestJson<TodoItem>('GET', `/api/v1/todos/${encodeURIComponent(todoId)}`)
  }

  async updateTodo(todoId: string, req: TodoUpdateRequest): Promise<TodoItem> {
    return this.requestJson<TodoItem>('PATCH', `/api/v1/todos/${encodeURIComponent(todoId)}`, req)
  }

  async deleteTodo(todoId: string): Promise<ApiOkResponse> {
    return this.requestJson<ApiOkResponse>('DELETE', `/api/v1/todos/${encodeURIComponent(todoId)}`)
  }
}
