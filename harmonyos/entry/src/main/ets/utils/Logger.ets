import { hilog } from '@kit.PerformanceAnalysisKit'

const LOG_DOMAIN: number = 0x2026
const DEFAULT_TAG: string = 'FlyTodo'

export class Logger {
  static debug(tag: string, message: string): void {
    hilog.debug(LOG_DOMAIN, tag || DEFAULT_TAG, '%{public}s', message)
  }

  static info(tag: string, message: string): void {
    hilog.info(LOG_DOMAIN, tag || DEFAULT_TAG, '%{public}s', message)
  }

  static warn(tag: string, message: string): void {
    hilog.warn(LOG_DOMAIN, tag || DEFAULT_TAG, '%{public}s', message)
  }

  static error(tag: string, message: string): void {
    hilog.error(LOG_DOMAIN, tag || DEFAULT_TAG, '%{public}s', message)
  }
}
