import { common } from '@kit.AbilityKit'
import { window } from '@kit.ArkUI'
import { ThemePreferenceStore } from '../designsystem/ThemePreferenceStore'
import { Logger } from './Logger'

export class SystemBarStyleUtil {
  static applyMainWindowSystemBarStyle(
    win: window.Window | undefined,
    context: common.Context
  ): void {
    if (!win) {
      return
    }
    const isDark = ThemePreferenceStore.getInstance().isDarkMode(context)
    const properties: window.SystemBarProperties = {
      statusBarColor: '#00000000',
      navigationBarColor: '#00000000',
      isStatusBarLightIcon: isDark,
      isNavigationBarLightIcon: isDark,
      statusBarContentColor: isDark ? '#FFFFFFFF' : '#FF000000',
      navigationBarContentColor: isDark ? '#FFFFFFFF' : '#FF000000'
    }
    try {
      void win.setWindowSystemBarProperties(properties).catch((err: Error): void => {
        Logger.warn('SystemBar', `setWindowSystemBarProperties failed: ${JSON.stringify(err)}`)
      })
    } catch (err) {
      Logger.warn('SystemBar', `setWindowSystemBarProperties sync error: ${JSON.stringify(err)}`)
    }
  }
}
