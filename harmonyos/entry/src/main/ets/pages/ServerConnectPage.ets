import { common } from '@kit.AbilityKit'
import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { ServerProfileStore } from '../database/ServerProfileStore'
import { AppConstants } from '../model/AppConstants'
import { ServerProbeResult, ServerProfile } from '../model/LocalModels'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { AppStateStore } from '../services/AppStateStore'
import { HapticUtil } from '../utils/HapticUtil'

@Component
export struct ServerConnectPage {
  @Prop allowBackToMain: boolean = false
  onBackToMain: () => void = () => {}

  @StorageLink(AppConstants.TOP_AVOID_HEIGHT) topAvoidHeight: number = 0
  @StorageLink(AppConstants.BOTTOM_AVOID_HEIGHT) bottomAvoidHeight: number = 0

  @State private serverUrlInput: string = ''
  @State private aliasInput: string = ''
  @State private probing: boolean = false
  @State private probeResult?: ServerProbeResult = undefined
  @State private savedProfiles: ServerProfile[] = []

  aboutToAppear(): void {
    this.savedProfiles = ServerProfileStore.getInstance().getAllProfiles()
    const active = ServerProfileStore.getInstance().getActiveProfile()
    if (active && this.serverUrlInput.length === 0) {
      this.serverUrlInput = active.baseUrl
      this.aliasInput = active.alias
    }
  }

