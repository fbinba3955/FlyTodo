import { EventImageItem, SystemInfoResponse } from './ApiModels'

export enum ThemeMode {
  SYSTEM = 0,
  LIGHT = 1,
  DARK = 2
}

export enum DraftStatus {
  LOCAL_DRAFT = 'LOCAL_DRAFT',
  QUEUED = 'QUEUED',
  UPLOADING = 'UPLOADING',
  FAILED_RETRYABLE = 'FAILED_RETRYABLE',
  FAILED_FATAL = 'FAILED_FATAL',
  SYNCED = 'SYNCED'
}

export interface ServerProfile {
  profileId: string
  alias: string
  baseUrl: string
  allowInsecureHttp: boolean
  userId: string
  username: string
  displayName: string
  role: string
  timezone: string
  defaultBookId: string
  lastActiveBookId: string
  tokenRefKey: string
  serverCapabilitiesJson: string
  isActive: boolean
  updatedAt: number
}

export interface DraftAttachment {
  id: string
  type: string // 'image' | 'audio'
  sandboxPath: string
  fileName: string
  mimeType: string
  fileSize: number
  durationSeconds: number
  sortOrder: number
}

export interface DraftEvent {
  draftId: string
  profileId: string
  clientRequestId: string
  bookId: string
  title: string
  note: string
  saveMode: string // 'ai' | 'raw'
  entryType?: string // 'event' | 'note'
  providerId: string
  tagIds: string[]
  newTags: string[]
  source: string // 'harmony_app' | 'harmony_share'
  attachments: DraftAttachment[]
  status: string // DraftStatus
  retryCount: number
  lastError: string
  createdAt: number
  updatedAt: number
}

export interface HarmonyReminderRecord {
  todoId: string
  profileId: string
  reminderId: number
  remindAtMs: number
  title: string
  eventId: string
}

export interface ServerProbeResult {
  ok: boolean
  normalizedUrl: string
  latencyMs: number
  info?: SystemInfoResponse
  errorCategory: string
  errorMessage: string
  needsHttpConfirm: boolean
}

export interface ComposerRouteParam {
  bookId: string
  draftId: string
  initialAction: string // 'note' | 'camera' | 'audio'
  entryType?: string // 'event' | 'note'
}

export interface EventDetailRouteParam {
  eventId: string
}

export interface ImageLightboxState {
  visible: boolean
  images: EventImageItem[]
  localPaths: string[]
  initialIndex: number
}

export interface SharedIncomingPayload {
  draftId: string
  text: string
  attachments: DraftAttachment[]
  truncatedHint: string
}

export interface PresetTagDraft {
  name: string
  color: string
}
