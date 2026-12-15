import { common } from '@kit.AbilityKit'
import { picker } from '@kit.CoreFileKit'
import { photoAccessHelper } from '@kit.MediaLibraryKit'
import { HdsNavigationMenuItemOptions } from '@kit.UIDesignKit'
import { AudioInlinePlayer } from '../components/AudioInlinePlayer'
import { DeleteEventConfirmPanel } from '../components/DeleteEventConfirmPanel'
import { FlyMarkdownView } from '../components/FlyMarkdownView'
import { TodoEditorSheet } from '../components/TodoEditorSheet'
import { FlyButton } from '../designsystem/FlyButton'
import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { FlyImmersiveGlassPanel } from '../designsystem/FlyImmersiveGlassPanel'
import { ImmersiveNavPage } from '../designsystem/ImmersiveNavPage'
import { LuminousChip } from '../designsystem/LuminousChip'
import { M4aAudioRecorder } from '../media/M4aAudioRecorder'
import { SandboxFileManager } from '../media/SandboxFileManager'
import {
  EventAudioItem,
  EventBookItem,
  EventImageItem,
  EventItem,
  EventTagRef,
  LlmProviderOption,
  TagItem,
  TodoItem
} from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { DraftAttachment } from '../model/LocalModels'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { MediaUrlHelper } from '../network/MediaUrlHelper'
import { AppStateStore } from '../services/AppStateStore'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { HapticUtil } from '../utils/HapticUtil'

@ComponentV2
export struct EventDetailNotePage {
  @Param eventId: string = ''
  @Param onDismiss: () => void = () => {}

  @Local private event?: EventItem = undefined
  @Local private loading: boolean = true
  @Local private saving: boolean = false

  @Local private titleDraft: string = ''
  @Local private noteDraft: string = ''
  @Local private aiBriefDraft: string = ''
  @Local private aiSummaryDraft: string = ''
  @Local private editingAi: boolean = false
  @Local private editingNote: boolean = false
  @Local private isDirty: boolean = false

  @Local private inlineTodoTitle: string = ''
  @Local private bookTags: TagItem[] = []

  @Local private showBookMoveSheet: boolean = false
  @Local private showTagPickSheet: boolean = false
  @Local private showTodoEditor: boolean = false
  @Local private editingTodo?: TodoItem = undefined
  @Local private showAnalyzePanel: boolean = false
  @Local private showDeletePanel: boolean = false
  @Local private showConvertPanel: boolean = false
  @Local private newTagNameInput: string = ''

  @Local private analyzeProviderId: string = ''
  @Local private analyzeStrategy: string = 'replace_uncompleted'
  @Local private isRecordingExtra: boolean = false
  @Local private extraRecSec: number = 0

  private readonly appState: AppStateStore = AppStateStore.getInstance()
  private readonly scroller: Scroller = new Scroller()
  private readonly recorder: M4aAudioRecorder = new M4aAudioRecorder()

  private getTopAvoid(): number {
    return AppStorage.get<number>(AppConstants.TOP_AVOID_HEIGHT) ?? 0
  }

  private getBottomAvoid(): number {
    return AppStorage.get<number>(AppConstants.BOTTOM_AVOID_HEIGHT) ?? 0
  }

  aboutToAppear(): void {
    void this.loadEvent()
  }

  aboutToDisappear(): void {
    if (this.isRecordingExtra) {
      void this.recorder.cancel()
    }
  }

  private async loadEvent(): Promise<void> {
    if (!this.eventId) {
      return
    }
    this.loading = true
    try {
      const fresh = await FlyTodoApiClient.getInstance().getEventDetail(this.eventId)
      this.applyEvent(fresh)
      this.bookTags = await FlyTodoApiClient.getInstance().listBookTags(fresh.book_id)
    } catch (_) {
      this.appState.showToast('加载事件详情失败')
    } finally {
      this.loading = false
    }
  }

  private applyEvent(ev: EventItem): void {
    this.event = ev
    this.titleDraft = ev.title || ''
    this.noteDraft = ev.note || ''
    this.aiBriefDraft = ev.ai_brief || ''
    this.aiSummaryDraft = ev.ai_summary || ''
    this.editingNote = this.noteDraft.trim().length === 0
    this.isDirty = false
    this.appState.upsertEventInList(ev)
  }

  private async saveTextChanges(): Promise<void> {
    if (!this.event) {
      return
    }
    this.saving = true
    try {
      const updated = await FlyTodoApiClient.getInstance().updateEvent(this.event.id, {
        title: this.titleDraft.trim(),
        note: this.noteDraft,
        ai_brief: this.aiBriefDraft.trim(),
        ai_summary: this.aiSummaryDraft
      })
      this.applyEvent(updated)
      this.editingAi = false
      if (this.noteDraft.trim().length > 0) {
        this.editingNote = false
      }
      HapticUtil.click()
      this.appState.showToast('修改已保存')
    } catch (_) {
      this.appState.showToast('保存失败，请重试')
    } finally {
      this.saving = false
    }
  }

  private async moveToBook(targetBookId: string): Promise<void> {
    if (!this.event || this.event.book_id === targetBookId) {
      return
    }
    this.showBookMoveSheet = false
    try {
      const updated = await FlyTodoApiClient.getInstance().updateEvent(this.event.id, {
        book_id: targetBookId
      })
      this.applyEvent(updated)
      this.bookTags = await FlyTodoApiClient.getInstance().listBookTags(updated.book_id)
      void this.appState.refreshBooks()
      void this.appState.refreshEvents()
      HapticUtil.click()
      this.appState.showToast(`已移动至「${updated.book_name}」`)
    } catch (_) {
      this.appState.showToast('跨事件簿迁移失败')
    }
  }

  private async removeTagFromEvent(tagId: string): Promise<void> {
    if (!this.event) {
      return
    }
    const nextIds: string[] = []
    for (let i = 0; i < this.event.tags.length; i++) {
      if (this.event.tags[i].id !== tagId) {
        nextIds.push(this.event.tags[i].id)
      }
    }
    try {
      const updated = await FlyTodoApiClient.getInstance().updateEvent(this.event.id, {
        tag_ids: nextIds
      })
      this.applyEvent(updated)
      void this.appState.refreshBookTags()
    } catch (_) {
    }
  }

  private async toggleBookTagOnEvent(tagId: string): Promise<void> {
    if (!this.event) {
      return
    }
    const currentIds: string[] = []
    let exists = false
    for (let i = 0; i < this.event.tags.length; i++) {
      if (this.event.tags[i].id === tagId) {
        exists = true
      } else {
        currentIds.push(this.event.tags[i].id)
      }
    }
    if (!exists) {
      currentIds.push(tagId)
    }
    try {
      const updated = await FlyTodoApiClient.getInstance().updateEvent(this.event.id, {
        tag_ids: currentIds
      })
      this.applyEvent(updated)
      void this.appState.refreshBookTags()
    } catch (_) {
    }
  }

