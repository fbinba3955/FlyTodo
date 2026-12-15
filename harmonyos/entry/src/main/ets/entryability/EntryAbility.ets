import { AbilityConstant, Configuration, UIAbility, Want } from '@kit.AbilityKit'
import { window } from '@kit.ArkUI'
import { ThemePreferenceStore } from '../designsystem/ThemePreferenceStore'
import { AppConstants } from '../model/AppConstants'
import { AppStateStore } from '../services/AppStateStore'
import { Logger } from '../utils/Logger'
import { SystemBarStyleUtil } from '../utils/SystemBarStyleUtil'

export default class EntryAbility extends UIAbility {
  private mainWindow: window.Window | undefined = undefined

  onCreate(want: Want, _launchParam: AbilityConstant.LaunchParam): void {
    Logger.info('EntryAbility', 'onCreate')
    ThemePreferenceStore.getInstance().init(this.context)
    ThemePreferenceStore.getInstance().applyColorMode(this.context)
    this.extractDeepLink(want)
    void AppStateStore.getInstance().bootstrap(this.context)
  }

  onNewWant(want: Want, _launchParam: AbilityConstant.LaunchParam): void {
    Logger.info('EntryAbility', 'onNewWant')
    this.extractDeepLink(want)
  }

  private extractDeepLink(want: Want): void {
    if (want.uri && want.uri.startsWith('flytodo://')) {
      AppStorage.setOrCreate(AppConstants.PENDING_DEEP_LINK_KEY, want.uri)
      return
    }
    if (want.parameters) {
      const routeVal = want.parameters['route']
      if (typeof routeVal === 'string' && routeVal.startsWith('flytodo://')) {
        AppStorage.setOrCreate(AppConstants.PENDING_DEEP_LINK_KEY, routeVal)
      }
    }
  }

  onWindowStageCreate(windowStage: window.WindowStage): void {
    Logger.info('EntryAbility', 'onWindowStageCreate')
    try {
      const win = windowStage.getMainWindowSync()
      this.mainWindow = win
      void win.setWindowLayoutFullScreen(true)
      SystemBarStyleUtil.applyMainWindowSystemBarStyle(win, this.context)

      const updateAvoidAreas = (): void => {
        try {
          const uiCtx = win.getUIContext()
          const sysArea = win.getWindowAvoidArea(window.AvoidAreaType.TYPE_SYSTEM)
          const navArea = win.getWindowAvoidArea(window.AvoidAreaType.TYPE_NAVIGATION_INDICATOR)
          const topVp = uiCtx.px2vp(sysArea.topRect.height)
          const bottomVp = Math.max(uiCtx.px2vp(navArea.bottomRect.height), uiCtx.px2vp(sysArea.bottomRect.height))
          AppStorage.setOrCreate(AppConstants.TOP_AVOID_HEIGHT, topVp)
          AppStorage.setOrCreate(AppConstants.BOTTOM_AVOID_HEIGHT, bottomVp)
        } catch (_) {
        }
      }

      win.on('avoidAreaChange', (): void => {
        updateAvoidAreas()
      })

      windowStage.loadContent('pages/Index', (err): void => {
        if (err && err.code) {
          Logger.error('EntryAbility', `loadContent failed: ${JSON.stringify(err)}`)
          return
        }
        updateAvoidAreas()
        SystemBarStyleUtil.applyMainWindowSystemBarStyle(win, this.context)
      })
    } catch (err) {
      Logger.error('EntryAbility', `windowStage init error: ${JSON.stringify(err)}`)
    }
  }

  onConfigurationUpdate(_newConfig: Configuration): void {
    SystemBarStyleUtil.applyMainWindowSystemBarStyle(this.mainWindow, this.context)
  }

  onForeground(): void {
    Logger.info('EntryAbility', 'onForeground')
    SystemBarStyleUtil.applyMainWindowSystemBarStyle(this.mainWindow, this.context)
    AppStateStore.getInstance().onAppForeground()
  }

  onBackground(): void {
    Logger.info('EntryAbility', 'onBackground')
    AppStateStore.getInstance().onAppBackground()
  }

  onWindowStageDestroy(): void {
    this.mainWindow = undefined
  }
}
