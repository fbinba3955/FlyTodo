/**
 * Backend API Data Transfer Objects strictly aligned with docker/backend/app/schemas.py.
 */

export interface SystemInfoResponse {
  app_name: string
  version: string
  initialized: boolean
  has_default_llm: boolean
  registration_mode: string // 'admin_only' | 'invite_only' | 'open'
  max_images_per_event: number
  max_image_size_mb: number
}

export interface UserProfile {
  id: string
  username: string
  display_name: string
  role: string // 'admin' | 'member'
  timezone: string
  default_book_id: string
  is_active: boolean
  created_at?: string | null
}

export interface LoginRequest {
  username: string
  password: string
  device_type: string
  device_name: string
}

export interface RegisterRequest {
  username: string
  display_name: string
  password: string
  invite_code: string
  timezone: string
  device_type: string
  device_name: string
}

export interface AuthTokenResponse {
  token: string
  expires_at: string
  user: UserProfile
}

export interface UpdateProfileRequest {
  display_name?: string
  timezone?: string
  current_password?: string
  new_password?: string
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
  color: string
}

export interface TagUpdateRequest {
  name?: string
  color?: string
}

export interface EventBookItem {
  id: string
  name: string
  description: string
  cover_color: string
  cover_url?: string | null
  cover_thumb_url?: string | null
  is_default: boolean
  visibility: string // 'private' | 'shared'
  sort_order: number
  event_count: number
  note_count?: number
  pending_todo_count: number
  tag_count: number
  created_at: string
  updated_at: string
}

export interface EventBookDetailResponse extends EventBookItem {
  tags: TagItem[]
}

export interface EventBookCreateRequest {
  name: string
  description: string
  cover_color: string
}

export interface EventBookUpdateRequest {
  name?: string
  description?: string
  cover_color?: string
  sort_order?: number
}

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
  source: string // 'user' | 'ai'
}

export interface TodoItem {
  id: string
  book_id: string
  book_name: string
  event_id?: string | null
  event_title?: string | null
  event_thumb_url?: string | null
  assignee_id?: string | null
  title: string
  description: string
  status: string // 'pending' | 'in_progress' | 'done' | 'archived'
  priority: string // 'low' | 'medium' | 'high'
  due_at?: string | null
  remind_at?: string | null
  is_ai_generated: boolean
  completed_at?: string | null
  sort_order: number
  created_at: string
  updated_at: string
  deleted_at?: string | null
}

export interface EventItem {
  id: string
  book_id: string
  book_name: string
  entry_type?: string // 'event' | 'note'
  source: string
  title: string
  note: string
  save_mode: string // 'raw' | 'ai'
  ai_status: string // 'none' | 'pending' | 'processing' | 'completed' | 'failed'
  ai_brief: string
  ai_summary: string
  ai_error: string
  ai_provider_id?: string | null
  ai_provider_name?: string | null
  ai_tokens_used: number
  ai_duration_ms: number
  is_archived: boolean
  archived_at?: string | null
  converted_to_note_at?: string | null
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
  title?: string
  note?: string
  ai_brief?: string
  ai_summary?: string
  book_id?: string
  tag_ids?: string[]
  new_tags?: string[]
  is_archived?: boolean
  archive_todos?: boolean
}

export interface EventAnalyzeRequest {
  provider_id?: string | null
  strategy: string // 'append' | 'replace_uncompleted'
}

export interface ReorderImagesRequest {
  image_ids: string[]
}

export interface TodoCreateRequest {
  book_id?: string
  event_id?: string
  title: string
  description: string
  priority: string
  due_at?: string | null
  remind_at?: string | null
}

export interface TodoUpdateRequest {
  title?: string
  description?: string
  status?: string
  priority?: string
  due_at?: string | null
  remind_at?: string | null
  clear_due_at?: boolean
  clear_remind_at?: boolean
  sort_order?: number
}

export interface TodoListResponse {
  items: TodoItem[]
  total: number
  server_time: string
}

export interface LlmProviderOption {
  id: string
  name: string
  model_name: string
  is_default: boolean
}

export interface ApiOkResponse {
  ok: boolean
  message?: string
  deleted_id?: string
  strategy?: string
}

export interface SseEventPayload {
  event_id?: string
  book_id?: string
  ai_status?: string
  ai_error?: string
  title?: string
  todo_count?: number
  provider_id?: string
  provider_name?: string
  tokens_used?: number
  duration_ms?: number
}