  private async addNewTagToEvent(): Promise<void> {
    if (!this.event || !this.newTagNameInput.trim()) {
      return
    }
    const currentIds: string[] = []
    for (let i = 0; i < this.event.tags.length; i++) {
      currentIds.push(this.event.tags[i].id)
    }
    try {
      const updated = await FlyTodoApiClient.getInstance().updateEvent(this.event.id, {
        tag_ids: currentIds,
        new_tags: [this.newTagNameInput.trim()]
      })
      this.newTagNameInput = ''
      this.applyEvent(updated)
      this.bookTags = await FlyTodoApiClient.getInstance().listBookTags(updated.book_id)
      void this.appState.refreshBookTags()
    } catch (_) {
    }
  }

  private async addInlineTodo(): Promise<void> {
    if (!this.event || !this.inlineTodoTitle.trim()) {
      return
    }
    try {
      await FlyTodoApiClient.getInstance().createTodo({
        event_id: this.event.id,
        title: this.inlineTodoTitle.trim(),
        description: '',
        priority: 'medium'
      })
      this.inlineTodoTitle = ''
      HapticUtil.soft()
      await this.loadEvent()
      void this.appState.refreshTodos()
      void this.appState.refreshBooks()
    } catch (_) {
      this.appState.showToast('添加关联待办失败')
    }
  }

  private async appendImages(): Promise<void> {
    if (!this.event) {
      return
    }
    const maxImgs = this.appState.systemInfo?.max_images_per_event || AppConstants.DEFAULT_MAX_IMAGES
    const remaining = maxImgs - this.event.images.length
    if (remaining <= 0) {
      this.appState.showToast(`单个事件最多 ${maxImgs} 张图片`)
      return
    }
    try {
      const photoPicker = new photoAccessHelper.PhotoViewPicker()
      const opts = new photoAccessHelper.PhotoSelectOptions()
      opts.MIMEType = photoAccessHelper.PhotoViewMIMETypes.IMAGE_TYPE
      opts.maxSelectNumber = remaining
      const res = await photoPicker.select(opts)
      if (res.photoUris && res.photoUris.length > 0) {
        const tempId = `append_${DateTimeUtil.generateUuid()}`
        const copiedList: DraftAttachment[] = []
        for (let i = 0; i < res.photoUris.length; i++) {
          const item = SandboxFileManager.copyUriToDraftSandbox(res.photoUris[i], tempId, 'image', i)
          if (item) {
            copiedList.push(item)
          }
        }
        if (copiedList.length > 0) {
          const updated = await FlyTodoApiClient.getInstance().appendEventImages(this.event.id, copiedList)
          SandboxFileManager.cleanupDraftDir(tempId)
          this.applyEvent(updated)
          HapticUtil.click()
        }
      }
    } catch (_) {
      this.appState.showToast('追加图片失败')
    }
  }

  private async moveImageOrder(index: number, delta: number): Promise<void> {
    if (!this.event) {
      return
    }
    const target = index + delta
    if (target < 0 || target >= this.event.images.length) {
      return
    }
    const ids: string[] = []
    for (let i = 0; i < this.event.images.length; i++) {
      ids.push(this.event.images[i].id)
    }
    const tmp = ids[index]
    ids[index] = ids[target]
    ids[target] = tmp
    try {
      const updated = await FlyTodoApiClient.getInstance().reorderEventImages(this.event.id, ids)
      this.applyEvent(updated)
      HapticUtil.soft()
    } catch (_) {
    }
  }

  private async removeImage(imageId: string): Promise<void> {
    if (!this.event) {
      return
    }
    try {
      const updated = await FlyTodoApiClient.getInstance().deleteEventImage(this.event.id, imageId)
      this.applyEvent(updated)
      HapticUtil.click()
    } catch (_) {
      this.appState.showToast('删除图片失败')
    }
  }

  private async appendAudioFile(): Promise<void> {
    if (!this.event) {
      return
    }
    if (this.event.audios.length >= AppConstants.DEFAULT_MAX_AUDIOS) {
      this.appState.showToast('单个事件最多 5 段音频')
      return
    }
    try {
      const ctx = this.getUIContext().getHostContext() as common.UIAbilityContext
      const docPicker = new picker.DocumentViewPicker(ctx)
      const opts = new picker.DocumentSelectOptions()
      opts.maxSelectNumber = AppConstants.DEFAULT_MAX_AUDIOS - this.event.audios.length
      opts.fileSuffixFilters = ['.m4a', '.mp3', '.wav', '.aac', '.ogg', '.opus', '.flac']
      const uris = await docPicker.select(opts)
      if (uris && uris.length > 0) {
        const tempId = `append_aud_${DateTimeUtil.generateUuid()}`
        const list: DraftAttachment[] = []
        for (let i = 0; i < uris.length; i++) {
          const item = SandboxFileManager.copyUriToDraftSandbox(uris[i], tempId, 'audio', i)
          if (item) {
            list.push(item)
          }
        }
        if (list.length > 0) {
          const updated = await FlyTodoApiClient.getInstance().appendEventAudios(this.event.id, list)
          SandboxFileManager.cleanupDraftDir(tempId)
          this.applyEvent(updated)
          HapticUtil.click()
        }
      }
    } catch (_) {
      this.appState.showToast('追加音频失败')
    }
  }

  private async toggleExtraRecording(): Promise<void> {
    if (!this.event) {
      return
    }
    if (this.isRecordingExtra) {
      const att = await this.recorder.stop(0)
      this.isRecordingExtra = false
      if (att) {
        try {
          const updated = await FlyTodoApiClient.getInstance().appendEventAudios(this.event.id, [att])
          this.applyEvent(updated)
          HapticUtil.click()
          this.appState.showToast('语音已追加')
        } catch (_) {
          this.appState.showToast('上传语音失败')
        } finally {
          SandboxFileManager.deleteFileQuietly(att.sandboxPath)
        }
      }
      return
    }
    const ctx = this.getUIContext().getHostContext() as common.UIAbilityContext
    const granted = await this.recorder.ensureMicPermission(ctx)
    if (!granted) {
      this.appState.showToast('请授予麦克风权限')
      return
    }
    this.extraRecSec = 0
    const tempId = `rec_extra_${DateTimeUtil.generateUuid()}`
    this.isRecordingExtra = await this.recorder.start(tempId, {
      onTick: (sec: number): void => {
        this.extraRecSec = sec
      }
    })
  }

