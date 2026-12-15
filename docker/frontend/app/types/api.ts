/**
 * FlyTodo 后端 REST API TypeScript 契约定义
 * 与 docker/backend/app/schemas.py 保持 100% 字段对齐
 */

export type RegistrationMode = 'admin_only' | 'invite_only' | 'open'
export type UserRole = 'admin' | 'member'
export type DeviceType = 'web' | 'android' | 'harmonyos'
export type BookVisibility = 'private' | 'shared'
export type TagSource = 'user' | 'ai'
export type TodoStatus = 'pending' | 'in_progress' | 'done' | 'archived'
export type TodoPriority = 'low' | 'medium' | 'high'
export type EventSaveMode = 'raw' | 'ai'
export type EventEntryType = 'event' | 'note'
export type EventAiStatus = 'none' | 'pending' | 'processing' | 'completed' | 'failed'
export type EventAnalyzeStrategy = 'append' | 'replace_uncompleted'
export type TodoViewType = 'today' | 'upcoming' | 'overdue' | 'all' | 'completed'

// -------------------- 系统与初始化 --------------------

export interface SystemInfo {
  app_name: string
  version: string
  initialized: boolean
  has_default_llm: boolean
  registration_mode: RegistrationMode
  max_images_per_event: number
  max_image_size_mb: number
}

export interface BootstrapRequest {
  username: string
  display_name: string
  password: string
  timezone?: string
}

// -------------------- 认证与会话 --------------------

export interface UserProfile {
  id: string
  username: string
  display_name: string
  role: UserRole
  timezone: string
  default_book_id: string
  is_active: boolean
  created_at: string | null
}

export interface LoginRequest {
  username: string
  password: string
  device_type?: DeviceType
  device_name?: string
}

export interface RegisterRequest {
  username: string
  display_name: string
  password: string
  invite_code?: string
  timezone?: string
  device_type?: DeviceType
  device_name?: string
}

export interface AuthTokenResponse {
  token: string
  expires_at: string
  user: UserProfile
}

export interface UpdateProfileRequest {
  display_name?: string | null
  timezone?: string | null
  current_password?: string | null
  new_password?: string | null
}

export interface SessionItem {
  id: string
  device_type: string
  device_name: string
  is_current: boolean
  last_used_at: string
  expires_at: string
  created_at: string
}

export interface ApiTokenItem {
  id: string
  name: string
  token_prefix: string
  expires_at: string | null
  last_used_at: string | null
  is_expired: boolean
  created_at: string
}

export interface ApiTokenCreateRequest {
  name: string
  expires_days?: number | null
}

export interface ApiTokenCreateResponse extends ApiTokenItem {
  token: string
}

// -------------------- 事件簿与标签 --------------------

export interface TagItem {
  id: string
  book_id: string
  name: string
  color: string
  is_ai_created: boolean
  event_count: number
  created_at: string
}

export interface TagCreateRequest {
  name: string
  color?: string
}

export interface TagUpdateRequest {
  name?: string | null
  color?: string | null
}

export interface EventBookItem {
  id: string
  name: string
  description: string
  cover_color: string
  cover_url: string | null
  cover_thumb_url: string | null
  is_default: boolean
  visibility: BookVisibility
  sort_order: number
  event_count: number
  note_count: number
  pending_todo_count: number
  tag_count: number
  created_at: string
  updated_at: string
}

export interface EventBookDetail extends EventBookItem {
  tags: TagItem[]
}

export interface EventBookCreateRequest {
  name: string
  description?: string
  cover_color?: string
}

export interface EventBookUpdateRequest {
  name?: string | null
  description?: string | null
  cover_color?: string | null
  sort_order?: number | null
}

// -------------------- 事件与图片 --------------------

export interface EventImageItem {
  id: string
  sort_order: number
  original_filename: string
  mime_type: string
  file_size: number
  width: number
  height: number
  thumb_url: string
  original_url: string
  created_at: string
}

export interface EventAudioItem {
  id: string
  sort_order: number
  original_filename: string
  mime_type: string
  file_size: number
  duration_seconds: number
  audio_url: string
  created_at: string
}

export interface EventTagRef {
  id: string
  name: string
  color: string
  source: TagSource
}

export interface TodoItem {
  id: string
  book_id: string
  book_name: string
  event_id: string | null
  event_title: string | null
  event_thumb_url: string | null
  assignee_id: string | null
  title: string
  description: string
  status: TodoStatus
  priority: TodoPriority
  due_at: string | null
  remind_at: string | null
  is_ai_generated: boolean
  completed_at: string | null
  sort_order: number
  created_at: string
  updated_at: string
  deleted_at: string | null
}

