export class AppConstants {
  static readonly TOP_AVOID_HEIGHT: string = 'flytodo_top_avoid_height'
  static readonly BOTTOM_AVOID_HEIGHT: string = 'flytodo_bottom_avoid_height'
  static readonly THEME_MODE_KEY: string = 'flytodo_theme_mode'
  static readonly REMINDER_ENABLED_KEY: string = 'flytodo_reminder_enabled'
  static readonly REMINDER_LEAD_MINUTES_KEY: string = 'flytodo_reminder_lead_minutes'
  static readonly PENDING_DEEP_LINK_KEY: string = 'flytodo_pending_deep_link'
  static readonly SHARE_INCOMING_KEY: string = 'flytodo_share_incoming'
  static readonly MINI_TITLE_BAR_HEIGHT: number = 56
  static readonly TAB_BAR_CONTENT_END_OFFSET: number = 104

  static readonly ROUTE_BOOK_WALL: string = 'BookWallPage'
  static readonly ROUTE_EVENT_DETAIL: string = 'EventDetailNotePage'
  static readonly ROUTE_COMPOSER: string = 'UnifiedComposerPage'
  static readonly ROUTE_DRAFT_BOX: string = 'DraftBoxPage'
  static readonly ROUTE_SETTINGS: string = 'SettingsPage'

  static readonly PRESET_COLORS: string[] = [
    '#0A59F7',
    '#2563EB',
    '#0EA5E9',
    '#10B981',
    '#16A34A',
    '#D97706',
    '#EA580C',
    '#DC2626',
    '#E11D48',
    '#9333EA',
    '#6366F1',
    '#475569'
  ]

  static readonly DEFAULT_MAX_IMAGES: number = 9
  static readonly DEFAULT_MAX_AUDIOS: number = 5
  static readonly DEFAULT_MAX_IMAGE_SIZE_MB: number = 15
  static readonly MAX_REMINDER_QUOTA: number = 30
  static readonly MEDIA_CACHE_MAX_BYTES: number = 250 * 1024 * 1024
}
