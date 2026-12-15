import { common } from '@kit.AbilityKit'
import { SegmentButtonV2Items } from '@kit.ArkUI'
import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { FlySegmentedSelector, FlySegmentedSelectorParams } from '../designsystem/FlySegmentedSelector'
import { ThemePreferenceStore } from '../designsystem/ThemePreferenceStore'
import { AppConstants } from '../model/AppConstants'
import { ServerProfile, ThemeMode } from '../model/LocalModels'
import { AppStateStore } from '../services/AppStateStore'
import { HapticUtil } from '../utils/HapticUtil'
import { SystemBarStyleUtil } from '../utils/SystemBarStyleUtil'

@ComponentV2
export struct MeTabView {
  @Param onOpenDraftBox: () => void = () => {}
  @Param onOpenSettings: () => void = () => {}
  @Param onOpenServerConnect: () => void = () => {}

  @Local private themeMode: ThemeMode = ThemePreferenceStore.getInstance().getThemeMode()
  @Local private showProfileSwitcher: boolean = false

  private readonly appState: AppStateStore = AppStateStore.getInstance()

  private getTopAvoid(): number {
    return AppStorage.get<number>(AppConstants.TOP_AVOID_HEIGHT) ?? 0
  }

  private getBottomAvoid(): number {
    return AppStorage.get<number>(AppConstants.BOTTOM_AVOID_HEIGHT) ?? 0
  }

  private buildThemeSegmentParams(): FlySegmentedSelectorParams {
    const p = new FlySegmentedSelectorParams()
    p.items = new SegmentButtonV2Items([
      { text: '跟随系统' },
      { text: '浅色' },
      { text: '深色' }
    ])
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

  @Builder
  private buildProfileSwitcherSheet() {
    Column({ space: 10 }) {
      Row() {
        Text('切换服务器与账号')
          .fontSize(18)
          .fontWeight(FontWeight.Bold)
          .fontColor($r('app.color.color_text_primary'))
          .layoutWeight(1)
        Button('+ 添加服务器')
          .height(34)
          .fontSize(12.5)
          .backgroundColor($r('app.color.color_brand'))
          .fontColor($r('app.color.color_text_on_brand'))
          .borderRadius(999)
          .onClick(() => {
            this.showProfileSwitcher = false
            this.onOpenServerConnect()
          })
      }
      .width('100%')

      ForEach(this.appState.profiles, (prof: ServerProfile) => {
        Row({ space: 12 }) {
          Column({ space: 3 }) {
            Text(prof.alias || prof.baseUrl)
              .fontSize(15)
              .fontWeight(600)
              .fontColor($r('app.color.color_text_primary'))
            Text(`${prof.displayName || prof.username || '未登录'} · ${prof.baseUrl}`)
              .fontSize(12)
              .fontColor($r('app.color.color_text_tertiary'))
              .maxLines(1)
              .textOverflow({ overflow: TextOverflow.Ellipsis })
          }
          .alignItems(HorizontalAlign.Start)
          .layoutWeight(1)

          if (prof.profileId === this.appState.activeProfile?.profileId) {
            SymbolGlyph($r('sys.symbol.checkmark_circle_fill'))
              .fontSize(20)
              .fontColor([$r('app.color.color_brand')])
          }
        }
        .width('100%')
        .padding(14)
        .borderRadius(16)
        .backgroundColor($r('app.color.color_bg'))
        .onClick(() => {
          this.showProfileSwitcher = false
          if (prof.profileId !== this.appState.activeProfile?.profileId) {
            void this.appState.switchProfile(prof.profileId)
          }
        })
      }, (p: ServerProfile) => `${p.profileId}_${p.isActive}`)
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 28 })
    .backgroundColor($r('app.color.color_page_bg'))
  }