  private async removeAudio(audioId: string): Promise<void> {
    if (!this.event) {
      return
    }
    try {
      const updated = await FlyTodoApiClient.getInstance().deleteEventAudio(this.event.id, audioId)
      this.applyEvent(updated)
      HapticUtil.click()
    } catch (_) {
      this.appState.showToast('删除音频失败')
    }
  }

  private async triggerReanalyze(): Promise<void> {
    if (!this.event) {
      return
    }
    this.showAnalyzePanel = false
    try {
      const updated = await FlyTodoApiClient.getInstance().analyzeEvent(this.event.id, {
        provider_id: this.analyzeProviderId || null,
        strategy: this.analyzeStrategy
      })
      this.applyEvent(updated)
      HapticUtil.click()
      this.appState.showToast('已触发 AI 分析，完成后将实时推送')
    } catch (err) {
      this.appState.showToast((err as Error).message || '触发 AI 分析失败')
    }
  }

  private isNoteEntry(): boolean {
    return this.event?.entry_type === 'note'
  }

  private async confirmConvertToNote(): Promise<void> {
    if (!this.event) {
      return
    }
    this.showConvertPanel = false
    const converted = await this.appState.convertEventToNote(this.event.id)
    if (converted) {
      HapticUtil.click()
      this.applyEvent(converted)
    }
  }

  private async toggleArchive(): Promise<void> {
    if (!this.event) {
      return
    }
    const nextArchived = !this.event.is_archived
    try {
      const updated = await FlyTodoApiClient.getInstance().updateEvent(this.event.id, {
        is_archived: nextArchived,
        archive_todos: false
      })
      this.applyEvent(updated)
      void this.appState.refreshBooks()
      HapticUtil.click()
      this.appState.showToast(nextArchived ? '已归档' : '已恢复进行中')
    } catch (_) {
    }
  }

  private async confirmDeleteEvent(deleteTodos: boolean): Promise<void> {
    if (!this.event) {
      return
    }
    this.showDeletePanel = false
    try {
      await FlyTodoApiClient.getInstance().deleteEvent(this.event.id, deleteTodos)
      this.appState.removeEventFromList(this.event.id)
      void this.appState.refreshBooks()
      void this.appState.refreshBookTags()
      void this.appState.refreshTodos()
      void this.appState.syncReminders()
      this.appState.showToast('事件已删除')
      this.onDismiss()
    } catch (_) {
      this.appState.showToast('删除事件失败')
    }
  }

  private buildMenuItems(): Array<HdsNavigationMenuItemOptions> {
    const items: Array<HdsNavigationMenuItemOptions> = []
    if (this.isDirty) {
      items.push({
        content: {
          label: '保存',
          icon: $r('sys.symbol.checkmark'),
          isEnabled: !this.saving,
          action: () => {
            void this.saveTextChanges()
          }
        }
      })
    }
    items.push({
      content: {
        label: 'AI 重分析',
        icon: $r('sys.symbol.wand_and_stars'),
        isEnabled: true,
        action: () => {
          this.showAnalyzePanel = true
        }
      }
    })
    items.push({
      content: {
        label: '删除',
        icon: $r('sys.symbol.trash'),
        isEnabled: true,
        action: () => {
          this.showDeletePanel = true
        }
      }
    })
    return items
  }

