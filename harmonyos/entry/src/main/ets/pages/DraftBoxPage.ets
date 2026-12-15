import { HdsNavigationMenuItemOptions } from '@kit.UIDesignKit'
import { ImmersiveNavPage } from '../designsystem/ImmersiveNavPage'
import { AppConstants } from '../model/AppConstants'
import { DraftEvent, DraftStatus } from '../model/LocalModels'
import { AppStateStore } from '../services/AppStateStore'
import { DraftUploadScheduler } from '../services/DraftUploadScheduler'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { HapticUtil } from '../utils/HapticUtil'

@ComponentV2
export struct DraftBoxPage {
  @Param onEditDraft: (draftId: string) => void = () => {}

  private readonly appState: AppStateStore = AppStateStore.getInstance()
  private readonly scroller: Scroller = new Scroller()

  private getTopAvoid(): number {
    return AppStorage.get<number>(AppConstants.TOP_AVOID_HEIGHT) ?? 0
  }

  private getBottomAvoid(): number {
    return AppStorage.get<number>(AppConstants.BOTTOM_AVOID_HEIGHT) ?? 0
  }

  aboutToAppear(): void {
    void this.appState.reloadDrafts()
  }

  private getStatusLabel(status: string): string {
    switch (status) {
      case DraftStatus.LOCAL_DRAFT:
        return '本地草稿'
      case DraftStatus.QUEUED:
        return '排队待传'
      case DraftStatus.UPLOADING:
        return '上传中…'
      case DraftStatus.FAILED_RETRYABLE:
        return '网络异常 · 待重试'
      case DraftStatus.FAILED_FATAL:
        return '提交失败 · 需修改'
      default:
        return status
    }
  }

  private getStatusColor(status: string): ResourceColor {
    if (status === DraftStatus.UPLOADING || status === DraftStatus.QUEUED) {
      return $r('app.color.color_brand')
    }
    if (status === DraftStatus.FAILED_RETRYABLE) {
      return $r('app.color.color_warning')
    }
    if (status === DraftStatus.FAILED_FATAL) {
      return $r('app.color.color_error')
    }
    return $r('app.color.color_text_secondary')
  }

  private getStatusBg(status: string): ResourceColor {
    if (status === DraftStatus.UPLOADING || status === DraftStatus.QUEUED) {
      return $r('app.color.color_brand_container')
    }
    if (status === DraftStatus.FAILED_RETRYABLE) {
      return $r('app.color.color_warning_container')
    }
    if (status === DraftStatus.FAILED_FATAL) {
      return $r('app.color.color_error_container')
    }
    return $r('app.color.bg_subtle')
  }

  private countAttachments(draft: DraftEvent, kind: string): number {
    let n = 0
    for (let i = 0; i < draft.attachments.length; i++) {
      if (draft.attachments[i].type === kind) {
        n += 1
      }
    }
    return n
  }

  private buildMenuItems(): Array<HdsNavigationMenuItemOptions> {
    return [
      {
        content: {
          label: '全部续传',
          icon: $r('sys.symbol.arrow_clockwise'),
          isEnabled: this.appState.drafts.length > 0,
          action: () => {
            const prof = this.appState.activeProfile
            if (prof) {
              HapticUtil.click()
              void DraftUploadScheduler.getInstance().retryAll(prof.profileId)
              this.appState.showToast('已触发全部离线草稿幂等续传')
            }
          }
        }
      }
    ]
  }

