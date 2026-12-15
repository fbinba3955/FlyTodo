import { AbilityConstant, UIAbility, Want } from '@kit.AbilityKit'
import { window } from '@kit.ArkUI'
import { systemShare } from '@kit.ShareKit'
import { AssetTokenStore } from '../database/AssetTokenStore'
import { FlyTodoRdbStore } from '../database/FlyTodoRdbStore'
import { ServerProfileStore } from '../database/ServerProfileStore'
import { ThemePreferenceStore } from '../designsystem/ThemePreferenceStore'
import { SandboxFileManager } from '../media/SandboxFileManager'
import { AppConstants } from '../model/AppConstants'
import { DraftAttachment, SharedIncomingPayload } from '../model/LocalModels'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { Logger } from '../utils/Logger'

export default class ShareReceiveAbility extends UIAbility {
  private initReady: boolean = false

  onCreate(want: Want, _launchParam: AbilityConstant.LaunchParam): void {
    Logger.info('ShareReceiveAbility', 'onCreate')
    void this.prepareAndParse(want)
  }

  onNewWant(want: Want, _launchParam: AbilityConstant.LaunchParam): void {
    Logger.info('ShareReceiveAbility', 'onNewWant')
    void this.prepareAndParse(want)
  }

  private async ensureLightweightInit(): Promise<void> {
    if (this.initReady) {
      return
    }
    this.initReady = true
    ThemePreferenceStore.getInstance().init(this.context)
    ThemePreferenceStore.getInstance().applyColorMode(this.context)
    AssetTokenStore.getInstance().init(this.context)
    ServerProfileStore.getInstance().init(this.context)
    SandboxFileManager.init(this.context)
    await FlyTodoRdbStore.getInstance().init(this.context)

    const prof = ServerProfileStore.getInstance().getActiveProfile()
    if (prof) {
      const tok = await AssetTokenStore.getInstance().loadToken(prof.tokenRefKey)
      FlyTodoApiClient.getInstance().configure(prof.baseUrl, tok)
    }
  }

  private classifyMediaType(utd: string, uri: string): string {
    const u = (utd || '').toLowerCase()
    const path = (uri || '').toLowerCase()
    if (u.indexOf('image') >= 0 || path.endsWith('.jpg') || path.endsWith('.jpeg') ||
      path.endsWith('.png') || path.endsWith('.webp') || path.endsWith('.gif')) {
      return 'image'
    }
    if (u.indexOf('audio') >= 0 || path.endsWith('.m4a') || path.endsWith('.mp3') ||
      path.endsWith('.wav') || path.endsWith('.aac') || path.endsWith('.ogg') ||
      path.endsWith('.opus') || path.endsWith('.flac') || path.endsWith('.amr')) {
      return 'audio'
    }
    return 'text'
  }

  /**
   * Parses shared data via systemShare.getSharedData(want) and immediately copies
   * all shared file URIs into private app sandbox files/drafts/{draftId}/ so
   * background uploads never suffer temporary permission expiration.
   */
  private async prepareAndParse(want: Want): Promise<void> {
    await this.ensureLightweightInit()

    const draftId = DateTimeUtil.generateUuid()
    const attachments: DraftAttachment[] = []
    const textParts: string[] = []
    let truncatedHint = ''
    let imgCount = 0
    let audCount = 0

    const prof = ServerProfileStore.getInstance().getActiveProfile()
    const caps = ServerProfileStore.getInstance().parseCapabilities(prof)
    const maxImages = caps?.max_images_per_event || AppConstants.DEFAULT_MAX_IMAGES

    try {
      const sharedData = await systemShare.getSharedData(want)
      const records = sharedData.getRecords()
      for (let i = 0; i < records.length; i++) {
        const rec = records[i]
        if (rec.uri && rec.uri.length > 0) {
          const kind = this.classifyMediaType(rec.utd, rec.uri)
          if (kind === 'image') {
            if (imgCount >= maxImages) {
              truncatedHint = `单条事件最多支持 ${maxImages} 张图片，已自动截取前 ${maxImages} 张`
              continue
            }
            const copied = SandboxFileManager.copyUriToDraftSandbox(rec.uri, draftId, 'image', attachments.length, rec.title)
            if (copied) {
              attachments.push(copied)
              imgCount += 1
            }
          } else if (kind === 'audio') {
            if (audCount >= AppConstants.DEFAULT_MAX_AUDIOS) {
              truncatedHint = `单条事件最多支持 ${AppConstants.DEFAULT_MAX_AUDIOS} 段语音，已自动截取`
              continue
            }
            const copied = SandboxFileManager.copyUriToDraftSandbox(rec.uri, draftId, 'audio', attachments.length, rec.title)
            if (copied) {
              attachments.push(copied)
              audCount += 1
            }
          }
        }
        if (rec.content && rec.content.trim().length > 0) {
          if (rec.title && rec.title.trim().length > 0 && rec.title.trim() !== rec.content.trim()) {
            textParts.push(`${rec.title.trim()}\n${rec.content.trim()}`)
          } else {
            textParts.push(rec.content.trim())
          }
        }
      }
    } catch (err) {
      Logger.warn('ShareReceiveAbility', `systemShare.getSharedData failed: ${JSON.stringify(err)}`)
    }

    const payload: SharedIncomingPayload = {
      draftId: draftId,
      text: textParts.join('\n\n'),
      attachments: attachments,
      truncatedHint: truncatedHint
    }
    AppStorage.setOrCreate(AppConstants.SHARE_INCOMING_KEY, JSON.stringify(payload))
  }

  onWindowStageCreate(windowStage: window.WindowStage): void {
    try {
      const win = windowStage.getMainWindowSync()
      void win.setWindowLayoutFullScreen(true)
      windowStage.loadContent('pages/ShareReceivePage', (err): void => {
        if (err && err.code) {
          Logger.error('ShareReceiveAbility', `loadContent failed: ${JSON.stringify(err)}`)
          return
        }
        try {
          win.setWindowBackgroundColor('#00000000')
          const uiCtx = win.getUIContext()
          const navArea = win.getWindowAvoidArea(window.AvoidAreaType.TYPE_NAVIGATION_INDICATOR)
          AppStorage.setOrCreate(AppConstants.BOTTOM_AVOID_HEIGHT, uiCtx.px2vp(navArea.bottomRect.height))
        } catch (_) {
        }
      })
    } catch (err) {
      Logger.error('ShareReceiveAbility', `onWindowStageCreate failed: ${JSON.stringify(err)}`)
    }
  }
}