  @Builder
  private buildBookMoveSheet() {
    Column({ space: 10 }) {
      Text('移动到其他事件簿')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .width('100%')
      Text('跨簿移动时，原图、音频、关联待办与同名标签将自动迁移')
        .fontSize(12.5)
        .fontColor($r('app.color.color_text_tertiary'))
        .width('100%')
      ForEach(this.appState.books, (book: EventBookItem) => {
        Row({ space: 10 }) {
          if (MediaUrlHelper.resolveBookCoverUrl(book.cover_thumb_url, book.cover_url, book.updated_at).length > 0) {
            Image(MediaUrlHelper.resolveBookCoverUrl(book.cover_thumb_url, book.cover_url, book.updated_at))
              .width(28)
              .height(28)
              .borderRadius(8)
              .objectFit(ImageFit.Cover)
          } else {
            Stack({ alignContent: Alignment.Center }) {
              Row()
                .width(28)
                .height(28)
                .borderRadius(8)
                .backgroundColor(book.cover_color || '#0A59F7')
              SymbolGlyph(book.is_default ? $r('sys.symbol.bookmark_fill') : $r('sys.symbol.book_pages_fill'))
                .fontSize(13)
                .fontColor(['#FFFFFF'])
            }
          }
          Text(book.name).fontSize(15).fontColor($r('app.color.color_text_primary')).layoutWeight(1)
          if (this.event && this.event.book_id === book.id) {
            SymbolGlyph($r('sys.symbol.checkmark')).fontSize(18).fontColor([$r('app.color.color_brand')])
          }
        }
        .width('100%')
        .padding(14)
        .borderRadius(14)
        .backgroundColor($r('app.color.color_bg'))
        .border({
          width: this.event && this.event.book_id === book.id ? 1.5 : 1,
          color: this.event && this.event.book_id === book.id
            ? $r('app.color.color_brand')
            : $r('app.color.color_outline')
        })
        .alignItems(VerticalAlign.Center)
        .onClick(() => {
          void this.moveToBook(book.id)
        })
      }, (b: EventBookItem) => `${b.id}_${b.updated_at}_${this.event?.book_id === b.id}`)
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 28 })
    .backgroundColor($r('app.color.color_page_bg'))
  }

  @Builder
  private buildTagPickSheet() {
    Column({ space: 12 }) {
      Text('管理此事件标签')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .width('100%')
      Row({ space: 8 }) {
        TextInput({ placeholder: '输入新标签并回车添加', text: this.newTagNameInput })
          .layoutWeight(1)
          .height(40)
          .borderRadius(12)
          .backgroundColor($r('app.color.color_bg'))
          .fontColor($r('app.color.color_text_primary'))
          .onChange((v: string): void => {
            this.newTagNameInput = v
          })
          .onSubmit(() => {
            void this.addNewTagToEvent()
          })
        Button('添加')
          .height(40)
          .backgroundColor($r('app.color.color_brand'))
          .fontColor('#FFFFFF')
          .borderRadius(12)
          .onClick(() => {
            void this.addNewTagToEvent()
          })
      }
      .width('100%')

      Flex({ wrap: FlexWrap.Wrap }) {
        ForEach(this.bookTags, (tag: TagItem) => {
          Row({ space: 5 }) {
            Circle({ width: 7, height: 7 }).fill(tag.color || '#0A59F7')
            Text(tag.name)
              .fontSize(13)
              .fontColor(this.isTagBound(tag.id)
                ? $r('app.color.color_on_brand_container')
                : $r('app.color.color_text_primary'))
          }
          .padding({ left: 10, right: 12, top: 6, bottom: 6 })
          .borderRadius(999)
          .backgroundColor(this.isTagBound(tag.id)
            ? $r('app.color.color_brand_container')
            : $r('app.color.color_bg'))
          .border({
            width: 1,
            color: this.isTagBound(tag.id) ? $r('app.color.color_brand') : $r('app.color.color_divider')
          })
          .margin({ right: 8, bottom: 8 })
          .onClick(() => {
            void this.toggleBookTagOnEvent(tag.id)
          })
        }, (t: TagItem) => `${t.id}_${this.isTagBound(t.id)}`)
      }
      .width('100%')
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 28 })
    .backgroundColor($r('app.color.color_page_bg'))
  }

  private isTagBound(tagId: string): boolean {
    if (!this.event) {
      return false
    }
    for (let i = 0; i < this.event.tags.length; i++) {
      if (this.event.tags[i].id === tagId) {
        return true
      }
    }
    return false
  }

  @Builder
  private buildTodoEditorSheet() {
    TodoEditorSheet({
      editingTodo: this.editingTodo,
      defaultBookId: this.event?.book_id ?? '',
      defaultEventId: this.event?.id ?? '',
      onSaved: () => {
        this.showTodoEditor = false
        this.editingTodo = undefined
        void this.loadEvent()
        void this.appState.refreshTodos()
        void this.appState.syncReminders()
      },
      onDeleted: () => {
        this.showTodoEditor = false
        this.editingTodo = undefined
        void this.loadEvent()
        void this.appState.refreshTodos()
        void this.appState.syncReminders()
      },
      onClose: () => {
        this.showTodoEditor = false
        this.editingTodo = undefined
      }
    })
  }

  @Builder
  private buildAnalyzePanelBody() {
    Column({ space: 14 }) {
      Text('触发 / 重跑 AI 分析')
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .width('100%')

      if (this.appState.llmOptions.length > 0) {
        Column({ space: 6 }) {
          Text('选择模型')
            .fontSize(13)
            .fontWeight(FontWeight.Medium)
            .fontColor($r('app.color.color_text_secondary'))
            .width('100%')
          Flex({ wrap: FlexWrap.Wrap }) {
            Text('系统默认')
              .fontSize(12.5)
              .fontColor(!this.analyzeProviderId ? $r('app.color.color_on_brand_container') : $r('app.color.color_text_primary'))
              .padding({ left: 10, right: 10, top: 6, bottom: 6 })
              .borderRadius(999)
              .backgroundColor(!this.analyzeProviderId ? $r('app.color.color_brand_container') : $r('app.color.bg_subtle'))
              .margin({ right: 6, bottom: 6 })
              .onClick(() => {
                this.analyzeProviderId = ''
              })
            ForEach(this.appState.llmOptions, (opt: LlmProviderOption) => {
              Text(opt.name)
                .fontSize(12.5)
                .fontColor(this.analyzeProviderId === opt.id ? $r('app.color.color_on_brand_container') : $r('app.color.color_text_primary'))
                .padding({ left: 10, right: 10, top: 6, bottom: 6 })
                .borderRadius(999)
                .backgroundColor(this.analyzeProviderId === opt.id ? $r('app.color.color_brand_container') : $r('app.color.bg_subtle'))
                .margin({ right: 6, bottom: 6 })
                .onClick(() => {
                  this.analyzeProviderId = opt.id
                })
            }, (o: LlmProviderOption) => o.id)
          }
          .width('100%')
        }
        .width('100%')
      }

      Column({ space: 8 }) {
        Text('待办合并策略')
          .fontSize(13)
          .fontWeight(FontWeight.Medium)
          .fontColor($r('app.color.color_text_secondary'))
          .width('100%')

        Row({ space: 8 }) {
          Radio({ value: 'replace', group: 'aiStrategy' })
            .checked(this.analyzeStrategy === 'replace_uncompleted')
            .onChange((v: boolean): void => {
              if (v) {
                this.analyzeStrategy = 'replace_uncompleted'
              }
            })
          Text('替换未完成的 AI 待办（保留手工与已完成）')
            .fontSize(13)
            .fontColor($r('app.color.color_text_primary'))
            .layoutWeight(1)
        }
        .width('100%')
        .onClick(() => {
          this.analyzeStrategy = 'replace_uncompleted'
        })

        Row({ space: 8 }) {
          Radio({ value: 'append', group: 'aiStrategy' })
            .checked(this.analyzeStrategy === 'append')
            .onChange((v: boolean): void => {
              if (v) {
                this.analyzeStrategy = 'append'
              }
            })
          Text('仅追加新识别的待办')
            .fontSize(13)
            .fontColor($r('app.color.color_text_primary'))
            .layoutWeight(1)
        }
        .width('100%')
        .onClick(() => {
          this.analyzeStrategy = 'append'
        })
      }
      .width('100%')

      Row({ space: 10 }) {
        Column() {
          FlyGlassActionButton({
            text: '取消',
            buttonType: FlyGlassActionButtonType.Secondary,
            clickAction: () => {
              this.showAnalyzePanel = false
            }
          })
        }
        .layoutWeight(1)

        Column() {
          FlyGlassActionButton({
            text: '开始分析',
            buttonType: FlyGlassActionButtonType.Primary,
            clickAction: () => {
              void this.triggerReanalyze()
            }
          })
        }
        .layoutWeight(1)
      }
      .width('100%')
    }
    .width('100%')
  }

  @Builder
  private buildAnalyzePanel() {
    FlyImmersiveGlassPanel({
      onBackdropClick: () => {
        this.showAnalyzePanel = false
      },
      panelContent: () => {
        this.buildAnalyzePanelBody()
      }
    })
  }

  @Builder
  private buildConvertPanelBody() {
    Column({ space: 14 }) {
      Text('转化为笔记')
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .width('100%')
      Text(this.event && this.event.todos.length > 0
        ? `转化为笔记后，关联的 ${this.event.todos.length} 条待办将自动整理为正文记录并从待办列表移除。`
        : '转化为笔记后，该事件将移入「笔记」作为长期知识沉淀保存。')
        .fontSize(14)
        .lineHeight(21)
        .fontColor($r('app.color.color_text_secondary'))
        .width('100%')
      Row({ space: 10 }) {
        Column() {
          FlyGlassActionButton({
            text: '取消',
            buttonType: FlyGlassActionButtonType.Secondary,
            clickAction: () => {
              this.showConvertPanel = false
            }
          })
        }
        .layoutWeight(1)

        Column() {
          FlyGlassActionButton({
            text: '确认转笔记',
            buttonType: FlyGlassActionButtonType.Primary,
            clickAction: () => {
              void this.confirmConvertToNote()
            }
          })
        }
        .layoutWeight(1)
      }
      .width('100%')
    }
    .width('100%')
  }

  @Builder
  private buildConvertPanel() {
    FlyImmersiveGlassPanel({
      onBackdropClick: () => {
        this.showConvertPanel = false
      },
      panelContent: () => {
        this.buildConvertPanelBody()
      }
    })
  }

  build() {
    ImmersiveNavPage({
      title: this.isNoteEntry() ? '笔记详情' : '事件详情',
      scroller: this.scroller,
      menuRefreshKey: `${this.isDirty}_${this.saving}`,
      menuItemsBuilder: () => this.buildMenuItems()
    }) {
      Stack({ alignContent: Alignment.Center }) {
        if (this.loading && !this.event) {
          Column() {
            LoadingProgress().width(32).height(32).color($r('app.color.color_brand'))
          }
          .width('100%')
          .height('100%')
          .justifyContent(FlexAlign.Center)
          .backgroundColor($r('app.color.color_page_bg'))
        } else if (this.event) {
          Scroll(this.scroller) {
            Column({ space: 14 }) {
              // Top metadata & Book Switcher + Archive button
              Row({ space: 8 }) {
                Row() {
                  LuminousChip({
                    chipHeight: 32,
                    horizontalPadding: 11,
                    luminousSurfaceColor: $r('app.color.luminous_chip_bg'),
                    luminousBorderColor: $r('app.color.luminous_chip_border')
                  }) {
                    Row({ space: 5 }) {
                      SymbolGlyph($r('sys.symbol.book_pages_fill')).fontSize(13).fontColor([$r('app.color.color_brand')])
                      Text(this.event.book_name || '事件簿')
                        .fontSize(12.5)
                        .fontWeight(FontWeight.Medium)
                        .fontColor($r('app.color.color_text_primary'))
                        .maxLines(1)
                        .constraintSize({ maxWidth: 110 })
                        .textOverflow({ overflow: TextOverflow.Ellipsis })
                      SymbolGlyph($r('sys.symbol.chevron_down')).fontSize(11).fontColor([$r('app.color.color_text_tertiary')])
                    }
                    .alignItems(VerticalAlign.Center)
                  }
                }
                .onClick(() => {
                  HapticUtil.soft()
                  this.showBookMoveSheet = true
                })

                Text(DateTimeUtil.formatRelativeTime(this.event.created_at))
                  .fontSize(12)
                  .fontColor($r('app.color.color_text_tertiary'))

                Blank()

                if (this.isNoteEntry()) {
                  LuminousChip({
                    chipHeight: 30,
                    horizontalPadding: 11,
                    chipUseClickEffect: false,
                    luminousSurfaceColor: $r('app.color.color_brand_container'),
                    luminousBorderColor: $r('app.color.accent_blue_border')
                  }) {
                    Text('笔记')
                      .fontSize(12)
                      .fontWeight(FontWeight.Bold)
                      .fontColor($r('app.color.color_on_brand_container'))
                  }
                } else {
                  Row({ space: 6 }) {
                    FlyButton({
                      text: this.event.is_archived ? '恢复进行中' : '搞定',
                      leadingSymbol: this.event.is_archived
                        ? $r('sys.symbol.arrow_counterclockwise')
                        : $r('sys.symbol.checkmark'),
                      leadingSymbolSize: 12,
                      leadingSymbolColor: this.event.is_archived
                        ? $r('app.color.color_on_brand_container')
                        : $r('app.color.color_success'),
                      textColor: this.event.is_archived
                        ? $r('app.color.color_on_brand_container')
                        : $r('app.color.color_success'),
                      textFontSize: 12,
                      buttonHeight: 32,
                      horizontalPadding: 11,
                      cornerRadius: 999,
                      buttonBackgroundColor: this.event.is_archived
                        ? $r('app.color.color_brand_container')
                        : $r('app.color.color_success_container'),
                      buttonBorderColor: this.event.is_archived
                        ? $r('app.color.accent_blue_border')
                        : $r('app.color.color_outline'),
                      clickAction: () => {
                        void this.toggleArchive()
                      }
                    })

                    FlyButton({
                      text: '转笔记',
                      textColor: $r('app.color.color_on_brand_container'),
                      textFontSize: 12,
                      buttonHeight: 32,
                      horizontalPadding: 11,
                      cornerRadius: 999,
                      buttonBackgroundColor: $r('app.color.color_brand_container'),
                      buttonBorderColor: $r('app.color.accent_blue_border'),
                      clickAction: () => {
                        HapticUtil.soft()
                        this.showConvertPanel = true
                      }
                    })
                  }
                  .alignItems(VerticalAlign.Center)
                }
              }
              .width('100%')
              .alignItems(VerticalAlign.Center)

              // Borderless Big Title + Inline Tags Card
              Column({ space: 10 }) {
                TextInput({ placeholder: '输入事件标题…', text: this.titleDraft })
                  .width('100%')
                  .fontSize(22)
                  .fontWeight(FontWeight.Bold)
                  .fontColor($r('app.color.color_text_primary'))
                  .placeholderColor($r('app.color.color_text_tertiary'))
                  .backgroundColor(Color.Transparent)
                  .padding(0)
                  .maxLength(120)
                  .onChange((v: string): void => {
                    if (v !== this.titleDraft) {
                      this.titleDraft = v
                      this.isDirty = true
                    }
                  })

                // Inline Tags
                Flex({ wrap: FlexWrap.Wrap }) {
                  ForEach(this.event.tags, (tag: EventTagRef) => {
                    Row({ space: 5 }) {
                      Circle({ width: 7, height: 7 }).fill(tag.color || '#0A59F7')
                      Text(tag.name).fontSize(12.5).fontColor($r('app.color.color_text_primary'))
                      SymbolGlyph($r('sys.symbol.xmark'))
                        .fontSize(11)
                        .fontColor([$r('app.color.color_text_tertiary')])
                        .onClick(() => {
                          void this.removeTagFromEvent(tag.id)
                        })
                    }
                    .padding({ left: 10, right: 8, top: 5, bottom: 5 })
                    .borderRadius(999)
                    .backgroundColor($r('app.color.bg_subtle'))
                    .border({ width: 1, color: $r('app.color.color_outline') })
                    .margin({ right: 6, bottom: 6 })
                  }, (t: EventTagRef) => t.id)

                  Row({ space: 4 }) {
                    SymbolGlyph($r('sys.symbol.plus')).fontSize(11).fontColor([$r('app.color.color_brand')])
                    Text('标签').fontSize(12.5).fontColor($r('app.color.color_brand'))
                  }
                  .padding({ left: 10, right: 10, top: 5, bottom: 5 })
                  .borderRadius(999)
                  .backgroundColor($r('app.color.color_brand_container'))
                  .border({ width: 1, color: $r('app.color.accent_blue_border') })
                  .margin({ right: 6, bottom: 6 })
                  .onClick(() => {
                    this.showTagPickSheet = true
                  })
                }
                .width('100%')
              }
              .width('100%')
              .padding(16)
              .borderRadius(20)
              .backgroundColor($r('app.color.color_bg'))
              .border({ width: 1, color: $r('app.color.color_outline') })

              // AI Summary & Key Info Card (Markdown)
              if (this.event.ai_status === 'failed') {
                Column({ space: 8 }) {
                  Text('AI 分析失败')
                    .fontSize(14)
                    .fontWeight(FontWeight.Bold)
                    .fontColor($r('app.color.color_error'))
                    .width('100%')
                  Text(this.event.ai_error || '模型调用超时或返回异常')
                    .fontSize(13)
                    .fontColor($r('app.color.color_text_secondary'))
                    .width('100%')
                  FlyButton({
                    text: '重试 AI 分析',
                    leadingSymbol: $r('sys.symbol.wand_and_stars'),
                    leadingSymbolColor: $r('app.color.color_text_on_brand'),
                    textColor: $r('app.color.color_text_on_brand'),
                    textFontSize: 12.5,
                    buttonHeight: 34,
                    cornerRadius: 12,
                    buttonBackgroundColor: $r('app.color.color_brand'),
                    buttonBorderColor: $r('app.color.color_brand'),
                    clickAction: () => {
                      this.showAnalyzePanel = true
                    }
                  })
                }
                .width('100%')
                .alignItems(HorizontalAlign.Start)
                .padding(14)
                .borderRadius(20)
                .backgroundColor($r('app.color.color_error_container'))
                .border({ width: 1, color: $r('app.color.color_outline') })
              } else if (this.event.ai_status === 'pending' || this.event.ai_status === 'processing') {
                Row({ space: 10 }) {
                  LoadingProgress().width(18).height(18).color($r('app.color.color_brand'))
                  Text(this.event.ai_status === 'processing' ? 'AI 正在深度解析图文与语音…' : '等待 AI 队列解析…')
                    .fontSize(14)
                    .fontWeight(FontWeight.Medium)
                    .fontColor($r('app.color.color_on_brand_container'))
                }
                .width('100%')
                .padding(16)
                .borderRadius(20)
                .backgroundColor($r('app.color.color_brand_container'))
                .border({ width: 1, color: $r('app.color.accent_blue_border') })
              } else if (this.aiBriefDraft || this.aiSummaryDraft || this.editingAi) {
                Column({ space: 10 }) {
                  Row() {
                    Text('✨ AI 总结与关键信息')
                      .fontSize(14)
                      .fontWeight(FontWeight.Bold)
                      .fontColor($r('app.color.color_brand'))
                      .layoutWeight(1)
                    FlyButton({
                      text: this.editingAi ? '预览' : '编辑',
                      textFontSize: 12,
                      textColor: $r('app.color.color_brand'),
                      buttonHeight: 28,
                      horizontalPadding: 10,
                      cornerRadius: 999,
                      buttonBackgroundColor: $r('app.color.fly_button_bg'),
                      buttonBorderColor: $r('app.color.fly_button_border'),
                      clickAction: () => {
                        this.editingAi = !this.editingAi
                      }
                    })
                  }
                  .width('100%')
                  .alignItems(VerticalAlign.Center)

                  if (this.editingAi) {
                    TextInput({ placeholder: '一句话摘要（展示在事件列表）', text: this.aiBriefDraft })
                      .height(40)
                      .borderRadius(10)
                      .backgroundColor($r('app.color.bg_subtle'))
                      .border({ width: 1, color: $r('app.color.color_outline') })
                      .fontSize(13.5)
                      .fontColor($r('app.color.color_text_primary'))
                      .onChange((v: string): void => {
                        this.aiBriefDraft = v
                        this.isDirty = true
                      })
                    TextArea({ placeholder: 'AI 结构化 Markdown 摘要…', text: this.aiSummaryDraft })
                      .constraintSize({ minHeight: 120 })
                      .borderRadius(10)
                      .backgroundColor($r('app.color.bg_subtle'))
                      .border({ width: 1, color: $r('app.color.color_outline') })
                      .fontSize(14)
                      .fontColor($r('app.color.color_text_primary'))
                      .onChange((v: string): void => {
                        this.aiSummaryDraft = v
                        this.isDirty = true
                      })
                  } else {
                    if (this.aiBriefDraft.trim().length > 0) {
                      Text(this.aiBriefDraft.trim())
                        .fontSize(14.5)
                        .fontWeight(FontWeight.Medium)
                        .lineHeight(22)
                        .fontColor($r('app.color.color_text_primary'))
                        .width('100%')
                    }
                    if (this.aiSummaryDraft.trim().length > 0) {
                      FlyMarkdownView({ content: this.aiSummaryDraft })
                    }
                  }
                }
                .width('100%')
                .padding(16)
                .borderRadius(20)
                .backgroundColor($r('app.color.color_bg'))
                .border({ width: 1, color: $r('app.color.color_outline') })
                .alignItems(HorizontalAlign.Start)
              }

              // Note Section (Markdown Edit / Preview)
              Column({ space: 10 }) {
                Row() {
                  Text('正文记录')
                    .fontSize(14)
                    .fontWeight(FontWeight.Bold)
                    .fontColor($r('app.color.color_text_primary'))
                    .layoutWeight(1)
                  FlyButton({
                    text: this.editingNote ? '预览' : '编辑',
                    textFontSize: 12,
                    textColor: $r('app.color.color_brand'),
                    buttonHeight: 28,
                    horizontalPadding: 10,
                    cornerRadius: 999,
                    buttonBackgroundColor: $r('app.color.fly_button_bg'),
                    buttonBorderColor: $r('app.color.fly_button_border'),
                    clickAction: () => {
                      this.editingNote = !this.editingNote
                    }
                  })
                }
                .width('100%')
                .alignItems(VerticalAlign.Center)

                if (this.editingNote) {
                  TextArea({ placeholder: '使用 Markdown 补充事件正文、链接或备注…', text: this.noteDraft })
                    .width('100%')
                    .constraintSize({ minHeight: 110 })
                    .backgroundColor($r('app.color.bg_subtle'))
                    .border({ width: 1, color: $r('app.color.color_outline') })
                    .borderRadius(12)
                    .fontSize(15)
                    .lineHeight(23)
                    .fontColor($r('app.color.color_text_primary'))
                    .onChange((v: string): void => {
                      if (v !== this.noteDraft) {
                        this.noteDraft = v
                        this.isDirty = true
                      }
                    })
                } else {
                  FlyMarkdownView({ content: this.noteDraft })
                }

                if (this.isDirty) {
                  FlyGlassActionButton({
                    text: this.saving ? '保存中…' : '保存文本修改',
                    buttonType: FlyGlassActionButtonType.Primary,
                    heightValue: 40,
                    buttonEnabled: !this.saving,
                    clickAction: () => {
                      void this.saveTextChanges()
                    }
                  })
                }
              }
              .width('100%')
              .padding(16)
              .borderRadius(20)
              .backgroundColor($r('app.color.color_bg'))
              .border({ width: 1, color: $r('app.color.color_outline') })

              // Independent Interactive Related Todos Section (hidden for Notes)
              if (!this.isNoteEntry()) {
                Column({ space: 10 }) {
                  Row() {
                    Text(`关联待办 (${this.event.todos.length})`)
                      .fontSize(14)
                      .fontWeight(FontWeight.Bold)
                      .fontColor($r('app.color.color_text_primary'))
                      .layoutWeight(1)
                  }
                  .width('100%')

                  ForEach(this.event.todos, (todo: TodoItem) => {
                    Row({ space: 8 }) {
                      Row() {
                        SymbolGlyph(todo.status === 'done'
                          ? $r('sys.symbol.checkmark_circle_fill')
                          : $r('sys.symbol.circle'))
                          .fontSize(20)
                          .fontColor([todo.status === 'done'
                            ? $r('app.color.color_brand')
                            : $r('app.color.chk_border')])
                      }
                      .width(24)
                      .height(32)
                      .justifyContent(FlexAlign.Start)
                      .alignItems(VerticalAlign.Center)
                      .responseRegion({ x: -8, y: -6, width: 40, height: 44 })
                      .onClick(() => {
                        HapticUtil.soft()
                        void this.appState.toggleTodoStatus(todo).then((): void => {
                          void this.loadEvent()
                        })
                      })

                      Column({ space: 2 }) {
                        Text(todo.title)
                          .fontSize(14.5)
                          .fontColor(todo.status === 'done'
                            ? $r('app.color.color_text_tertiary')
                            : $r('app.color.color_text_primary'))
                          .decoration({
                            type: todo.status === 'done' ? TextDecorationType.LineThrough : TextDecorationType.None
                          })
                          .textAlign(TextAlign.Start)
                          .width('100%')
                        if (todo.due_at) {
                          Text(DateTimeUtil.formatDueLabel(todo.due_at))
                            .fontSize(11.5)
                            .fontColor(DateTimeUtil.isOverdue(todo.due_at, todo.status)
                              ? $r('app.color.color_error')
                              : $r('app.color.color_text_tertiary'))
                        }
                      }
                      .layoutWeight(1)
                      .alignItems(HorizontalAlign.Start)
                      .onClick(() => {
                        this.editingTodo = todo
                        this.showTodoEditor = true
                      })
                    }
                    .width('100%')
                    .alignItems(VerticalAlign.Center)
                    .padding({ top: 4, bottom: 4 })
                  }, (t: TodoItem) => `${t.id}_${t.status}_${t.updated_at}`)

                  // Inline Quick Add Related Todo
                  Row({ space: 8 }) {
                    TextInput({ placeholder: '+ 添加关联待办，回车即存', text: this.inlineTodoTitle })
                      .layoutWeight(1)
                      .height(38)
                      .borderRadius(10)
                      .backgroundColor($r('app.color.bg_subtle'))
                      .border({ width: 1, color: $r('app.color.color_outline') })
                      .fontSize(13.5)
                      .fontColor($r('app.color.color_text_primary'))
                      .onChange((v: string): void => {
                        this.inlineTodoTitle = v
                      })
                      .onSubmit(() => {
                        void this.addInlineTodo()
                      })
                    FlyButton({
                      text: '添加',
                      textFontSize: 13,
                      textColor: $r('app.color.color_on_brand_container'),
                      buttonHeight: 38,
                      horizontalPadding: 14,
                      cornerRadius: 10,
                      buttonBackgroundColor: $r('app.color.color_brand_container'),
                      buttonBorderColor: $r('app.color.accent_blue_border'),
                      clickAction: () => {
                        void this.addInlineTodo()
                      }
                    })
                  }
                  .width('100%')
                  .alignItems(VerticalAlign.Center)
                }
                .width('100%')
                .alignItems(HorizontalAlign.Start)
                .padding(16)
                .borderRadius(20)
                .backgroundColor($r('app.color.color_bg'))
                .border({ width: 1, color: $r('app.color.color_outline') })
              }

              // Photo Gallery (Add / Delete / Reorder / Fullscreen Lightbox)
              Column({ space: 10 }) {
                Row() {
                  Text(`照片画廊 (${this.event.images.length})`)
                    .fontSize(14)
                    .fontWeight(FontWeight.Bold)
                    .fontColor($r('app.color.color_text_primary'))
                    .layoutWeight(1)
                  FlyButton({
                    text: '追加图片',
                    leadingSymbol: $r('sys.symbol.plus'),
                    leadingSymbolSize: 12,
                    leadingSymbolColor: $r('app.color.color_on_brand_container'),
                    textColor: $r('app.color.color_on_brand_container'),
                    textFontSize: 12,
                    buttonHeight: 30,
                    horizontalPadding: 11,
                    cornerRadius: 999,
                    buttonBackgroundColor: $r('app.color.color_brand_container'),
                    buttonBorderColor: $r('app.color.accent_blue_border'),
                    clickAction: () => {
                      void this.appendImages()
                    }
                  })
                }
                .width('100%')
                .alignItems(VerticalAlign.Center)

                if (this.event.images.length > 0) {
                  Grid() {
                    ForEach(this.event.images, (img: EventImageItem, idx: number) => {
                      GridItem() {
                        Column({ space: 4 }) {
                          Stack({ alignContent: Alignment.TopEnd }) {
                            Image(MediaUrlHelper.resolveDisplayUrl(img.thumb_url))
                              .width('100%')
                              .height(104)
                              .objectFit(ImageFit.Cover)
                              .borderRadius(12)
                              .onClick(() => {
                                this.appState.openImageLightbox(this.event!.images, idx)
                              })
                            Button({ type: ButtonType.Circle }) {
                              SymbolGlyph($r('sys.symbol.xmark')).fontSize(11).fontColor(['#FFFFFF'])
                            }
                            .width(24)
                            .height(24)
                            .backgroundColor('rgba(0,0,0,0.58)')
                            .margin(4)
                            .onClick(() => {
                              void this.removeImage(img.id)
                            })
                          }
                          .width('100%')
                          .height(104)

                          if (this.event!.images.length > 1) {
                            Row({ space: 4 }) {
                              Button('←')
                                .layoutWeight(1)
                                .height(24)
                                .fontSize(11)
                                .borderRadius(8)
                                .border({ width: 1, color: $r('app.color.color_outline') })
                                .enabled(idx > 0)
                                .backgroundColor($r('app.color.bg_subtle'))
                                .fontColor($r('app.color.color_text_secondary'))
                                .onClick(() => {
                                  void this.moveImageOrder(idx, -1)
                                })
                              Button('→')
                                .layoutWeight(1)
                                .height(24)
                                .fontSize(11)
                                .borderRadius(8)
                                .border({ width: 1, color: $r('app.color.color_outline') })
                                .enabled(idx < this.event!.images.length - 1)
                                .backgroundColor($r('app.color.bg_subtle'))
                                .fontColor($r('app.color.color_text_secondary'))
                                .onClick(() => {
                                  void this.moveImageOrder(idx, 1)
                                })
                            }
                            .width('100%')
                          }
                        }
                        .width('100%')
                      }
                    }, (img: EventImageItem) => `${img.id}_${img.sort_order}`)
                  }
                  .columnsTemplate('1fr 1fr 1fr')
                  .columnsGap(8)
                  .rowsGap(8)
                  .width('100%')
                }
              }
              .width('100%')
              .padding(16)
              .borderRadius(20)
              .backgroundColor($r('app.color.color_bg'))
              .border({ width: 1, color: $r('app.color.color_outline') })

              // Audio Attachments (Add / Record / Play / Delete)
              Column({ space: 10 }) {
                Row({ space: 8 }) {
                  Text(`语音附件 (${this.event.audios.length})`)
                    .fontSize(14)
                    .fontWeight(FontWeight.Bold)
                    .fontColor($r('app.color.color_text_primary'))
                    .layoutWeight(1)

                  FlyButton({
                    text: this.isRecordingExtra ? `停止 (${DateTimeUtil.formatDuration(this.extraRecSec)})` : '录音',
                    leadingSymbol: $r('sys.symbol.mic'),
                    leadingSymbolSize: 12,
                    leadingSymbolColor: this.isRecordingExtra ? '#FFFFFF' : $r('app.color.color_icon_secondary'),
                    textColor: this.isRecordingExtra ? '#FFFFFF' : $r('app.color.color_text_primary'),
                    textFontSize: 12,
                    buttonHeight: 30,
                    horizontalPadding: 11,
                    cornerRadius: 999,
                    buttonBackgroundColor: this.isRecordingExtra
                      ? $r('app.color.color_error')
                      : $r('app.color.fly_button_bg'),
                    buttonBorderColor: this.isRecordingExtra
                      ? $r('app.color.color_error')
                      : $r('app.color.fly_button_border'),
                    clickAction: () => {
                      void this.toggleExtraRecording()
                    }
                  })

                  FlyButton({
                    text: '音频',
                    leadingSymbol: $r('sys.symbol.plus'),
                    leadingSymbolSize: 12,
                    leadingSymbolColor: $r('app.color.color_on_brand_container'),
                    textColor: $r('app.color.color_on_brand_container'),
                    textFontSize: 12,
                    buttonHeight: 30,
                    horizontalPadding: 11,
                    cornerRadius: 999,
                    buttonBackgroundColor: $r('app.color.color_brand_container'),
                    buttonBorderColor: $r('app.color.accent_blue_border'),
                    clickAction: () => {
                      void this.appendAudioFile()
                    }
                  })
                }
                .width('100%')
                .alignItems(VerticalAlign.Center)

                ForEach(this.event.audios, (aud: EventAudioItem) => {
                  AudioInlinePlayer({
                    audioId: aud.id,
                    title: aud.original_filename || '语音附件',
                    sourceUrlOrPath: aud.audio_url,
                    durationSeconds: aud.duration_seconds,
                    isLocalFile: false,
                    profileId: this.appState.activeProfile?.profileId ?? '',
                    showDelete: true,
                    onDelete: () => {
                      void this.removeAudio(aud.id)
                    }
                  })
                }, (aud: EventAudioItem) => aud.id)
              }
              .width('100%')
              .padding(16)
              .borderRadius(20)
              .backgroundColor($r('app.color.color_bg'))
              .border({ width: 1, color: $r('app.color.color_outline') })
            }
            .width('100%')
            .padding({
              top: this.getTopAvoid() + AppConstants.MINI_TITLE_BAR_HEIGHT + 10,
              bottom: this.getBottomAvoid() + 36,
              left: 16,
              right: 16
            })
          }
          .scrollBar(BarState.Off)
          .align(Alignment.TopStart)
          .width('100%')
          .height('100%')
          .backgroundColor($r('app.color.color_page_bg'))
        }

        Row().width(0).height(0).bindSheet($$this.showBookMoveSheet, this.buildBookMoveSheet(), {
          detents: [SheetSize.MEDIUM],
          dragBar: true,
          showClose: false,
          backgroundColor: $r('app.color.color_page_bg'),
          onDisappear: () => {
            this.showBookMoveSheet = false
          }
        })

        Row().width(0).height(0).bindSheet($$this.showTagPickSheet, this.buildTagPickSheet(), {
          detents: [SheetSize.MEDIUM],
          dragBar: true,
          showClose: false,
          backgroundColor: $r('app.color.color_page_bg'),
          onDisappear: () => {
            this.showTagPickSheet = false
          }
        })

        Row().width(0).height(0).bindSheet($$this.showTodoEditor, this.buildTodoEditorSheet(), {
          detents: [SheetSize.MEDIUM, SheetSize.LARGE],
          dragBar: true,
          showClose: false,
          backgroundColor: $r('app.color.color_page_bg'),
          onDisappear: () => {
            this.showTodoEditor = false
            this.editingTodo = undefined
          }
        })

        if (this.showAnalyzePanel) {
          this.buildAnalyzePanel()
        }

        if (this.showConvertPanel) {
          this.buildConvertPanel()
        }

        if (this.showDeletePanel && this.event) {
          DeleteEventConfirmPanel({
            eventTitle: this.event.title || this.event.note.substring(0, 20),
            todoCount: this.isNoteEntry() ? 0 : this.event.todos.length,
            onCancel: () => {
              this.showDeletePanel = false
            },
            onConfirm: (deleteTodos: boolean) => {
              void this.confirmDeleteEvent(deleteTodos)
            }
          })
        }
      }
      .width('100%')
      .height('100%')
    }
  }
}
