import { common, ConfigurationConstant } from '@kit.AbilityKit'
import { preferences } from '@kit.ArkData'
import { resourceManager } from '@kit.LocalizationKit'
import { AppConstants } from '../model/AppConstants'
import { ThemeMode } from '../model/LocalModels'
import { Logger } from '../utils/Logger'

const PREF_STORE_NAME: string = 'flytodo_prefs'

export class ThemePreferenceStore {
  private static instance: ThemePreferenceStore | undefined = undefined
  private pref: preferences.Preferences | undefined = undefined
  private currentTheme: ThemeMode = ThemeMode.SYSTEM
  private reminderEnabled: boolean = true
  private reminderLeadMinutes: number = 15

  static getInstance(): ThemePreferenceStore {
    if (!ThemePreferenceStore.instance) {
      ThemePreferenceStore.instance = new ThemePreferenceStore()
    }
    return ThemePreferenceStore.instance
  }

  init(context: common.Context): void {
    try {
      this.pref = preferences.getPreferencesSync(context, { name: PREF_STORE_NAME })
      const savedTheme = this.pref.getSync(AppConstants.THEME_MODE_KEY, ThemeMode.SYSTEM) as number
      if (savedTheme === ThemeMode.LIGHT || savedTheme === ThemeMode.DARK || savedTheme === ThemeMode.SYSTEM) {
        this.currentTheme = savedTheme as ThemeMode
      } else {
        this.currentTheme = ThemeMode.SYSTEM
      }
      this.reminderEnabled = this.pref.getSync(AppConstants.REMINDER_ENABLED_KEY, true) as boolean
      this.reminderLeadMinutes = this.pref.getSync(AppConstants.REMINDER_LEAD_MINUTES_KEY, 15) as number
      AppStorage.setOrCreate(AppConstants.THEME_MODE_KEY, this.currentTheme)
      AppStorage.setOrCreate(AppConstants.REMINDER_ENABLED_KEY, this.reminderEnabled)
      AppStorage.setOrCreate(AppConstants.REMINDER_LEAD_MINUTES_KEY, this.reminderLeadMinutes)
    } catch (err) {
      Logger.error('ThemePref', `init failed: ${JSON.stringify(err)}`)
    }
  }

  getThemeMode(): ThemeMode {
    return this.currentTheme
  }

  setThemeMode(context: common.Context, mode: ThemeMode): void {
    this.currentTheme = mode
    AppStorage.setOrCreate(AppConstants.THEME_MODE_KEY, mode)
    try {
      if (!this.pref) {
        this.pref = preferences.getPreferencesSync(context, { name: PREF_STORE_NAME })
      }
      this.pref.putSync(AppConstants.THEME_MODE_KEY, mode)
      this.pref.flushSync()
    } catch (err) {
      Logger.error('ThemePref', `save theme failed: ${JSON.stringify(err)}`)
    }
    this.applyColorMode(context)
  }

  applyColorMode(context: common.Context): void {
    try {
      const appCtx = context.getApplicationContext()
      if (this.currentTheme === ThemeMode.DARK) {
        appCtx.setColorMode(ConfigurationConstant.ColorMode.COLOR_MODE_DARK)
      } else if (this.currentTheme === ThemeMode.LIGHT) {
        appCtx.setColorMode(ConfigurationConstant.ColorMode.COLOR_MODE_LIGHT)
      } else {
        appCtx.setColorMode(ConfigurationConstant.ColorMode.COLOR_MODE_NOT_SET)
      }
    } catch (err) {
      Logger.warn('ThemePref', `setColorMode failed: ${JSON.stringify(err)}`)
    }
  }

  isDarkMode(context: common.Context): boolean {
    if (this.currentTheme === ThemeMode.DARK) {
      return true
    }
    if (this.currentTheme === ThemeMode.LIGHT) {
      return false
    }
    try {
      return context.resourceManager.getConfigurationSync().colorMode === resourceManager.ColorMode.DARK
    } catch (_) {
      return false
    }
  }

  isReminderEnabled(): boolean {
    return this.reminderEnabled
  }

  setReminderEnabled(context: common.Context, enabled: boolean): void {
    this.reminderEnabled = enabled
    AppStorage.setOrCreate(AppConstants.REMINDER_ENABLED_KEY, enabled)
    try {
      if (!this.pref) {
        this.pref = preferences.getPreferencesSync(context, { name: PREF_STORE_NAME })
      }
      this.pref.putSync(AppConstants.REMINDER_ENABLED_KEY, enabled)
      this.pref.flushSync()
    } catch (err) {
      Logger.error('ThemePref', `save reminderEnabled failed: ${JSON.stringify(err)}`)
    }
  }

  getReminderLeadMinutes(): number {
    return this.reminderLeadMinutes
  }

  setReminderLeadMinutes(context: common.Context, minutes: number): void {
    this.reminderLeadMinutes = minutes
    AppStorage.setOrCreate(AppConstants.REMINDER_LEAD_MINUTES_KEY, minutes)
    try {
      if (!this.pref) {
        this.pref = preferences.getPreferencesSync(context, { name: PREF_STORE_NAME })
      }
      this.pref.putSync(AppConstants.REMINDER_LEAD_MINUTES_KEY, minutes)
      this.pref.flushSync()
    } catch (err) {
      Logger.error('ThemePref', `save reminderLeadMinutes failed: ${JSON.stringify(err)}`)
    }
  }
}
