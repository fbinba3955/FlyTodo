import { common } from '@kit.AbilityKit'
import { FlyTodoRdbStore } from '../database/FlyTodoRdbStore'
import { ServerProfileStore } from '../database/ServerProfileStore'
import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { SandboxFileManager } from '../media/SandboxFileManager'
import { EventBookItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { DraftAttachment, DraftEvent, DraftStatus, SharedIncomingPayload } from '../model/LocalModels'
import { DraftUploadScheduler } from '../services/DraftUploadScheduler'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { HapticUtil } from '../utils/HapticUtil'

@Entry
@Component
struct ShareReceivePage {
  @StorageLink(AppConstants.SHARE_INCOMING_KEY) incomingJson: string = ''
  @StorageLink(AppConstants.BOTTOM_AVOID_HEIGHT) bottomAvoidHeight: number = 0

  @State private payload?: SharedIncomingPayload = undefined
  @State private note: string = ''
  @State private books: EventBookItem[] = []
  @State private selectedBookId: string = ''
  @State private entryType: string = 'event'
  @State private saveMode: string = 'ai'
  @State private hasDefaultLlm: boolean = true
  @State private hasValidProfile: boolean = false
  @State private submitting: boolean = false
  @State private statusHint: string = ''

  aboutToAppear(): void {
    void this.loadShareContext()
  }

  private async loadShareContext(): Promise<void> {
    if (this.incomingJson) {
      try {
        const parsed = JSON.parse(this.incomingJson) as SharedIncomingPayload
        this.payload = parsed
        this.note = parsed.text || ''
      } catch (_) {
      }
    }

    const prof = ServerProfileStore.getInstance().getActiveProfile()
    if (prof && prof.userId) {
      this.hasValidProfile = true
      const caps = ServerProfileStore.getInstance().parseCapabilities(prof)
      this.hasDefaultLlm = caps ? caps.has_default_llm : true
      this.saveMode = this.hasDefaultLlm ? 'ai' : 'raw'
      this.books = await FlyTodoRdbStore.getInstance().loadBooks(prof.profileId)
      this.selectedBookId = prof.lastActiveBookId || prof.defaultBookId || (this.books.length > 0 ? this.books[0].id : '')
    } else {
      this.hasValidProfile = false
      this.saveMode = 'raw'
    }
  }

  private getSelectedBookName(): string {
    for (let i = 0; i < this.books.length; i++) {
      if (this.books[i].id === this.selectedBookId) {
        return this.books[i].name
      }
    }
    return '默认事件簿'
  }

  private countByType(kind: string): number {
    if (!this.payload) {
      return 0
    }
    let count = 0
    for (let i = 0; i < this.payload.attachments.length; i++) {
      if (this.payload.attachments[i].type === kind) {
        count += 1
      }
    }
    return count
  }

  private getImageAttachments(): DraftAttachment[] {
    if (!this.payload) {
      return []
    }
    const list: DraftAttachment[] = []
    for (let i = 0; i < this.payload.attachments.length; i++) {
      if (this.payload.attachments[i].type === 'image') {
        list.push(this.payload.attachments[i])
      }
    }
    return list
  }

  private closeSelf(cleanupDraft: boolean): void {
    if (cleanupDraft && this.payload) {
      SandboxFileManager.cleanupDraftDir(this.payload.draftId)
    }
    try {
      const ctx = this.getUIContext().getHostContext() as common.UIAbilityContext
      void ctx.terminateSelf()
    } catch (_) {
    }
  }

  private async submitShare(): Promise<void> {
    if (!this.payload) {
      this.closeSelf(false)
      return
    }
    this.submitting = true
    const prof = ServerProfileStore.getInstance().getActiveProfile()
    const now = Date.now()
    const draft: DraftEvent = {
      draftId: this.payload.draftId,
      profileId: prof?.profileId || 'pending_login',
      clientRequestId: DateTimeUtil.generateUuid(),
      bookId: this.selectedBookId,
      title: '',
      note: this.note.trim(),
      saveMode: this.saveMode,
      entryType: this.entryType,
      providerId: '',
      tagIds: [],
      newTags: [],
      source: 'harmony_share',
      attachments: this.payload.attachments,
      status: this.hasValidProfile ? DraftStatus.QUEUED : DraftStatus.LOCAL_DRAFT,
      retryCount: 0,
      lastError: '',
      createdAt: now,
      updatedAt: now
    }

    await DraftUploadScheduler.getInstance().enqueueDraft(draft, this.hasValidProfile)
    HapticUtil.click()
    this.statusHint = this.hasValidProfile ? '已提交，后台静默上传中…' : '已暂存到离线草稿箱，请打开 FlyTodo 登录同步'
    setTimeout((): void => {
      this.closeSelf(false)
    }, 500)
  }

  build() {
    Stack({ alignContent: Alignment.Bottom }) {
      // Translucent dim backdrop
      Row()
        .width('100%')
        .height('100%')
        .backgroundColor('rgba(0,0,0,0.42)')
        .onClick(() => {
          this.closeSelf(true)
        })

      // Bottom Frosted Half-Sheet Card
      Column({ space: 14 }) {
        Row() {
          Row({ space: 8 }) {
            Image($r('app.media.app_icon'))
              .width(26)
              .height(26)
              .borderRadius(7)
            Text('保存到 FlyTodo')
              .fontSize(17)
              .fontWeight(FontWeight.Bold)
              .fontColor($r('app.color.color_text_primary'))
          }
          Blank()
          Button({ type: ButtonType.Circle }) {
            SymbolGlyph($r('sys.symbol.xmark'))
              .fontSize(15)
              .fontColor([$r('app.color.color_text_secondary')])
          }
          .width(34)
          .height(34)
          .backgroundColor($r('app.color.bg_subtle'))
          .onClick(() => {
            this.closeSelf(true)
          })
        }
        .width('100%')

        // Truncated hint if over max files
        if (this.payload && this.payload.truncatedHint.length > 0) {
          Text(this.payload.truncatedHint)
            .fontSize(12)
            .fontColor($r('app.color.color_warning'))
            .width('100%')
        }

        // Sandbox media preview strip
        if (this.getImageAttachments().length > 0) {
          Scroll() {
            Row({ space: 8 }) {
              ForEach(this.getImageAttachments(), (att: DraftAttachment, idx: number) => {
                Stack({ alignContent: Alignment.TopStart }) {
                  Image(`file://${att.sandboxPath}`)
                    .width(74)
                    .height(74)
                    .objectFit(ImageFit.Cover)
                    .borderRadius(12)
                  Text(`${idx + 1}`)
                    .fontSize(10)
                    .fontColor('#FFFFFF')
                    .padding({ left: 5, right: 5, top: 1, bottom: 1 })
                    .borderRadius(999)
                    .backgroundColor('rgba(0,0,0,0.55)')
                    .margin(4)
                }
                .width(74)
                .height(74)
              }, (att: DraftAttachment) => att.id)
            }
          }
          .scrollable(ScrollDirection.Horizontal)
          .scrollBar(BarState.Off)
          .align(Alignment.Start)
          .width('100%')
        }

        if (this.countByType('audio') > 0) {
          Row({ space: 8 }) {
            SymbolGlyph($r('sys.symbol.mic_fill')).fontSize(16).fontColor([$r('app.color.color_brand')])
            Text(`已接收 ${this.countByType('audio')} 段语音文件（已安全转存至沙箱）`)
              .fontSize(13)
              .fontColor($r('app.color.color_text_primary'))
          }
          .width('100%')
          .padding(10)
          .borderRadius(12)
          .backgroundColor($r('app.color.bg_subtle'))
        }

        // Note field
        TextArea({ placeholder: '补充一句备注或说明（可选）…', text: this.note })
          .width('100%')
          .height(84)
          .borderRadius(14)
          .backgroundColor($r('app.color.bg_subtle'))
          .fontSize(14.5)
          .fontColor($r('app.color.color_text_primary'))
          .placeholderColor($r('app.color.color_text_tertiary'))
          .onChange((v: string): void => {
            this.note = v
          })

        // Target Book & AI Mode row
        Scroll() {
          Row({ space: 8 }) {
            ForEach(this.books.slice(0, 6), (book: EventBookItem) => {
              Row({ space: 5 }) {
                Circle({ width: 7, height: 7 }).fill(book.cover_color || '#0A59F7')
                Text(book.name)
                  .fontSize(12.5)
                  .fontColor(this.selectedBookId === book.id
                    ? $r('app.color.color_on_brand_container')
                    : $r('app.color.color_text_secondary'))
              }
              .padding({ left: 10, right: 10, top: 6, bottom: 6 })
              .borderRadius(999)
              .backgroundColor(this.selectedBookId === book.id
                ? $r('app.color.color_brand_container')
                : $r('app.color.bg_subtle'))
              .onClick(() => {
                this.selectedBookId = book.id
              })
            }, (b: EventBookItem) => `${b.id}_${this.selectedBookId === b.id}`)

            Text(this.entryType === 'note' ? '📝 存为笔记' : '📌 存为事件')
              .fontSize(12.5)
              .fontWeight(FontWeight.Medium)
              .fontColor($r('app.color.color_on_brand_container'))
              .padding({ left: 10, right: 10, top: 6, bottom: 6 })
              .borderRadius(999)
              .backgroundColor($r('app.color.color_brand_container'))
              .onClick(() => {
                this.entryType = this.entryType === 'note' ? 'event' : 'note'
              })

            Text(this.saveMode === 'ai' ? '✨ AI 分析' : '📄 原样保存')
              .fontSize(12.5)
              .fontWeight(FontWeight.Medium)
              .fontColor(this.saveMode === 'ai'
                ? $r('app.color.color_on_brand_container')
                : $r('app.color.color_text_secondary'))
              .padding({ left: 10, right: 10, top: 6, bottom: 6 })
              .borderRadius(999)
              .backgroundColor(this.saveMode === 'ai'
                ? $r('app.color.color_brand_container')
                : $r('app.color.bg_subtle'))
              .onClick(() => {
                if (this.saveMode === 'ai') {
                  this.saveMode = 'raw'
                } else if (this.hasDefaultLlm) {
                  this.saveMode = 'ai'
                }
              })
          }
        }
        .scrollable(ScrollDirection.Horizontal)
        .scrollBar(BarState.Off)
        .align(Alignment.Start)
        .width('100%')

        if (!this.hasValidProfile) {
          Text('尚未登录 FlyTodo 服务器，点击下方将暂存至本地草稿箱')
            .fontSize(12)
            .fontColor($r('app.color.color_warning'))
            .width('100%')
        }

        if (this.statusHint.length > 0) {
          Text(this.statusHint)
            .fontSize(13)
            .fontWeight(FontWeight.Medium)
            .fontColor($r('app.color.color_success'))
            .width('100%')
            .textAlign(TextAlign.Center)
        }

        FlyGlassActionButton({
          text: this.submitting
            ? '正在入队…'
            : (this.hasValidProfile
              ? `保存到「${this.getSelectedBookName()}」`
              : '暂存离线草稿箱'),
          buttonType: FlyGlassActionButtonType.Primary,
          buttonEnabled: !this.submitting,
          clickAction: () => {
            void this.submitShare()
          }
        })
      }
      .width('100%')
      .padding({
        left: 18,
        right: 18,
        top: 16,
        bottom: this.bottomAvoidHeight + 22
      })
      .borderRadius({ topLeft: 24, topRight: 24 })
      .backgroundBlurStyle(BlurStyle.COMPONENT_THICK)
      .backgroundColor($r('app.color.color_bg'))
      .border({ width: { top: 1 }, color: $r('app.color.color_outline') })
    }
    .width('100%')
    .height('100%')
    .backgroundColor(Color.Transparent)
  }
}
