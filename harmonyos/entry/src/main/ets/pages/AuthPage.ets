import { SegmentButtonV2Items } from '@kit.ArkUI'
import deviceInfo from '@ohos.deviceInfo'
import { ServerProfileStore } from '../database/ServerProfileStore'
import { FlyButton } from '../designsystem/FlyButton'
import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { FlySegmentedSelector, FlySegmentedSelectorParams } from '../designsystem/FlySegmentedSelector'
import { AppConstants } from '../model/AppConstants'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { AppStateStore } from '../services/AppStateStore'
import { HapticUtil } from '../utils/HapticUtil'

@ComponentV2
export struct AuthPage {
  @Local private modeIndex: number = 0 // 0=login, 1=register
  @Local private username: string = ''
  @Local private displayName: string = ''
  @Local private password: string = ''
  @Local private inviteCode: string = ''
  @Local private submitting: boolean = false
  @Local private errorMsg: string = ''

  private readonly appState: AppStateStore = AppStateStore.getInstance()

  aboutToAppear(): void {
    const profile = this.appState.activeProfile
    if (profile && profile.username) {
      this.username = profile.username
    }
  }

  private getRegistrationMode(): string {
    return this.appState.systemInfo?.registration_mode || 'admin_only'
  }

  private canRegister(): boolean {
    const mode = this.getRegistrationMode()
    return mode === 'open' || mode === 'invite_only'
  }

  private isRegisterMode(): boolean {
    return this.canRegister() && this.modeIndex === 1
  }

  private getDeviceName(): string {
    return deviceInfo.marketName || deviceInfo.productModel || 'HarmonyOS 设备'
  }

  private buildSegmentParams(): FlySegmentedSelectorParams {
    const p = new FlySegmentedSelectorParams()
    p.items = new SegmentButtonV2Items([
      { text: '账号登录' },
      { text: this.getRegistrationMode() === 'invite_only' ? '邀请码注册' : '新用户注册' }
    ])
    p.selectedIndex = this.modeIndex
    p.width = '100%'
    p.onSelect = (idx: number): void => {
      this.modeIndex = idx
      this.errorMsg = ''
    }
    return p
  }

