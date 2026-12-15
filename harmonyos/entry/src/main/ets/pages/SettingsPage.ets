import { common } from '@kit.AbilityKit'
import { SegmentButtonV2Items } from '@kit.ArkUI'
import { ServerProfileStore } from '../database/ServerProfileStore'
import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { FlySegmentedSelector, FlySegmentedSelectorParams } from '../designsystem/FlySegmentedSelector'
import { ImmersiveNavPage } from '../designsystem/ImmersiveNavPage'
import { SettingGroupTitle, SettingGroupTitleParams } from '../designsystem/SettingGroupTitle'
import { SettingSwitchItem, SettingSwitchItemParams } from '../designsystem/SettingSwitchItem'
import { ThemePreferenceStore } from '../designsystem/ThemePreferenceStore'
import { SandboxFileManager } from '../media/SandboxFileManager'
import { SessionItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { ThemeMode } from '../model/LocalModels'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { AppStateStore } from '../services/AppStateStore'
import { HarmonyReminderManager } from '../services/HarmonyReminderManager'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { HapticUtil } from '../utils/HapticUtil'
import { SystemBarStyleUtil } from '../utils/SystemBarStyleUtil'

@ComponentV2
export struct SettingsPage {
  @Local private themeMode: ThemeMode = ThemePreferenceStore.getInstance().getThemeMode()
  @Local private reminderEnabled: boolean = ThemePreferenceStore.getInstance().isReminderEnabled()
  @Local private leadMinutes: number = ThemePreferenceStore.getInstance().getReminderLeadMinutes()
  @Local private notifAuthorized: boolean = false

  @Local private displayName: string = ''
  @Local private timezone: string = 'Asia/Shanghai'
  @Local private currentPassword: string = ''
  @Local private newPassword: string = ''
  @Local private savingProfile: boolean = false

  @Local private sessions: SessionItem[] = []
  @Local private loadingSessions: boolean = false
  @Local private cacheBytes: number = 0

  private readonly appState: AppStateStore = AppStateStore.getInstance()
  private readonly scroller: Scroller = new Scroller()

  private getTopAvoid(): number {
    return AppStorage.get<number>(AppConstants.TOP_AVOID_HEIGHT) ?? 0
  }

  private getBottomAvoid(): number {
    return AppStorage.get<number>(AppConstants.BOTTOM_AVOID_HEIGHT) ?? 0
  }

  aboutToAppear(): void {
    const prof = this.appState.activeProfile
    if (prof) {
      this.displayName = prof.displayName || ''
      this.timezone = prof.timezone || 'Asia/Shanghai'
    }
    this.cacheBytes = SandboxFileManager.getMediaCacheBytes()
    void this.loadNotificationState()
    void this.loadSessions()
  }

  private async loadNotificationState(): Promise<void> {
    this.notifAuthorized = await HarmonyReminderManager.getInstance().isNotificationEnabled()
  }

  private async loadSessions(): Promise<void> {
    this.loadingSessions = true
    try {
      this.sessions = await FlyTodoApiClient.getInstance().listSessions()
    } catch (_) {
    } finally {
      this.loadingSessions = false
    }
  }

  private buildGroupTitle(title: string, subtitle: string = ''): SettingGroupTitleParams {
    const p = new SettingGroupTitleParams()
    p.title = title
    p.subtitle = subtitle
    return p
  }

  private buildReminderSwitch(): SettingSwitchItemParams {
    const p = new SettingSwitchItemParams()
    p.title = '待办本地代理提醒'
    p.subtitle = `已注册 ${this.appState.scheduledReminderCount} 条（滚动维护未来 7 天最近 30 条）`
    p.isOn = this.reminderEnabled
    p.onChange = (val: boolean): void => {
      const ctx = this.getUIContext().getHostContext() as common.UIAbilityContext
      this.reminderEnabled = val
      ThemePreferenceStore.getInstance().setReminderEnabled(ctx, val)
      if (val) {
        void HarmonyReminderManager.getInstance().requestNotificationPermission(ctx).then((ok: boolean): void => {
          this.notifAuthorized = ok
          void this.appState.syncReminders()
        })
      } else {
        void this.appState.syncReminders()
      }
    }
    return p
  }

  private buildThemeSegment(): FlySegmentedSelectorParams {
    const p = new FlySegmentedSelectorParams()
    p.items = new SegmentButtonV2Items([{ text: '跟随系统' }, { text: '浅色' }, { text: '深色' }])
    p.selectedIndex = this.themeMode
    p.width = '100%'
    p.onSelect = (idx: number): void => {
      const mode = idx === 1 ? ThemeMode.LIGHT : (idx === 2 ? ThemeMode.DARK : ThemeMode.SYSTEM)
      this.themeMode = mode
      const ctx = this.getUIContext().getHostContext() as common.UIAbilityContext
      ThemePreferenceStore.getInstance().setThemeMode(ctx, mode)
      try {
        SystemBarStyleUtil.applyMainWindowSystemBarStyle(ctx.windowStage.getMainWindowSync(), ctx)
      } catch (_) {
      }
      HapticUtil.soft()
    }
    return p
  }

  private async saveProfile(): Promise<void> {
    if (!this.displayName.trim()) {
      this.appState.showToast('显示昵称不能为空')
      return
    }
    if (this.newPassword.length > 0 && this.newPassword.length < 6) {
      this.appState.showToast('新密码至少需要 6 位')
      return
    }
    this.savingProfile = true
    try {
      const updated = await FlyTodoApiClient.getInstance().updateMe({
        display_name: this.displayName.trim(),
        timezone: this.timezone.trim() || 'Asia/Shanghai',
        current_password: this.newPassword.length > 0 ? this.currentPassword : undefined,
        new_password: this.newPassword.length > 0 ? this.newPassword : undefined
      })
      if (this.appState.activeProfile) {
        ServerProfileStore.getInstance().updateUserInfo(this.appState.activeProfile.profileId, updated)
        this.appState.activeProfile = ServerProfileStore.getInstance().getActiveProfile()
      }
      this.currentPassword = ''
      this.newPassword = ''
      HapticUtil.click()
      this.appState.showToast('个人资料已更新')
    } catch (err) {
      this.appState.showToast((err as Error).message || '更新资料失败')
    } finally {
      this.savingProfile = false
    }
  }

  private async revokeSession(sessionId: string): Promise<void> {
    try {
      await FlyTodoApiClient.getInstance().revokeSession(sessionId)
      HapticUtil.click()
      this.appState.showToast('设备会话已远程吊销')
      await this.loadSessions()
    } catch (_) {
      this.appState.showToast('撤销设备失败')
    }
  }

  build() {
    ImmersiveNavPage({
      title: '提醒与账户设置',
      scroller: this.scroller
    }) {
      List({ space: 10, scroller: this.scroller }) {
        // Group 1: Appearance
        SettingGroupTitle({ params: this.buildGroupTitle('外观主题', '支持浅色、纯黑深色与跟随鸿蒙系统切换') })
        ListItem() {
          Column() {
            FlySegmentedSelector({ params: this.buildThemeSegment() })
          }
          .width('100%')
          .padding(14)
          .borderRadius(20)
          .backgroundColor($r('app.color.color_bg'))
        }

        // Group 2: Reminders
        SettingGroupTitle({ params: this.buildGroupTitle('到期提醒与通知自检', '基于鸿蒙系统代理提醒，杀后台后仍准点触发') })
        ListItem() {
          Column({ space: 0 }) {
            List() {
              SettingSwitchItem({ params: this.buildReminderSwitch() })
            }
            .width('100%')

            Divider().strokeWidth(1).color($r('app.color.color_divider')).margin({ left: 16, right: 16 })

            Column({ space: 8 }) {
              Text('默认提前提醒时间')
                .fontSize(13.5)
                .fontWeight(FontWeight.Medium)
                .fontColor($r('app.color.color_text_primary'))
                .width('100%')
              Row({ space: 8 }) {
                ForEach([0, 5, 15, 30, 60], (mins: number) => {
                  Text(mins === 0 ? '准点' : `${mins} 分钟`)
                    .fontSize(12.5)
                    .fontWeight(this.leadMinutes === mins ? FontWeight.Bold : FontWeight.Medium)
                    .fontColor(this.leadMinutes === mins
                      ? $r('app.color.color_text_on_brand')
                      : $r('app.color.color_text_secondary'))
                    .padding({ left: 10, right: 10, top: 6, bottom: 6 })
                    .borderRadius(999)
                    .backgroundColor(this.leadMinutes === mins
                      ? $r('app.color.color_brand')
                      : $r('app.color.bg_subtle'))
                    .onClick(() => {
                      const ctx = this.getUIContext().getHostContext() as common.Context
                      this.leadMinutes = mins
                      ThemePreferenceStore.getInstance().setReminderLeadMinutes(ctx, mins)
                    })
                }, (m: number) => `lead_${m}`)
              }
              .width('100%')

              Row({ space: 8 }) {
                Text(this.notifAuthorized ? '通知权限：已开启' : '通知权限：未开启')
                  .fontSize(12.5)
                  .fontColor(this.notifAuthorized ? $r('app.color.color_success') : $r('app.color.color_warning'))
                  .layoutWeight(1)

                Button('立即同步提醒')
                  .height(32)
                  .fontSize(12)
                  .backgroundColor($r('app.color.color_brand_container'))
                  .fontColor($r('app.color.color_on_brand_container'))
                  .borderRadius(999)
                  .onClick(() => {
                    const ctx = this.getUIContext().getHostContext() as common.UIAbilityContext
                    void HarmonyReminderManager.getInstance().requestNotificationPermission(ctx).then((ok: boolean): void => {
                      this.notifAuthorized = ok
                      void this.appState.syncReminders().then((): void => {
                        this.appState.showToast(`已同步 ${this.appState.scheduledReminderCount} 条代理提醒`)
                      })
                    })
                  })
              }
              .width('100%')
              .padding({ top: 4 })
            }
            .width('100%')
            .padding(16)
          }
          .width('100%')
          .borderRadius(20)
          .backgroundColor($r('app.color.color_bg'))
        }

        // Group 3: Profile & Password
        SettingGroupTitle({ params: this.buildGroupTitle('个人资料与密码') })
        ListItem() {
          Column({ space: 10 }) {
            TextInput({ placeholder: '显示昵称', text: this.displayName })
              .height(42)
              .borderRadius(12)
              .backgroundColor($r('app.color.bg_subtle'))
              .fontColor($r('app.color.color_text_primary'))
              .onChange((v: string): void => {
                this.displayName = v
              })

            TextInput({ placeholder: '时区（如 Asia/Shanghai）', text: this.timezone })
              .height(42)
              .borderRadius(12)
              .backgroundColor($r('app.color.bg_subtle'))
              .fontColor($r('app.color.color_text_primary'))
              .onChange((v: string): void => {
                this.timezone = v
              })

            TextInput({ placeholder: '当前密码（仅修改密码时填写）', text: this.currentPassword })
              .height(42)
              .type(InputType.Password)
              .borderRadius(12)
              .backgroundColor($r('app.color.bg_subtle'))
              .fontColor($r('app.color.color_text_primary'))
              .onChange((v: string): void => {
                this.currentPassword = v
              })

            TextInput({ placeholder: '新密码（至少 6 位，留空则不改密码）', text: this.newPassword })
              .height(42)
              .type(InputType.Password)
              .borderRadius(12)
              .backgroundColor($r('app.color.bg_subtle'))
              .fontColor($r('app.color.color_text_primary'))
              .onChange((v: string): void => {
                this.newPassword = v
              })

            FlyGlassActionButton({
              text: this.savingProfile ? '保存中…' : '保存个人资料',
              buttonType: FlyGlassActionButtonType.Primary,
              buttonEnabled: !this.savingProfile,
              clickAction: () => {
                void this.saveProfile()
              }
            })
          }
          .width('100%')
          .padding(16)
          .borderRadius(20)
          .backgroundColor($r('app.color.color_bg'))
        }

        // Group 4: Multi-device Sessions
        SettingGroupTitle({ params: this.buildGroupTitle('已登录设备管理', '可随时远程吊销其他端会话') })
        ListItem() {
          Column({ space: 10 }) {
            if (this.loadingSessions && this.sessions.length === 0) {
              LoadingProgress().width(24).height(24).color($r('app.color.color_brand'))
            } else {
              ForEach(this.sessions, (sess: SessionItem) => {
                Row({ space: 10 }) {
                  Column({ space: 3 }) {
                    Row({ space: 6 }) {
                      Text(sess.device_name || sess.device_type)
                        .fontSize(14.5)
                        .fontWeight(600)
                        .fontColor($r('app.color.color_text_primary'))
                      Text(sess.device_type.toUpperCase())
                        .fontSize(10)
                        .fontColor($r('app.color.color_text_secondary'))
                        .padding({ left: 6, right: 6, top: 2, bottom: 2 })
                        .borderRadius(999)
                        .backgroundColor($r('app.color.bg_subtle'))
                      if (sess.is_current) {
                        Text('本机')
                          .fontSize(10)
                          .fontColor($r('app.color.color_on_brand_container'))
                          .padding({ left: 6, right: 6, top: 2, bottom: 2 })
                          .borderRadius(999)
                          .backgroundColor($r('app.color.color_brand_container'))
                      }
                    }
                    Text(`最近活跃：${DateTimeUtil.formatRelativeTime(sess.last_used_at)}`)
                      .fontSize(12)
                      .fontColor($r('app.color.color_text_tertiary'))
                  }
                  .alignItems(HorizontalAlign.Start)
                  .layoutWeight(1)

                  if (!sess.is_current) {
                    Button('吊销')
                      .height(30)
                      .fontSize(12)
                      .backgroundColor($r('app.color.color_error_container'))
                      .fontColor($r('app.color.color_error'))
                      .borderRadius(999)
                      .onClick(() => {
                        void this.revokeSession(sess.id)
                      })
                  }
                }
                .width('100%')
                .padding({ top: 6, bottom: 6 })
              }, (s: SessionItem) => s.id)
            }
          }
          .width('100%')
          .padding(16)
          .borderRadius(20)
          .backgroundColor($r('app.color.color_bg'))
        }

        // Group 5: Storage & Media Cache
        SettingGroupTitle({ params: this.buildGroupTitle('存储与缓存', '清理媒体缓存绝不触碰离线草稿箱中的文件') })
        ListItem() {
          Row({ space: 12 }) {
            Column({ space: 2 }) {
              Text('图片与音频临时缓存')
                .fontSize(15)
                .fontWeight(FontWeight.Medium)
                .fontColor($r('app.color.color_text_primary'))
              Text(`当前占用：${DateTimeUtil.formatFileSize(this.cacheBytes)}`)
                .fontSize(12.5)
                .fontColor($r('app.color.color_text_tertiary'))
            }
            .alignItems(HorizontalAlign.Start)
            .layoutWeight(1)

            Button('清理缓存')
              .height(34)
              .fontSize(13)
              .backgroundColor($r('app.color.bg_subtle'))
              .fontColor($r('app.color.color_text_primary'))
              .borderRadius(12)
              .onClick(() => {
                SandboxFileManager.clearMediaCacheOnly()
                this.cacheBytes = SandboxFileManager.getMediaCacheBytes()
                HapticUtil.soft()
                this.appState.showToast('媒体缓存已清理（草稿文件安全保留）')
              })
          }
          .width('100%')
          .padding(16)
          .borderRadius(20)
          .backgroundColor($r('app.color.color_bg'))
        }
      }
      .width('100%')
      .height('100%')
      .padding({
        top: this.getTopAvoid() + AppConstants.MINI_TITLE_BAR_HEIGHT + 6,
        bottom: this.getBottomAvoid() + 36,
        left: 16,
        right: 16
      })
      .scrollBar(BarState.Off)
      .backgroundColor($r('app.color.color_page_bg'))
    }
  }
}