export interface EventItem {
  id: string
  book_id: string
  book_name: string
  entry_type: EventEntryType
  source: string
  title: string
  note: string
  save_mode: EventSaveMode
  ai_status: EventAiStatus
  ai_brief: string
  ai_summary: string
  ai_error: string
  ai_provider_id: string | null
  ai_provider_name: string | null
  ai_tokens_used: number
  ai_duration_ms: number
  is_archived: boolean
  archived_at: string | null
  converted_to_note_at: string | null
  images: EventImageItem[]
  audios: EventAudioItem[]
  tags: EventTagRef[]
  todos: TodoItem[]
  created_at: string
  updated_at: string
}

export interface EventListResponse {
  items: EventItem[]
  total: number
  page: number
  page_size: number
}

export interface EventUpdateRequest {
  title?: string | null
  note?: string | null
  ai_brief?: string | null
  ai_summary?: string | null
  book_id?: string | null
  tag_ids?: string[] | null
  new_tags?: string[] | null
  is_archived?: boolean | null
  archive_todos?: boolean
}

export interface EventAnalyzeRequest {
  provider_id?: string | null
  strategy?: EventAnalyzeStrategy
}

export interface ReorderImagesRequest {
  image_ids: string[]
}

// -------------------- 待办请求与响应 --------------------

export interface TodoCreateRequest {
  book_id?: string | null
  event_id?: string | null
  title: string
  description?: string
  priority?: TodoPriority
  due_at?: string | null
  remind_at?: string | null
}

export interface TodoUpdateRequest {
  title?: string | null
  description?: string | null
  status?: TodoStatus | null
  priority?: TodoPriority | null
  due_at?: string | null
  remind_at?: string | null
  clear_due_at?: boolean
  clear_remind_at?: boolean
  sort_order?: number | null
}

export interface TodoListResponse {
  items: TodoItem[]
  total: number
  server_time: string
}

// -------------------- 管理员后台 --------------------

export interface AdminUserItem {
  id: string
  username: string
  display_name: string
  role: UserRole
  is_active: boolean
  timezone: string
  book_count: number
  event_count: number
  todo_count: number
  created_at: string
}

export interface AdminUserCreateRequest {
  username: string
  display_name: string
  password: string
  role?: UserRole
  timezone?: string
}

export interface AdminUserUpdateRequest {
  display_name?: string | null
  role?: UserRole | null
  is_active?: boolean | null
  new_password?: string | null
}

export interface InviteCodeItem {
  code: string
  max_uses: number
  used_count: number
  expires_at: string | null
  is_active: boolean
  created_at: string
}

export interface InviteCodeCreateRequest {
  max_uses?: number
  expires_days?: number | null
}

export interface LlmProviderItem {
  id: string
  name: string
  protocol: string
  base_url: string
  api_key_masked: string
  model_name: string
  max_image_edge: number
  timeout_seconds: number
  system_prompt: string
  is_default: boolean
  is_enabled: boolean
  created_at: string
  updated_at: string
}

export interface LlmProviderOption {
  id: string
  name: string
  model_name: string
  is_default: boolean
}

export interface LlmProviderCreateRequest {
  name: string
  protocol?: 'openai_compatible'
  base_url: string
  api_key?: string
  model_name: string
  max_image_edge?: number
  timeout_seconds?: number
  system_prompt?: string
  is_default?: boolean
  is_enabled?: boolean
}

export interface LlmProviderUpdateRequest {
  name?: string | null
  base_url?: string | null
  api_key?: string | null
  model_name?: string | null
  max_image_edge?: number | null
  timeout_seconds?: number | null
  system_prompt?: string | null
  is_default?: boolean | null
  is_enabled?: boolean | null
}

export interface LlmTestResponse {
  ok: boolean
  duration_ms: number
  message: string
  sample_output: string
}

export interface SystemSettings {
  registration_mode: RegistrationMode
  max_images_per_event: number
  max_image_size_mb: number
}

export interface SystemSettingsUpdateRequest {
  registration_mode?: RegistrationMode | null
  max_images_per_event?: number | null
  max_image_size_mb?: number | null
}

export interface AdminStats {
  user_count: number
  book_count: number
  event_count: number
  image_count: number
  storage_bytes: number
  todo_total: number
  todo_done: number
  ai_completed: number
  ai_failed: number
  ai_tokens_total: number
}

// -------------------- SSE 事件载荷 --------------------

export type EventStreamType =
  | 'event.ai_processing'
  | 'event.ai_completed'
  | 'event.ai_failed'

export interface EventStreamMessage {
  type: EventStreamType
  event_id: string
  book_id?: string
  ai_status?: EventAiStatus
  ai_error?: string
  title?: string
  todo_count?: number
  [key: string]: unknown
}
