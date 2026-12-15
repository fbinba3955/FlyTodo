import { util } from '@kit.ArkTS'

export interface CalendarDateParts {
  year: number
  month: number
  day: number
  hour: number
  minute: number
}

export class DateTimeUtil {
  static generateUuid(): string {
    try {
      return util.generateRandomUUID(true)
    } catch (_) {
      const hex = '0123456789abcdef'
      let out = ''
      for (let i = 0; i < 36; i++) {
        if (i === 8 || i === 13 || i === 18 || i === 23) {
          out += '-'
        } else if (i === 14) {
          out += '4'
        } else {
          const r = Math.floor(Math.random() * 16)
          out += hex.charAt(i === 19 ? ((r & 0x3) | 0x8) : r)
        }
      }
      return out
    }
  }

  static parseIsoToMs(iso?: string | null): number {
    if (!iso || iso.trim().length === 0) {
      return 0
    }
    const ms = Date.parse(iso)
    if (Number.isNaN(ms)) {
      return 0
    }
    return ms
  }

  static toIsoString(ms: number): string {
    return new Date(ms).toISOString()
  }

  static pad2(n: number): string {
    return n < 10 ? `0${n}` : `${n}`
  }

  static formatRelativeTime(iso?: string | null): string {
    const ms = DateTimeUtil.parseIsoToMs(iso)
    if (ms <= 0) {
      return ''
    }
    const now = Date.now()
    const diff = now - ms
    const absSec = Math.floor(Math.abs(diff) / 1000)
    if (diff >= 0 && absSec < 60) {
      return '刚刚'
    }
    if (diff >= 0 && absSec < 3600) {
      return `${Math.floor(absSec / 60)} 分钟前`
    }
    const d = new Date(ms)
    const today = new Date(now)
    const sameYear = d.getFullYear() === today.getFullYear()
    const sameDay = sameYear && d.getMonth() === today.getMonth() && d.getDate() === today.getDate()
    const hhmm = `${DateTimeUtil.pad2(d.getHours())}:${DateTimeUtil.pad2(d.getMinutes())}`
    if (sameDay) {
      return `今天 ${hhmm}`
    }
    const yesterday = new Date(now - 86400000)
    if (d.getFullYear() === yesterday.getFullYear() &&
      d.getMonth() === yesterday.getMonth() &&
      d.getDate() === yesterday.getDate()) {
      return `昨天 ${hhmm}`
    }
    const mmdd = `${DateTimeUtil.pad2(d.getMonth() + 1)}-${DateTimeUtil.pad2(d.getDate())}`
    if (sameYear) {
      return `${mmdd} ${hhmm}`
    }
    return `${d.getFullYear()}-${mmdd}`
  }

  static formatDueLabel(iso?: string | null): string {
    const ms = DateTimeUtil.parseIsoToMs(iso)
    if (ms <= 0) {
      return ''
    }
    const d = new Date(ms)
    const now = new Date()
    const hhmm = `${DateTimeUtil.pad2(d.getHours())}:${DateTimeUtil.pad2(d.getMinutes())}`
    if (d.getFullYear() === now.getFullYear() &&
      d.getMonth() === now.getMonth() &&
      d.getDate() === now.getDate()) {
      return `今天 ${hhmm}`
    }
    const tomorrow = new Date(now.getTime() + 86400000)
    if (d.getFullYear() === tomorrow.getFullYear() &&
      d.getMonth() === tomorrow.getMonth() &&
      d.getDate() === tomorrow.getDate()) {
      return `明天 ${hhmm}`
    }
    const mmdd = `${DateTimeUtil.pad2(d.getMonth() + 1)}月${DateTimeUtil.pad2(d.getDate())}日`
    if (d.getFullYear() === now.getFullYear()) {
      return `${mmdd} ${hhmm}`
    }
    return `${d.getFullYear()}-${DateTimeUtil.pad2(d.getMonth() + 1)}-${DateTimeUtil.pad2(d.getDate())} ${hhmm}`
  }

  static isOverdue(iso?: string | null, status?: string): boolean {
    if (status === 'done' || status === 'archived') {
      return false
    }
    const ms = DateTimeUtil.parseIsoToMs(iso)
    if (ms <= 0) {
      return false
    }
    return ms < Date.now()
  }

  static formatDuration(seconds: number): string {
    const total = Math.max(0, Math.floor(seconds))
    const m = Math.floor(total / 60)
    const s = total % 60
    return `${DateTimeUtil.pad2(m)}:${DateTimeUtil.pad2(s)}`
  }

  static formatFileSize(bytes: number): string {
    if (bytes <= 0) {
      return '0 B'
    }
    if (bytes < 1024) {
      return `${bytes} B`
    }
    if (bytes < 1024 * 1024) {
      return `${(bytes / 1024).toFixed(1)} KB`
    }
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
  }

  static msToCalendarParts(ms: number): CalendarDateParts {
    const d = new Date(ms)
    return {
      year: d.getFullYear(),
      month: d.getMonth() + 1,
      day: d.getDate(),
      hour: d.getHours(),
      minute: d.getMinutes()
    }
  }

  static todayAt(hour: number, minute: number): string {
    const d = new Date()
    d.setHours(hour, minute, 0, 0)
    return d.toISOString()
  }

  static tomorrowAt(hour: number, minute: number): string {
    const d = new Date(Date.now() + 86400000)
    d.setHours(hour, minute, 0, 0)
    return d.toISOString()
  }

  static subtractMinutesIso(iso: string, minutes: number): string {
    const ms = DateTimeUtil.parseIsoToMs(iso)
    if (ms <= 0) {
      return iso
    }
    return new Date(ms - minutes * 60 * 1000).toISOString()
  }
}