  build() {
    Scroll() {
      Column({ space: 14 }) {
        Text('我的')
          .fontSize(24)
          .fontWeight(FontWeight.Bold)
          .fontColor($r('app.color.color_text_primary'))
          .width('100%')

        // Account & Server Card
        Column({ space: 12 }) {
          Row({ space: 14 }) {
            Stack({ alignContent: Alignment.Center }) {
              Circle({ width: 52, height: 52 })
                .fill($r('app.color.color_brand_container'))
              Text((this.appState.activeProfile?.displayName || this.appState.activeProfile?.username || 'F').substring(0, 1).toUpperCase())
                .fontSize(22)
                .fontWeight(FontWeight.Bold)
                .fontColor($r('app.color.color_brand'))
            }

            Column({ space: 4 }) {
              Row({ space: 6 }) {
                Text(this.appState.activeProfile?.displayName || this.appState.activeProfile?.username || 'FlyTodo 用户')
                  .fontSize(18)
                  .fontWeight(FontWeight.Bold)
                  .fontColor($r('app.color.color_text_primary'))
                if (this.appState.activeProfile?.role === 'admin') {
                  Text('管理员')
                    .fontSize(10.5)
                    .fontColor($r('app.color.color_on_brand_container'))
                    .padding({ left: 6, right: 6, top: 2, bottom: 2 })
                    .borderRadius(999)
                    .backgroundColor($r('app.color.color_brand_container'))
                }
              }
              Text(`@${this.appState.activeProfile?.username || ''} · ${this.appState.activeProfile?.alias || ''}`)
                .fontSize(12.5)
                .fontColor($r('app.color.color_text_secondary'))
              Text(this.appState.activeProfile?.baseUrl || '')
                .fontSize(11.5)
                .fontColor($r('app.color.color_text_tertiary'))
                .maxLines(1)
                .textOverflow({ overflow: TextOverflow.Ellipsis })
            }
            .alignItems(HorizontalAlign.Start)
            .layoutWeight(1)
          }
          .width('100%')

          Row({ space: 10 }) {
            Button('切换服务器 / 账号')
              .layoutWeight(1)
              .height(38)
              .fontSize(13)
              .backgroundColor($r('app.color.bg_subtle'))
              .fontColor($r('app.color.color_text_primary'))
              .borderRadius(12)
              .onClick(() => {
                this.showProfileSwitcher = true
              })
            Button('添加新服务器')
              .layoutWeight(1)
              .height(38)
              .fontSize(13)
              .backgroundColor($r('app.color.color_brand_container'))
              .fontColor($r('app.color.color_on_brand_container'))
              .borderRadius(12)
              .onClick(() => {
                this.onOpenServerConnect()
              })
          }
          .width('100%')
        }
        .width('100%')
        .padding(16)
        .borderRadius(20)
        .backgroundColor($r('app.color.color_bg'))

        // Offline Draft Box Card
        Row({ space: 12 }) {
          Stack({ alignContent: Alignment.Center }) {
            Row()
              .width(40)
              .height(40)
              .borderRadius(12)
              .backgroundColor($r('app.color.color_warning_container'))
            SymbolGlyph($r('sys.symbol.doc_plaintext_and_folder'))
              .fontSize(20)
              .fontColor([$r('app.color.color_warning')])
          }

          Column({ space: 3 }) {
            Text('离线草稿箱与上传队列')
              .fontSize(15)
              .fontWeight(600)
              .fontColor($r('app.color.color_text_primary'))
            Text(this.appState.pendingDraftCount > 0
              ? `当前有 ${this.appState.pendingDraftCount} 条待上传或失败草稿`
              : '所有记录已安全同步至服务器')
              .fontSize(12.5)
              .fontColor($r('app.color.color_text_tertiary'))
          }
          .alignItems(HorizontalAlign.Start)
          .layoutWeight(1)

          if (this.appState.pendingDraftCount > 0) {
            Text(`${this.appState.pendingDraftCount}`)
              .fontSize(12)
              .fontWeight(FontWeight.Bold)
              .fontColor('#FFFFFF')
              .padding({ left: 8, right: 8, top: 3, bottom: 3 })
              .borderRadius(999)
              .backgroundColor($r('app.color.color_error'))
          }

          SymbolGlyph($r('sys.symbol.chevron_right'))
            .fontSize(16)
            .fontColor([$r('app.color.color_text_tertiary')])
        }
        .width('100%')
        .padding(16)
        .borderRadius(20)
        .backgroundColor($r('app.color.color_bg'))
        .onClick(() => {
          this.onOpenDraftBox()
        })

        // Appearance 3-State Theme Selector Card
        Column({ space: 10 }) {
          Row() {
            Text('外观主题')
              .fontSize(15)
              .fontWeight(600)
              .fontColor($r('app.color.color_text_primary'))
              .layoutWeight(1)
            Text(this.themeMode === ThemeMode.SYSTEM ? '跟随系统' : (this.themeMode === ThemeMode.LIGHT ? '浅色' : '深色'))
              .fontSize(12.5)
              .fontColor($r('app.color.color_text_tertiary'))
          }
          .width('100%')

          FlySegmentedSelector({ params: this.buildThemeSegmentParams() })
        }
        .width('100%')
        .padding(16)
        .borderRadius(20)
        .backgroundColor($r('app.color.color_bg'))

        // Settings & Reminders Card
        Column({ space: 0 }) {
          Row({ space: 12 }) {
            Stack({ alignContent: Alignment.Center }) {
              Row()
                .width(38)
                .height(38)
                .borderRadius(12)
                .backgroundColor($r('app.color.color_brand_container'))
              SymbolGlyph($r('sys.symbol.bell_fill'))
                .fontSize(18)
                .fontColor([$r('app.color.color_brand')])
            }

            Column({ space: 2 }) {
              Text('提醒、账户与设备管理')
                .fontSize(15)
                .fontWeight(600)
                .fontColor($r('app.color.color_text_primary'))
              Text(`已注册 ${this.appState.scheduledReminderCount} 条系统代理提醒 · 密码/会话/缓存`)
                .fontSize(12)
                .fontColor($r('app.color.color_text_tertiary'))
            }
            .alignItems(HorizontalAlign.Start)
            .layoutWeight(1)

            SymbolGlyph($r('sys.symbol.chevron_right'))
              .fontSize(16)
              .fontColor([$r('app.color.color_text_tertiary')])
          }
          .width('100%')
          .padding(16)
          .onClick(() => {
            this.onOpenSettings()
          })
        }
        .width('100%')
        .borderRadius(20)
        .backgroundColor($r('app.color.color_bg'))

        // Server Status Info
        if (this.appState.systemInfo) {
          Column({ space: 6 }) {
            Text(`服务端版本：FlyTodo v${this.appState.systemInfo.version}`)
              .fontSize(12)
              .fontColor($r('app.color.color_text_tertiary'))
            Text(`AI 大模型：${this.appState.systemInfo.has_default_llm ? '已配置默认视觉模型' : '未配置（仅原样保存）'} · 单事件上限 ${this.appState.systemInfo.max_images_per_event} 图`)
              .fontSize(12)
              .fontColor($r('app.color.color_text_tertiary'))
          }
          .width('100%')
          .alignItems(HorizontalAlign.Center)
          .padding({ top: 4 })
        }

        // Logout
        FlyGlassActionButton({
          text: '退出当前账号',
          buttonType: FlyGlassActionButtonType.Danger,
          clickAction: () => {
            HapticUtil.click()
            void this.appState.logoutCurrentProfile()
          }
        })
      }
      .width('100%')
      .padding({
        top: this.getTopAvoid() + 12,
        bottom: AppConstants.TAB_BAR_CONTENT_END_OFFSET + this.getBottomAvoid(),
        left: 16,
        right: 16
      })
    }
    .scrollBar(BarState.Off)
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.color_page_bg'))
    .bindSheet($$this.showProfileSwitcher, this.buildProfileSwitcherSheet(), {
      detents: [SheetSize.MEDIUM],
      dragBar: true,
      showClose: false
    })
  }
}