  build() {
    ImmersiveNavPage({
      title: '离线草稿箱',
      scroller: this.scroller,
      menuRefreshKey: `${this.appState.drafts.length}`,
      menuItemsBuilder: () => this.buildMenuItems()
    }) {
      if (this.appState.drafts.length === 0) {
        Column({ space: 10 }) {
          SymbolGlyph($r('sys.symbol.checkmark_circle'))
            .fontSize(46)
            .fontColor([$r('app.color.color_success')])
          Text('草稿箱为空')
            .fontSize(17)
            .fontWeight(600)
            .fontColor($r('app.color.color_text_primary'))
          Text('离线记录或弱网未上传的内容会安全缓存在应用私有沙箱中，联网后凭幂等键自动续传，绝不丢失也不重复')
            .fontSize(13)
            .lineHeight(20)
            .fontColor($r('app.color.color_text_tertiary'))
            .textAlign(TextAlign.Center)
            .padding({ left: 28, right: 28 })
        }
        .width('100%')
        .height('100%')
        .justifyContent(FlexAlign.Center)
        .backgroundColor($r('app.color.color_page_bg'))
      } else {
        List({ space: 12, scroller: this.scroller }) {
          ForEach(this.appState.drafts, (draft: DraftEvent) => {
            ListItem() {
              Column({ space: 10 }) {
                Row({ space: 8 }) {
                  Text(this.getStatusLabel(draft.status))
                    .fontSize(11.5)
                    .fontWeight(600)
                    .fontColor(this.getStatusColor(draft.status))
                    .padding({ left: 8, right: 8, top: 3, bottom: 3 })
                    .borderRadius(999)
                    .backgroundColor(this.getStatusBg(draft.status))

                  Text(draft.entryType === 'note' ? '笔记' : '事件')
                    .fontSize(11)
                    .fontWeight(FontWeight.Medium)
                    .fontColor($r('app.color.color_on_brand_container'))
                    .padding({ left: 7, right: 7, top: 2, bottom: 2 })
                    .borderRadius(999)
                    .backgroundColor($r('app.color.color_brand_container'))

                  Text(draft.source === 'harmony_share' ? '系统分享' : '应用记录')
                    .fontSize(11.5)
                    .fontColor($r('app.color.color_text_tertiary'))

                  Blank()

                  Text(DateTimeUtil.formatRelativeTime(new Date(draft.updatedAt).toISOString()))
                    .fontSize(11.5)
                    .fontColor($r('app.color.color_text_tertiary'))
                }
                .width('100%')

                Text(draft.title || draft.note || '无文本附件记录')
                  .fontSize(15)
                  .fontWeight(FontWeight.Medium)
                  .fontColor($r('app.color.color_text_primary'))
                  .maxLines(3)
                  .textOverflow({ overflow: TextOverflow.Ellipsis })
                  .width('100%')

                if (draft.attachments.length > 0) {
                  Text(`附件：${this.countAttachments(draft, 'image')} 张图片 · ${this.countAttachments(draft, 'audio')} 段语音`)
                    .fontSize(12.5)
                    .fontColor($r('app.color.color_text_secondary'))
                    .width('100%')
                }

                if (draft.lastError.length > 0) {
                  Text(`原因：${draft.lastError}`)
                    .fontSize(12)
                    .fontColor($r('app.color.color_error'))
                    .width('100%')
                    .padding(8)
                    .borderRadius(10)
                    .backgroundColor($r('app.color.color_error_container'))
                }

                Row({ space: 8 }) {
                  Button('编辑')
                    .layoutWeight(1)
                    .height(36)
                    .fontSize(13)
                    .backgroundColor($r('app.color.bg_subtle'))
                    .fontColor($r('app.color.color_text_primary'))
                    .borderRadius(12)
                    .onClick(() => {
                      this.onEditDraft(draft.draftId)
                    })

                  Button('立即上传')
                    .layoutWeight(1)
                    .height(36)
                    .fontSize(13)
                    .backgroundColor($r('app.color.color_brand'))
                    .fontColor($r('app.color.color_text_on_brand'))
                    .borderRadius(12)
                    .enabled(draft.status !== DraftStatus.UPLOADING)
                    .onClick(() => {
                      HapticUtil.click()
                      void DraftUploadScheduler.getInstance().retryDraft(draft.draftId, draft.profileId)
                    })

                  Button({ type: ButtonType.Circle }) {
                    SymbolGlyph($r('sys.symbol.trash'))
                      .fontSize(15)
                      .fontColor([$r('app.color.color_error')])
                  }
                  .width(36)
                  .height(36)
                  .backgroundColor($r('app.color.color_error_container'))
                  .onClick(() => {
                    HapticUtil.soft()
                    void DraftUploadScheduler.getInstance().deleteDraftAndFiles(draft.draftId)
                  })
                }
                .width('100%')
              }
              .width('100%')
              .padding(16)
              .borderRadius(20)
              .backgroundColor($r('app.color.color_bg'))
            }
          }, (d: DraftEvent) => `${d.draftId}_${d.status}_${d.updatedAt}_${d.retryCount}`)
        }
        .width('100%')
        .height('100%')
        .padding({
          top: this.getTopAvoid() + AppConstants.MINI_TITLE_BAR_HEIGHT + 10,
          bottom: this.getBottomAvoid() + 32,
          left: 16,
          right: 16
        })
        .scrollBar(BarState.Off)
        .backgroundColor($r('app.color.color_page_bg'))
      }
    }
  }
}