  private async runProbe(allowPublicHttpFallback: boolean): Promise<void> {
    if (!this.serverUrlInput.trim()) {
      return
    }
    this.probing = true
    this.probeResult = undefined
    const res = await FlyTodoApiClient.getInstance().probeServer(this.serverUrlInput, allowPublicHttpFallback)
    this.probeResult = res
    this.probing = false
    if (res.ok && res.info) {
      HapticUtil.click()
      if (res.info.initialized) {
        const alias = this.aliasInput.trim() || res.normalizedUrl.replace(/^https?:\/\//, '')
        const allowHttp = res.normalizedUrl.startsWith('http://')
        const profile = ServerProfileStore.getInstance().upsertServerConnection(
          res.normalizedUrl,
          alias,
          allowHttp,
          res.info
        )
        await AppStateStore.getInstance().onServerConnected(profile, res.info)
      }
    } else {
      HapticUtil.sharp()
    }
  }

  private openSetupInBrowser(baseUrl: string): void {
    try {
      const ctx = this.getUIContext().getHostContext() as common.UIAbilityContext
      void ctx.startAbility({
        action: 'ohos.want.action.viewData',
        entities: ['entity.system.browsable'],
        uri: `${baseUrl}/setup`
      })
    } catch (_) {
      AppStateStore.getInstance().showToast(`请在浏览器打开 ${baseUrl}/setup`)
    }
  }

  private async selectExistingProfile(profile: ServerProfile): Promise<void> {
    HapticUtil.click()
    await AppStateStore.getInstance().switchProfile(profile.profileId)
    if (this.allowBackToMain) {
      this.onBackToMain()
    }
  }

  private async removeSavedProfile(profileId: string): Promise<void> {
    await ServerProfileStore.getInstance().removeProfile(profileId)
    this.savedProfiles = ServerProfileStore.getInstance().getAllProfiles()
  }

  build() {
    Scroll() {
      Column({ space: 18 }) {
        if (this.allowBackToMain) {
          Row() {
            Button({ type: ButtonType.Circle }) {
              SymbolGlyph($r('sys.symbol.chevron_left'))
                .fontSize(20)
                .fontColor([$r('app.color.color_text_primary')])
            }
            .width(40)
            .height(40)
            .backgroundColor($r('app.color.color_bg'))
            .onClick(() => {
              this.onBackToMain()
            })
            Blank()
          }
          .width('100%')
        }

        // Brand Header
        Column({ space: 10 }) {
          Image($r('app.media.app_icon'))
            .width(72)
            .height(72)
            .borderRadius(18)
          Text('连接 FlyTodo 服务器')
            .fontSize(24)
            .fontWeight(FontWeight.Bold)
            .fontColor($r('app.color.color_text_primary'))
          Text('面向个人与小团队的私有化 AI 事件簿与待办工作台')
            .fontSize(13.5)
            .fontColor($r('app.color.color_text_secondary'))
            .textAlign(TextAlign.Center)
        }
        .width('100%')
        .alignItems(HorizontalAlign.Center)
        .padding({ top: this.allowBackToMain ? 4 : 24, bottom: 4 })

        // Server Connect Form Card
        Column({ space: 12 }) {
          Text('服务器地址')
            .fontSize(13.5)
            .fontWeight(600)
            .fontColor($r('app.color.color_text_primary'))
            .width('100%')

          TextInput({
            placeholder: '例如 192.168.1.100:8080 或 todo.example.com',
            text: this.serverUrlInput
          })
            .height(46)
            .borderRadius(12)
            .backgroundColor($r('app.color.bg_subtle'))
            .fontColor($r('app.color.color_text_primary'))
            .placeholderColor($r('app.color.color_text_tertiary'))
            .type(InputType.Normal)
            .onChange((v: string): void => {
              this.serverUrlInput = v
            })
            .onSubmit(() => {
              void this.runProbe(false)
            })

          Text('自动识别局域网 HTTP 与公网 HTTPS，并自动规范化尾部路径')
            .fontSize(12)
            .fontColor($r('app.color.color_text_tertiary'))
            .width('100%')

          TextInput({
            placeholder: '服务器备注名（可选，如：家庭 NAS）',
            text: this.aliasInput
          })
            .height(44)
            .borderRadius(12)
            .backgroundColor($r('app.color.bg_subtle'))
            .fontColor($r('app.color.color_text_primary'))
            .placeholderColor($r('app.color.color_text_tertiary'))
            .onChange((v: string): void => {
              this.aliasInput = v
            })

          FlyGlassActionButton({
            text: this.probing ? '正在探测服务…' : '探测并连接',
            buttonType: FlyGlassActionButtonType.Primary,
            buttonEnabled: !this.probing && this.serverUrlInput.trim().length > 0,
            clickAction: () => {
              void this.runProbe(false)
            }
          })

          // Probe Result Feedback
          if (this.probeResult) {
            if (this.probeResult.ok && this.probeResult.info && !this.probeResult.info.initialized) {
              Column({ space: 8 }) {
                Text(`已连通 FlyTodo v${this.probeResult.info.version}（${this.probeResult.latencyMs}ms）`)
                  .fontSize(13.5)
                  .fontWeight(600)
                  .fontColor($r('app.color.color_warning'))
                  .width('100%')
                Text(`该服务尚未完成首次初始化，请先在浏览器打开 ${this.probeResult.normalizedUrl}/setup 创建首个管理员账号。`)
                  .fontSize(13)
                  .lineHeight(20)
                  .fontColor($r('app.color.color_text_secondary'))
                  .width('100%')
                Button('在浏览器打开 /setup')
                  .height(36)
                  .fontSize(13)
                  .backgroundColor($r('app.color.color_brand'))
                  .fontColor($r('app.color.color_text_on_brand'))
                  .borderRadius(10)
                  .onClick(() => {
                    this.openSetupInBrowser(this.probeResult!.normalizedUrl)
                  })
              }
              .width('100%')
              .padding(12)
              .borderRadius(14)
              .backgroundColor($r('app.color.color_warning_container'))
            } else if (!this.probeResult.ok) {
              Column({ space: 8 }) {
                Text(this.probeResult.errorMessage)
                  .fontSize(13)
                  .lineHeight(19)
                  .fontColor($r('app.color.color_error'))
                  .width('100%')
                if (this.probeResult.needsHttpConfirm) {
                  Button('确认尝试 HTTP 明文连接')
                    .height(36)
                    .fontSize(13)
                    .backgroundColor($r('app.color.color_warning'))
                    .fontColor('#FFFFFF')
                    .borderRadius(10)
                    .onClick(() => {
                      void this.runProbe(true)
                    })
                }
              }
              .width('100%')
              .padding(12)
              .borderRadius(14)
              .backgroundColor($r('app.color.color_error_container'))
            }
          }
        }
        .width('100%')
        .padding(18)
        .borderRadius(20)
        .backgroundColor($r('app.color.color_bg'))

        // Saved Server Profiles
        if (this.savedProfiles.length > 0) {
          Column({ space: 10 }) {
            Text('已保存的服务器与账号')
              .fontSize(14)
              .fontWeight(600)
              .fontColor($r('app.color.color_text_secondary'))
              .width('100%')
              .padding({ left: 4 })

            ForEach(this.savedProfiles, (prof: ServerProfile) => {
              Row({ space: 12 }) {
                Column({ space: 3 }) {
                  Row({ space: 6 }) {
                    Text(prof.alias || prof.baseUrl)
                      .fontSize(15)
                      .fontWeight(600)
                      .fontColor($r('app.color.color_text_primary'))
                    if (prof.isActive) {
                      Text('当前')
                        .fontSize(10.5)
                        .fontColor($r('app.color.color_on_brand_container'))
                        .padding({ left: 6, right: 6, top: 2, bottom: 2 })
                        .borderRadius(999)
                        .backgroundColor($r('app.color.color_brand_container'))
                    }
                  }
                  Text(`${prof.displayName || prof.username || '未登录'} · ${prof.baseUrl}`)
                    .fontSize(12)
                    .fontColor($r('app.color.color_text_tertiary'))
                    .maxLines(1)
                    .textOverflow({ overflow: TextOverflow.Ellipsis })
                }
                .alignItems(HorizontalAlign.Start)
                .layoutWeight(1)

                Button({ type: ButtonType.Circle }) {
                  SymbolGlyph($r('sys.symbol.trash'))
                    .fontSize(15)
                    .fontColor([$r('app.color.color_text_tertiary')])
                }
                .width(34)
                .height(34)
                .backgroundColor(Color.Transparent)
                .onClick(() => {
                  void this.removeSavedProfile(prof.profileId)
                })
              }
              .width('100%')
              .padding(14)
              .borderRadius(18)
              .backgroundColor($r('app.color.color_bg'))
              .onClick(() => {
                void this.selectExistingProfile(prof)
              })
            }, (prof: ServerProfile) => `${prof.profileId}_${prof.isActive}_${prof.updatedAt}`)
          }
          .width('100%')
        }
      }
      .width('100%')
      .padding({
        top: this.topAvoidHeight + 12,
        bottom: this.bottomAvoidHeight + 32,
        left: 16,
        right: 16
      })
    }
    .scrollBar(BarState.Off)
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.color_page_bg'))
  }
}
