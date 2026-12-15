import { common } from '@kit.AbilityKit'
import { HdsButtonMaterialLevel, HdsButtonMaterialType, HdsMiniBarButton } from 'hds_button'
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
    Stack({ alignContent: Alignment.Top }) {
      // Ambient deep-blue / indigo top glow layers
      Column()
        .width('100%')
        .height(340)
        .linearGradient({
          direction: GradientDirection.Bottom,
          colors: [
            ['#2A0A59F7', 0.0],
            ['#1438BDF8', 0.45],
            ['#00000000', 1.0]
          ]
        })
        .hitTestBehavior(HitTestMode.None)

      Row()
        .width(280)
        .height(280)
        .margin({ top: -48 })
        .radialGradient({
          center: [140, 140],
          radius: 140,
          colors: [
            ['#263B82F6', 0.0],
            ['#106366F1', 0.55],
            ['#00000000', 1.0]
          ]
        })
        .hitTestBehavior(HitTestMode.None)

      Scroll() {
        Column({ space: 18 }) {
          if (this.allowBackToMain) {
            Row() {
              HdsMiniBarButton({
                barWidth: 40,
                barHeight: 40,
                contentPadding: 2,
                iconResource: $r('sys.symbol.chevron_left'),
                iconSize: 20,
                iconColor: [$r('app.color.color_text_primary')],
                materialType: HdsButtonMaterialType.IMMERSIVE,
                materialLevel: HdsButtonMaterialLevel.ADAPTIVE,
                fallbackBackgroundColor: $r('app.color.color_bg'),
                fallbackBorderColor: $r('app.color.color_outline'),
                fallbackShadowColor: $r('app.color.luminous_chip_shadow'),
                fallbackShadowRadius: 8,
                fallbackShadowOffsetY: 2,
                onButtonClick: () => {
                  HapticUtil.soft()
                  this.onBackToMain()
                }
              })
              Blank()
            }
            .width('100%')
            .alignItems(VerticalAlign.Center)
          }

          // Brand Header
          Column({ space: 12 }) {
            Stack({ alignContent: Alignment.Center }) {
              Row()
                .width(82)
                .height(82)
                .borderRadius(24)
                .backgroundColor($r('app.color.color_brand_container'))
                .border({ width: 1, color: $r('app.color.accent_blue_border') })
                .shadow({
                  radius: 26,
                  color: '#380A59F7',
                  offsetX: 0,
                  offsetY: 8
                })

              Image($r('app.media.app_icon'))
                .width(68)
                .height(68)
                .borderRadius(18)
                .shadow({
                  radius: 14,
                  color: '#33000000',
                  offsetX: 0,
                  offsetY: 4
                })
            }

            Column({ space: 6 }) {
              Text('连接 FlyTodo 服务器')
                .fontSize(24)
                .fontWeight(FontWeight.Bold)
                .fontColor($r('app.color.color_text_primary'))
              Text('私有化 AI 事件簿与待办工作台')
                .fontSize(13.5)
                .fontColor($r('app.color.color_text_secondary'))
                .textAlign(TextAlign.Center)
            }
            .alignItems(HorizontalAlign.Center)
          }
          .width('100%')
          .alignItems(HorizontalAlign.Center)
          .padding({ top: this.allowBackToMain ? 4 : 26, bottom: 4 })

          // Server Connect Form Card
          Column({ space: 14 }) {
            Column({ space: 8 }) {
              Text('服务器地址')
                .fontSize(13)
                .fontWeight(FontWeight.Medium)
                .fontColor($r('app.color.color_text_secondary'))
                .width('100%')

              Row({ space: 10 }) {
                SymbolGlyph($r('sys.symbol.link'))
                  .fontSize(17)
                  .fontColor([$r('app.color.color_brand')])

                TextInput({
                  placeholder: '例如 192.168.1.100:8080 或 todo.example.com',
                  text: this.serverUrlInput
                })
                  .layoutWeight(1)
                  .height('100%')
                  .padding({ left: 0, right: 0 })
                  .backgroundColor(Color.Transparent)
                  .fontSize(14.5)
                  .fontColor($r('app.color.color_text_primary'))
                  .placeholderColor($r('app.color.color_text_tertiary'))
                  .type(InputType.Normal)
                  .onChange((v: string): void => {
                    this.serverUrlInput = v
                  })
                  .onSubmit(() => {
                    void this.runProbe(false)
                  })
              }
              .width('100%')
              .height(48)
              .padding({ left: 14, right: 12 })
              .borderRadius(14)
              .backgroundColor($r('app.color.bg_subtle'))
              .border({ width: 1, color: $r('app.color.color_outline') })
              .alignItems(VerticalAlign.Center)

              Text('自动识别局域网 HTTP 与公网 HTTPS，并规范化服务路径')
                .fontSize(11.5)
                .fontColor($r('app.color.color_text_tertiary'))
                .width('100%')
            }
            .width('100%')

            Column({ space: 8 }) {
              Text('环境备注名（可选）')
                .fontSize(13)
                .fontWeight(FontWeight.Medium)
                .fontColor($r('app.color.color_text_secondary'))
                .width('100%')

              Row({ space: 10 }) {
                SymbolGlyph($r('sys.symbol.label'))
                  .fontSize(17)
                  .fontColor([$r('app.color.color_icon_secondary')])

                TextInput({
                  placeholder: '如：家庭 NAS / 研发内网',
                  text: this.aliasInput
                })
                  .layoutWeight(1)
                  .height('100%')
                  .padding({ left: 0, right: 0 })
                  .backgroundColor(Color.Transparent)
                  .fontSize(14.5)
                  .fontColor($r('app.color.color_text_primary'))
                  .placeholderColor($r('app.color.color_text_tertiary'))
                  .onChange((v: string): void => {
                    this.aliasInput = v
                  })
                  .onSubmit(() => {
                    void this.runProbe(false)
                  })
              }
              .width('100%')
              .height(48)
              .padding({ left: 14, right: 12 })
              .borderRadius(14)
              .backgroundColor($r('app.color.bg_subtle'))
              .border({ width: 1, color: $r('app.color.color_outline') })
              .alignItems(VerticalAlign.Center)
            }
            .width('100%')

            FlyGlassActionButton({
              text: this.probing ? '正在探测服务…' : '探测并连接',
              buttonType: FlyGlassActionButtonType.Primary,
              heightValue: 46,
              borderRadiusValue: 16,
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
                    .borderRadius(12)
                    .onClick(() => {
                      this.openSetupInBrowser(this.probeResult!.normalizedUrl)
                    })
                }
                .width('100%')
                .padding(12)
                .borderRadius(14)
                .backgroundColor($r('app.color.color_warning_container'))
                .border({ width: 1, color: $r('app.color.color_outline') })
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
                      .borderRadius(12)
                      .onClick(() => {
                        void this.runProbe(true)
                      })
                  }
                }
                .width('100%')
                .padding(12)
                .borderRadius(14)
                .backgroundColor($r('app.color.color_error_container'))
                .border({ width: 1, color: $r('app.color.color_outline') })
              }
            }
          }
          .width('100%')
          .padding(20)
          .borderRadius(24)
          .backgroundBlurStyle(BlurStyle.COMPONENT_THICK)
          .backgroundColor($r('app.color.color_bg'))
          .border({ width: 1, color: $r('app.color.color_outline') })
          .shadow({
            radius: 22,
            color: $r('app.color.luminous_chip_shadow'),
            offsetX: 0,
            offsetY: 8
          })

          // Saved Server Profiles
          if (this.savedProfiles.length > 0) {
            Column({ space: 10 }) {
              Text('已保存的服务器与账号')
                .fontSize(13.5)
                .fontWeight(600)
                .fontColor($r('app.color.color_text_secondary'))
                .width('100%')
                .padding({ left: 4 })

              ForEach(this.savedProfiles, (prof: ServerProfile) => {
                Row({ space: 12 }) {
                  Stack({ alignContent: Alignment.Center }) {
                    Row()
                      .width(40)
                      .height(40)
                      .borderRadius(12)
                      .backgroundColor(prof.isActive
                        ? $r('app.color.color_brand_container')
                        : $r('app.color.bg_subtle'))
                      .border({
                        width: 1,
                        color: prof.isActive ? $r('app.color.accent_blue_border') : $r('app.color.color_outline')
                      })
                    SymbolGlyph($r('sys.symbol.externaldrive_fill'))
                      .fontSize(18)
                      .fontColor([prof.isActive
                        ? $r('app.color.color_brand')
                        : $r('app.color.color_icon_secondary')])
                  }

                  Column({ space: 4 }) {
                    Row({ space: 6 }) {
                      Text(prof.alias || prof.baseUrl)
                        .fontSize(15)
                        .fontWeight(600)
                        .fontColor($r('app.color.color_text_primary'))
                        .maxLines(1)
                        .textOverflow({ overflow: TextOverflow.Ellipsis })
                        .constraintSize({ maxWidth: 160 })

                      if (prof.isActive) {
                        Text('当前')
                          .fontSize(10.5)
                          .fontWeight(FontWeight.Medium)
                          .fontColor($r('app.color.color_on_brand_container'))
                          .padding({ left: 7, right: 7, top: 2, bottom: 2 })
                          .borderRadius(999)
                          .backgroundColor($r('app.color.color_brand_container'))
                      }

                      if (prof.username) {
                        Text('已登录')
                          .fontSize(10.5)
                          .fontWeight(FontWeight.Medium)
                          .fontColor($r('app.color.color_success'))
                          .padding({ left: 7, right: 7, top: 2, bottom: 2 })
                          .borderRadius(999)
                          .backgroundColor($r('app.color.color_success_container'))
                      }
                    }
                    .alignItems(VerticalAlign.Center)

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
                .border({
                  width: 1,
                  color: prof.isActive ? $r('app.color.accent_blue_border') : $r('app.color.color_outline')
                })
                .shadow({
                  radius: 10,
                  color: $r('app.color.luminous_chip_shadow'),
                  offsetX: 0,
                  offsetY: 3
                })
                .clickEffect({ scale: 0.98, level: ClickEffectLevel.LIGHT })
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
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.color_page_bg'))
  }
}