  private async submit(): Promise<void> {
    const profile = this.appState.activeProfile
    if (!profile) {
      this.appState.appStage = 'server_connect'
      return
    }
    if (!this.username.trim() || !this.password) {
      this.errorMsg = '请填写用户名和密码'
      return
    }
    this.submitting = true
    this.errorMsg = ''

    try {
      const api = FlyTodoApiClient.getInstance()
      api.configure(profile.baseUrl, '')

      if (!this.isRegisterMode()) {
        const resp = await api.login({
          username: this.username.trim(),
          password: this.password,
          device_type: 'harmonyos',
          device_name: this.getDeviceName()
        })
        const updated = await ServerProfileStore.getInstance().saveAuthSession(
          profile.profileId,
          resp.token,
          resp.user,
          this.appState.systemInfo
        )
        if (updated) {
          HapticUtil.click()
          await this.appState.onAuthSucceeded(updated)
        }
      } else {
        if (!this.displayName.trim()) {
          this.errorMsg = '请填写显示昵称'
          this.submitting = false
          return
        }
        if (this.getRegistrationMode() === 'invite_only' && !this.inviteCode.trim()) {
          this.errorMsg = '请输入有效邀请码'
          this.submitting = false
          return
        }
        const resp = await api.register({
          username: this.username.trim(),
          display_name: this.displayName.trim(),
          password: this.password,
          invite_code: this.inviteCode.trim(),
          timezone: 'Asia/Shanghai',
          device_type: 'harmonyos',
          device_name: this.getDeviceName()
        })
        const updated = await ServerProfileStore.getInstance().saveAuthSession(
          profile.profileId,
          resp.token,
          resp.user,
          this.appState.systemInfo
        )
        if (updated) {
          HapticUtil.click()
          await this.appState.onAuthSucceeded(updated)
        }
      }
    } catch (err) {
      HapticUtil.sharp()
      this.errorMsg = (err as Error).message || '认证失败，请重试'
    } finally {
      this.submitting = false
    }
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
          // Brand Header
          Column({ space: 12 }) {
            Stack({ alignContent: Alignment.Center }) {
              Row()
                .width(80)
                .height(80)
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
                .width(66)
                .height(66)
                .borderRadius(18)
                .shadow({
                  radius: 14,
                  color: '#33000000',
                  offsetX: 0,
                  offsetY: 4
                })
            }

            Column({ space: 6 }) {
              Text(this.isRegisterMode() ? '注册 FlyTodo 账号' : '登录 FlyTodo')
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
          .padding({ top: 28, bottom: 4 })

          if (this.appState.sessionExpiredNotice.length > 0) {
            Text(this.appState.sessionExpiredNotice)
              .fontSize(13)
              .lineHeight(19)
              .fontColor($r('app.color.color_warning'))
              .width('100%')
              .padding(12)
              .borderRadius(14)
              .backgroundColor($r('app.color.color_warning_container'))
              .border({ width: 1, color: $r('app.color.color_outline') })
          }

          // Auth Form Card
          Column({ space: 14 }) {
            if (this.canRegister()) {
              FlySegmentedSelector({ params: this.buildSegmentParams() })
            }

            Row({ space: 10 }) {
              SymbolGlyph($r('sys.symbol.person'))
                .fontSize(17)
                .fontColor([$r('app.color.color_icon_secondary')])
              TextInput({ placeholder: '用户名', text: this.username })
                .layoutWeight(1)
                .height('100%')
                .padding({ left: 0, right: 0 })
                .backgroundColor(Color.Transparent)
                .fontSize(14.5)
                .fontColor($r('app.color.color_text_primary'))
                .placeholderColor($r('app.color.color_text_tertiary'))
                .onChange((v: string): void => {
                  this.username = v
                })
            }
            .width('100%')
            .height(48)
            .padding({ left: 14, right: 12 })
            .borderRadius(14)
            .backgroundColor($r('app.color.bg_subtle'))
            .border({ width: 1, color: $r('app.color.color_outline') })
            .alignItems(VerticalAlign.Center)

            if (this.isRegisterMode()) {
              Row({ space: 10 }) {
                SymbolGlyph($r('sys.symbol.person_crop_circle_fill'))
                  .fontSize(17)
                  .fontColor([$r('app.color.color_icon_secondary')])
                TextInput({ placeholder: '显示昵称（如：张三）', text: this.displayName })
                  .layoutWeight(1)
                  .height('100%')
                  .padding({ left: 0, right: 0 })
                  .backgroundColor(Color.Transparent)
                  .fontSize(14.5)
                  .fontColor($r('app.color.color_text_primary'))
                  .placeholderColor($r('app.color.color_text_tertiary'))
                  .onChange((v: string): void => {
                    this.displayName = v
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

            Row({ space: 10 }) {
              SymbolGlyph($r('sys.symbol.lock'))
                .fontSize(17)
                .fontColor([$r('app.color.color_icon_secondary')])
              TextInput({ placeholder: '密码（至少 6 位）', text: this.password })
                .layoutWeight(1)
                .height('100%')
                .padding({ left: 0, right: 0 })
                .type(InputType.Password)
                .backgroundColor(Color.Transparent)
                .fontSize(14.5)
                .fontColor($r('app.color.color_text_primary'))
                .placeholderColor($r('app.color.color_text_tertiary'))
                .onChange((v: string): void => {
                  this.password = v
                })
                .onSubmit(() => {
                  void this.submit()
                })
            }
            .width('100%')
            .height(48)
            .padding({ left: 14, right: 12 })
            .borderRadius(14)
            .backgroundColor($r('app.color.bg_subtle'))
            .border({ width: 1, color: $r('app.color.color_outline') })
            .alignItems(VerticalAlign.Center)

            if (this.isRegisterMode() && this.getRegistrationMode() === 'invite_only') {
              Row({ space: 10 }) {
                SymbolGlyph($r('sys.symbol.key_horizontal'))
                  .fontSize(17)
                  .fontColor([$r('app.color.color_icon_secondary')])
                TextInput({ placeholder: '邀请码', text: this.inviteCode })
                  .layoutWeight(1)
                  .height('100%')
                  .padding({ left: 0, right: 0 })
                  .backgroundColor(Color.Transparent)
                  .fontSize(14.5)
                  .fontColor($r('app.color.color_text_primary'))
                  .placeholderColor($r('app.color.color_text_tertiary'))
                  .onChange((v: string): void => {
                    this.inviteCode = v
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

            if (this.errorMsg.length > 0) {
              Text(this.errorMsg)
                .fontSize(13)
                .fontColor($r('app.color.color_error'))
                .width('100%')
            }

            FlyGlassActionButton({
              text: this.submitting ? '正在提交…' : (!this.isRegisterMode() ? '登录（90 天长会话）' : '注册并登录'),
              buttonType: FlyGlassActionButtonType.Primary,
              heightValue: 46,
              borderRadiusValue: 16,
              buttonEnabled: !this.submitting && this.username.trim().length > 0 && this.password.length > 0,
              clickAction: () => {
                void this.submit()
              }
            })

            // Current Server Status Capsule below login button
            Row({ space: 10 }) {
              Circle({ width: 8, height: 8 })
                .fill($r('app.color.color_success'))

              Column({ space: 2 }) {
                Text(this.appState.activeProfile?.alias || '当前服务器')
                  .fontSize(12.5)
                  .fontWeight(FontWeight.Medium)
                  .fontColor($r('app.color.color_text_primary'))
                  .maxLines(1)
                  .textOverflow({ overflow: TextOverflow.Ellipsis })
                Text(this.appState.activeProfile?.baseUrl || '')
                  .fontSize(11.5)
                  .fontColor($r('app.color.color_text_tertiary'))
                  .maxLines(1)
                  .textOverflow({ overflow: TextOverflow.Ellipsis })
              }
              .alignItems(HorizontalAlign.Start)
              .layoutWeight(1)

              FlyButton({
                text: '更换服务器',
                textFontSize: 12,
                textColor: $r('app.color.color_on_brand_container'),
                buttonHeight: 30,
                horizontalPadding: 10,
                cornerRadius: 999,
                buttonBackgroundColor: $r('app.color.color_brand_container'),
                buttonBorderColor: $r('app.color.accent_blue_border'),
                clickAction: () => {
                  HapticUtil.soft()
                  this.appState.appStage = 'server_connect'
                }
              })
            }
            .width('100%')
            .padding({ left: 12, right: 8, top: 8, bottom: 8 })
            .borderRadius(16)
            .backgroundColor($r('app.color.bg_subtle'))
            .border({ width: 1, color: $r('app.color.color_outline') })
            .alignItems(VerticalAlign.Center)

            Text(`当前设备标识：${this.getDeviceName()} · HarmonyOS`)
              .fontSize(11.5)
              .fontColor($r('app.color.color_text_tertiary'))
              .width('100%')
              .textAlign(TextAlign.Center)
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
        }
        .width('100%')
        .padding({
          top: (AppStorage.get<number>(AppConstants.TOP_AVOID_HEIGHT) ?? 0) + 12,
          bottom: (AppStorage.get<number>(AppConstants.BOTTOM_AVOID_HEIGHT) ?? 0) + 32,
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
