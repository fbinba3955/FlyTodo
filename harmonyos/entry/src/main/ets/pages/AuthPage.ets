import { SegmentButtonV2Items } from '@kit.ArkUI'
import deviceInfo from '@ohos.deviceInfo'
import { ServerProfileStore } from '../database/ServerProfileStore'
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
    return this.appState.systemInfo?.registration_mode || 'invite_only'
  }

  private canRegister(): boolean {
    const mode = this.getRegistrationMode()
    return mode === 'open' || mode === 'invite_only'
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

      if (this.modeIndex === 0) {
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
    Scroll() {
      Column({ space: 18 }) {
        Column({ space: 8 }) {
          Image($r('app.media.app_icon'))
            .width(64)
            .height(64)
            .borderRadius(16)
          Text(this.modeIndex === 0 ? '登录 FlyTodo' : '注册 FlyTodo 账号')
            .fontSize(24)
            .fontWeight(FontWeight.Bold)
            .fontColor($r('app.color.color_text_primary'))

          Row({ space: 8 }) {
            Text(this.appState.activeProfile?.alias || this.appState.activeProfile?.baseUrl || '')
              .fontSize(13)
              .fontColor($r('app.color.color_text_secondary'))
              .maxLines(1)
              .textOverflow({ overflow: TextOverflow.Ellipsis })
            Text('更换服务器')
              .fontSize(13)
              .fontWeight(FontWeight.Medium)
              .fontColor($r('app.color.color_brand'))
              .onClick(() => {
                this.appState.appStage = 'server_connect'
              })
          }
        }
        .width('100%')
        .alignItems(HorizontalAlign.Center)
        .padding({ top: 32 })

        if (this.appState.sessionExpiredNotice.length > 0) {
          Text(this.appState.sessionExpiredNotice)
            .fontSize(13)
            .lineHeight(19)
            .fontColor($r('app.color.color_warning'))
            .width('100%')
            .padding(12)
            .borderRadius(14)
            .backgroundColor($r('app.color.color_warning_container'))
        }

        Column({ space: 14 }) {
          if (this.canRegister()) {
            FlySegmentedSelector({ params: this.buildSegmentParams() })
          }

          TextInput({ placeholder: '用户名', text: this.username })
            .height(46)
            .borderRadius(12)
            .backgroundColor($r('app.color.bg_subtle'))
            .fontColor($r('app.color.color_text_primary'))
            .placeholderColor($r('app.color.color_text_tertiary'))
            .onChange((v: string): void => {
              this.username = v
            })

          if (this.modeIndex === 1) {
            TextInput({ placeholder: '显示昵称（如：张三）', text: this.displayName })
              .height(46)
              .borderRadius(12)
              .backgroundColor($r('app.color.bg_subtle'))
              .fontColor($r('app.color.color_text_primary'))
              .placeholderColor($r('app.color.color_text_tertiary'))
              .onChange((v: string): void => {
                this.displayName = v
              })
          }

          TextInput({ placeholder: '密码（至少 6 位）', text: this.password })
            .height(46)
            .borderRadius(12)
            .type(InputType.Password)
            .backgroundColor($r('app.color.bg_subtle'))
            .fontColor($r('app.color.color_text_primary'))
            .placeholderColor($r('app.color.color_text_tertiary'))
            .onChange((v: string): void => {
              this.password = v
            })
            .onSubmit(() => {
              void this.submit()
            })

          if (this.modeIndex === 1 && this.getRegistrationMode() === 'invite_only') {
            TextInput({ placeholder: '邀请码', text: this.inviteCode })
              .height(46)
              .borderRadius(12)
              .backgroundColor($r('app.color.bg_subtle'))
              .fontColor($r('app.color.color_text_primary'))
              .placeholderColor($r('app.color.color_text_tertiary'))
              .onChange((v: string): void => {
                this.inviteCode = v
              })
          }

          if (this.errorMsg.length > 0) {
            Text(this.errorMsg)
              .fontSize(13)
              .fontColor($r('app.color.color_error'))
              .width('100%')
          }

          FlyGlassActionButton({
            text: this.submitting ? '正在提交…' : (this.modeIndex === 0 ? '登录（90 天长会话）' : '注册并登录'),
            buttonType: FlyGlassActionButtonType.Primary,
            buttonEnabled: !this.submitting && this.username.trim().length > 0 && this.password.length > 0,
            clickAction: () => {
              void this.submit()
            }
          })

          Text(`当前设备标识：${this.getDeviceName()} · HarmonyOS`)
            .fontSize(11.5)
            .fontColor($r('app.color.color_text_tertiary'))
            .width('100%')
            .textAlign(TextAlign.Center)
        }
        .width('100%')
        .padding(18)
        .borderRadius(20)
        .backgroundColor($r('app.color.color_bg'))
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
    .backgroundColor($r('app.color.color_page_bg'))
  }
}
