import { common } from '@kit.AbilityKit'
import { pasteboard } from '@kit.BasicServicesKit'
import { camera, cameraPicker } from '@kit.CameraKit'
import { picker } from '@kit.CoreFileKit'
import { photoAccessHelper } from '@kit.MediaLibraryKit'
import { HdsNavigationMenuItemOptions } from '@kit.UIDesignKit'
import { SegmentButtonV2Items } from '@kit.ArkUI'
import { AudioInlinePlayer } from '../components/AudioInlinePlayer'
import { FlyMarkdownView } from '../components/FlyMarkdownView'
import { FlyGlassActionButton, FlyGlassActionButtonType, FlyGlassCloseButton } from '../designsystem/FlyGlassButton'
import { FlyImmersiveGlassPanel } from '../designsystem/FlyImmersiveGlassPanel'
import { FlySegmentedSelector, FlySegmentedSelectorParams } from '../designsystem/FlySegmentedSelector'
import { ImmersiveNavPage } from '../designsystem/ImmersiveNavPage'
import { LuminousChip } from '../designsystem/LuminousChip'
import { FlyTodoRdbStore } from '../database/FlyTodoRdbStore'
import { M4aAudioRecorder } from '../media/M4aAudioRecorder'
import { SandboxFileManager } from '../media/SandboxFileManager'
import { EventBookItem, LlmProviderOption, TagItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { ComposerRouteParam, DraftAttachment, DraftEvent, DraftStatus } from '../model/LocalModels'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { MediaUrlHelper } from '../network/MediaUrlHelper'
import { AppStateStore } from '../services/AppStateStore'
import { DraftUploadScheduler } from '../services/DraftUploadScheduler'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { HapticUtil } from '../utils/HapticUtil'

@ComponentV2
export struct UnifiedComposerPage {
  @Param routeParam: ComposerRouteParam = { bookId: '', draftId: '', initialAction: 'note', entryType: 'event' }
  @Param onDismiss: () => void = () => {}

  @Local private draftId: string = DateTimeUtil.generateUuid()
  @Local private clientRequestId: string = DateTimeUtil.generateUuid()
  @Local private selectedBookId: string = ''
  @Local private entryType: string = 'event' // 'event' | 'note'
  @Local private title: string = ''
  @Local private note: string = ''
  @Local private editorModeIndex: number = 0 // 0=edit, 1=preview
  @Local private saveMode: string = 'ai'
  @Local private selectedProviderId: string = ''
  @Local private selectedTagIds: string[] = []
  @Local private newTags: string[] = []
  @Local private bookTags: TagItem[] = []
  @Local private attachments: DraftAttachment[] = []

  @Local private isRecording: boolean = false
  @Local private recordSeconds: number = 0
  @Local private recordAmplitude: number = 0.2

  @Local private showBookSheet: boolean = false
  @Local private showTagSheet: boolean = false
  @Local private showModelSheet: boolean = false
  @Local private showPhotoSourceSheet: boolean = false
  @Local private showLeaveConfirm: boolean = false
  @Local private newTagInput: string = ''
  @Local private submitting: boolean = false

  private readonly appState: AppStateStore = AppStateStore.getInstance()
  private readonly scroller: Scroller = new Scroller()
  private readonly recorder: M4aAudioRecorder = new M4aAudioRecorder()

  private getTopAvoid(): number {
    return AppStorage.get<number>(AppConstants.TOP_AVOID_HEIGHT) ?? 0
  }

  private getBottomAvoid(): number {
    return AppStorage.get<number>(AppConstants.BOTTOM_AVOID_HEIGHT) ?? 0
  }

  private getMaxImages(): number {
    return this.appState.systemInfo?.max_images_per_event || AppConstants.DEFAULT_MAX_IMAGES
  }

  private hasDefaultLlm(): boolean {
    return this.appState.systemInfo?.has_default_llm === true || this.appState.llmOptions.length > 0
  }

  private getImageAttachments(): DraftAttachment[] {
    const out: DraftAttachment[] = []
    for (let i = 0; i < this.attachments.length; i++) {
      if (this.attachments[i].type === 'image') {
        out.push(this.attachments[i])
      }
    }
    return out
  }

  private getAudioAttachments(): DraftAttachment[] {
    const out: DraftAttachment[] = []
    for (let i = 0; i < this.attachments.length; i++) {
      if (this.attachments[i].type === 'audio') {
        out.push(this.attachments[i])
      }
    }
    return out
  }

  private getSelectedBook(): EventBookItem | undefined {
    for (let i = 0; i < this.appState.books.length; i++) {
      if (this.appState.books[i].id === this.selectedBookId) {
        return this.appState.books[i]
      }
    }
    return undefined
  }

  private getSelectedBookName(): string {
    const book = this.getSelectedBook()
    return book ? book.name : '默认事件簿'
  }

  private getBookCoverUrl(book?: EventBookItem): string {
    if (!book) {
      return ''
    }
    return MediaUrlHelper.resolveBookCoverUrl(book.cover_thumb_url, book.cover_url, book.updated_at)
  }

  private getSelectedModelName(): string {
    if (!this.selectedProviderId) {
      return '默认模型'
    }
    for (let i = 0; i < this.appState.llmOptions.length; i++) {
      if (this.appState.llmOptions[i].id === this.selectedProviderId) {
        return this.appState.llmOptions[i].name
      }
    }
    return '默认模型'
  }

  private hasContent(): boolean {
    return this.title.trim().length > 0 || this.note.trim().length > 0 || this.attachments.length > 0
  }

  aboutToAppear(): void {
    this.selectedBookId = this.routeParam.bookId || this.appState.activeBookId || this.appState.activeProfile?.defaultBookId || ''
    this.entryType = this.routeParam.entryType === 'note' ? 'note' : 'event'
    this.saveMode = this.hasDefaultLlm() ? 'ai' : 'raw'
    void this.initComposer()
  }

  aboutToDisappear(): void {
    if (this.isRecording) {
      void this.recorder.cancel()
    }
  }

  private async initComposer(): Promise<void> {
    if (this.routeParam.draftId) {
      const existing = await FlyTodoRdbStore.getInstance().getDraftById(this.routeParam.draftId)
      if (existing) {
        this.draftId = existing.draftId
        this.clientRequestId = existing.clientRequestId
        this.selectedBookId = existing.bookId || this.selectedBookId
        this.title = existing.title
        this.note = existing.note
        this.saveMode = existing.saveMode || this.saveMode
        this.entryType = existing.entryType === 'note' ? 'note' : 'event'
        this.selectedProviderId = existing.providerId
        this.selectedTagIds = existing.tagIds.slice()
        this.newTags = existing.newTags.slice()
        this.attachments = existing.attachments.slice()
      }
    }
    await this.loadTagsForBook(this.selectedBookId)

    // Auto-trigger camera/photo or live audio recording when launched from "+" quick capture
    if (this.routeParam.initialAction === 'camera') {
      setTimeout((): void => {
        this.showPhotoSourceSheet = true
      }, 220)
    } else if (this.routeParam.initialAction === 'audio') {
      setTimeout((): void => {
        void this.startRecording()
      }, 240)
    }
  }

  private async loadTagsForBook(bookId: string): Promise<void> {
    if (!bookId) {
      return
    }
    try {
      this.bookTags = await FlyTodoApiClient.getInstance().listBookTags(bookId)
    } catch (_) {
      this.bookTags = this.appState.bookTags.slice()
    }
  }

  private buildEditorModeSegment(): FlySegmentedSelectorParams {
    const p = new FlySegmentedSelectorParams()
    p.items = new SegmentButtonV2Items([{ text: '编辑' }, { text: '预览' }])
    p.selectedIndex = this.editorModeIndex
    p.width = 128
    p.onSelect = (idx: number): void => {
      this.editorModeIndex = idx
    }
    return p
  }

  private async takePhotoWithCamera(): Promise<void> {
    const remaining = this.getMaxImages() - this.getImageAttachments().length
    if (remaining <= 0) {
      this.appState.showToast(`最多附加 ${this.getMaxImages()} 张图片`)
      return
    }
    try {
      const ctx = this.getUIContext().getHostContext() as common.UIAbilityContext
      const profile: cameraPicker.PickerProfile = {
        cameraPosition: camera.CameraPosition.CAMERA_POSITION_BACK
      }
      const res = await cameraPicker.pick(ctx, [cameraPicker.PickerMediaType.PHOTO], profile)
      if (res.resultCode === 0 && res.resultUri) {
        const copied = SandboxFileManager.copyUriToDraftSandbox(
          res.resultUri,
          this.draftId,
          'image',
          this.attachments.length
        )
        if (copied) {
          const next = this.attachments.slice()
          next.push(copied)
          this.attachments = next
          HapticUtil.soft()
        }
      }
    } catch (_) {
      this.appState.showToast('未能拉起系统相机')
    }
  }

  private async pickPhotosFromGallery(): Promise<void> {
    const remaining = this.getMaxImages() - this.getImageAttachments().length
    if (remaining <= 0) {
      this.appState.showToast(`最多附加 ${this.getMaxImages()} 张图片`)
      return
    }
    try {
      const photoPicker = new photoAccessHelper.PhotoViewPicker()
      const opts = new photoAccessHelper.PhotoSelectOptions()
      opts.MIMEType = photoAccessHelper.PhotoViewMIMETypes.IMAGE_TYPE
      opts.maxSelectNumber = remaining
      const res = await photoPicker.select(opts)
      if (res.photoUris && res.photoUris.length > 0) {
        const next = this.attachments.slice()
        for (let i = 0; i < res.photoUris.length; i++) {
          const copied = SandboxFileManager.copyUriToDraftSandbox(
            res.photoUris[i],
            this.draftId,
            'image',
            next.length
          )
          if (copied) {
            next.push(copied)
          }
        }
        this.attachments = next
        HapticUtil.soft()
      }
    } catch (_) {
      this.appState.showToast('未选择图片')
    }
  }

  private async pickAudioDocument(): Promise<void> {
    const remaining = AppConstants.DEFAULT_MAX_AUDIOS - this.getAudioAttachments().length
    if (remaining <= 0) {
      this.appState.showToast('单个事件最多附加 5 段音频')
      return
    }
    try {
      const ctx = this.getUIContext().getHostContext() as common.UIAbilityContext
      const docPicker = new picker.DocumentViewPicker(ctx)
      const opts = new picker.DocumentSelectOptions()
      opts.maxSelectNumber = remaining
      opts.fileSuffixFilters = ['.m4a', '.mp3', '.wav', '.aac', '.ogg', '.opus', '.flac', '.amr']
      const uris = await docPicker.select(opts)
      if (uris && uris.length > 0) {
        const next = this.attachments.slice()
        for (let i = 0; i < uris.length; i++) {
          const copied = SandboxFileManager.copyUriToDraftSandbox(uris[i], this.draftId, 'audio', next.length)
          if (copied) {
            next.push(copied)
          }
        }
        this.attachments = next
        HapticUtil.soft()
      }
    } catch (_) {
    }
  }

  private async startRecording(): Promise<void> {
    if (this.getAudioAttachments().length >= AppConstants.DEFAULT_MAX_AUDIOS) {
      this.appState.showToast('单个事件最多附加 5 段音频')
      return
    }
    const ctx = this.getUIContext().getHostContext() as common.UIAbilityContext
    const granted = await this.recorder.ensureMicPermission(ctx)
    if (!granted) {
      this.appState.showToast('请先授予麦克风权限以录制语音')
      return
    }
    HapticUtil.hard()
    this.recordSeconds = 0
    this.recordAmplitude = 0.2
    const ok = await this.recorder.start(this.draftId, {
      onTick: (sec: number, amp: number): void => {
        this.recordSeconds = sec
        this.recordAmplitude = amp
      }
    })
    this.isRecording = ok
    if (!ok) {
      this.appState.showToast('启动录音失败')
    }
  }

  private async stopRecording(): Promise<void> {
    const att = await this.recorder.stop(this.attachments.length)
    this.isRecording = false
    if (att) {
      const next = this.attachments.slice()
      next.push(att)
      this.attachments = next
      HapticUtil.click()
      this.appState.showToast(`已录制 ${DateTimeUtil.formatDuration(att.durationSeconds)}`)
    }
  }

  private async cancelRecording(): Promise<void> {
    await this.recorder.cancel()
    this.isRecording = false
  }

  private async pasteFromClipboard(): Promise<void> {
    try {
      const sysPb = pasteboard.getSystemPasteboard()
      const data = await sysPb.getData()
      const plain = data.getPrimaryText()
      if (plain && plain.trim().length > 0) {
        this.note = this.note.length > 0 ? `${this.note}\n${plain}` : plain
        HapticUtil.soft()
        this.appState.showToast('已粘贴剪贴板文字')
        return
      }
      this.appState.showToast('剪贴板暂无可粘贴的文字')
    } catch (_) {
      this.appState.showToast('读取剪贴板失败')
    }
  }

  private removeAttachment(attId: string): void {
    const next: DraftAttachment[] = []
    for (let i = 0; i < this.attachments.length; i++) {
      if (this.attachments[i].id === attId) {
        SandboxFileManager.deleteFileQuietly(this.attachments[i].sandboxPath)
      } else {
        next.push(this.attachments[i])
      }
    }
    this.attachments = next
  }

  private buildDraft(status: string): DraftEvent {
    const profileId = this.appState.activeProfile?.profileId ?? ''
    const now = Date.now()
    return {
      draftId: this.draftId,
      profileId: profileId,
      clientRequestId: this.clientRequestId,
      bookId: this.selectedBookId,
      title: this.title.trim(),
      note: this.note.trim(),
      saveMode: this.saveMode,
      entryType: this.entryType,
      providerId: this.saveMode === 'ai' ? this.selectedProviderId : '',
      tagIds: this.selectedTagIds.slice(),
      newTags: this.newTags.slice(),
      source: 'harmony_app',
      attachments: this.attachments.slice(),
      status: status,
      retryCount: 0,
      lastError: '',
      createdAt: now,
      updatedAt: now
    }
  }

  private async submitEvent(immediateUpload: boolean): Promise<void> {
    if (this.isRecording) {
      await this.stopRecording()
    }
    if (!this.hasContent()) {
      HapticUtil.sharp()
      this.appState.showToast('请至少输入文字、附加图片或录制语音')
      return
    }
    this.submitting = true
    try {
      const draft = this.buildDraft(immediateUpload ? DraftStatus.QUEUED : DraftStatus.LOCAL_DRAFT)
      await DraftUploadScheduler.getInstance().enqueueDraft(draft, immediateUpload)
      HapticUtil.click()
      this.appState.showToast(immediateUpload ? '已提交，正在后台同步上传…' : '已保存至离线草稿箱')
      this.onDismiss()
    } finally {
      this.submitting = false
    }
  }

  private buildMenuItems(): Array<HdsNavigationMenuItemOptions> {
    return [
      {
        content: {
          label: this.saveMode === 'ai' ? 'AI 保存' : '保存',
          icon: $r('sys.symbol.checkmark'),
          isEnabled: !this.submitting,
          action: () => {
            void this.submitEvent(true)
          }
        }
      }
    ]
  }

  @Builder
  private buildPhotoSourceSheet() {
    Column({ space: 12 }) {
      Text('添加图片附件')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .width('100%')
      Text(`当前还可添加 ${Math.max(0, this.getMaxImages() - this.getImageAttachments().length)} 张（上限 ${this.getMaxImages()} 张）`)
        .fontSize(12.5)
        .fontColor($r('app.color.color_text_tertiary'))
        .width('100%')

      FlyGlassActionButton({
        text: '📷 立即拍照',
        buttonType: FlyGlassActionButtonType.Primary,
        clickAction: () => {
          this.showPhotoSourceSheet = false
          void this.takePhotoWithCamera()
        }
      })
      FlyGlassActionButton({
        text: '🖼️ 从相册多选图片',
        buttonType: FlyGlassActionButtonType.Secondary,
        clickAction: () => {
          this.showPhotoSourceSheet = false
          void this.pickPhotosFromGallery()
        }
      })
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 28 })
    .backgroundColor($r('app.color.color_page_bg'))
  }

  @Builder
  private buildBookSelectSheet() {
    Column({ space: 10 }) {
      Text('选择目标事件簿')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .width('100%')
      ForEach(this.appState.books, (book: EventBookItem) => {
        Row({ space: 10 }) {
          if (this.getBookCoverUrl(book).length > 0) {
            Image(this.getBookCoverUrl(book))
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
          Text(book.name)
            .fontSize(15)
            .fontColor($r('app.color.color_text_primary'))
            .layoutWeight(1)
          if (book.id === this.selectedBookId) {
            SymbolGlyph($r('sys.symbol.checkmark')).fontSize(18).fontColor([$r('app.color.color_brand')])
          }
        }
        .width('100%')
        .padding(14)
        .borderRadius(14)
        .backgroundColor($r('app.color.color_bg'))
        .border({
          width: book.id === this.selectedBookId ? 1.5 : 1,
          color: book.id === this.selectedBookId ? $r('app.color.color_brand') : $r('app.color.color_outline')
        })
        .alignItems(VerticalAlign.Center)
        .onClick(() => {
          this.selectedBookId = book.id
          this.selectedTagIds = []
          this.showBookSheet = false
          void this.loadTagsForBook(book.id)
        })
      }, (b: EventBookItem) => `${b.id}_${b.updated_at}_${b.id === this.selectedBookId}`)
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 28 })
    .backgroundColor($r('app.color.color_page_bg'))
  }

  @Builder
  private buildModelSelectSheet() {
    Column({ space: 10 }) {
      Text('选择 AI 分析模型')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .width('100%')
      Row() {
        Text('系统默认模型')
          .fontSize(15)
          .fontColor($r('app.color.color_text_primary'))
          .layoutWeight(1)
        if (!this.selectedProviderId) {
          SymbolGlyph($r('sys.symbol.checkmark')).fontSize(18).fontColor([$r('app.color.color_brand')])
        }
      }
      .width('100%')
      .padding(14)
      .borderRadius(14)
      .backgroundColor($r('app.color.color_bg'))
      .onClick(() => {
        this.selectedProviderId = ''
        this.showModelSheet = false
      })
      ForEach(this.appState.llmOptions, (opt: LlmProviderOption) => {
        Row() {
          Column({ space: 2 }) {
            Text(opt.name).fontSize(15).fontColor($r('app.color.color_text_primary'))
            Text(opt.model_name).fontSize(12).fontColor($r('app.color.color_text_tertiary'))
          }
          .alignItems(HorizontalAlign.Start)
          .layoutWeight(1)
          if (this.selectedProviderId === opt.id) {
            SymbolGlyph($r('sys.symbol.checkmark')).fontSize(18).fontColor([$r('app.color.color_brand')])
          }
        }
        .width('100%')
        .padding(14)
        .borderRadius(14)
        .backgroundColor($r('app.color.color_bg'))
        .onClick(() => {
          this.selectedProviderId = opt.id
          this.showModelSheet = false
        })
      }, (o: LlmProviderOption) => o.id)
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 28 })
    .backgroundColor($r('app.color.color_page_bg'))
  }

  @Builder
  private buildTagSelectSheet() {
    Column({ space: 12 }) {
      Text('选择或新建标签')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .width('100%')

      Row({ space: 8 }) {
        TextInput({ placeholder: '输入新标签名', text: this.newTagInput })
          .layoutWeight(1)
          .height(40)
          .borderRadius(12)
          .backgroundColor($r('app.color.color_bg'))
          .fontColor($r('app.color.color_text_primary'))
          .onChange((v: string): void => {
            this.newTagInput = v
          })
          .onSubmit(() => {
            const t = this.newTagInput.trim()
            if (t && this.newTags.indexOf(t) < 0) {
              const next = this.newTags.slice()
              next.push(t)
              this.newTags = next
            }
            this.newTagInput = ''
          })
        Button('添加')
          .height(40)
          .backgroundColor($r('app.color.color_brand'))
          .fontColor('#FFFFFF')
          .borderRadius(12)
          .onClick(() => {
            const t = this.newTagInput.trim()
            if (t && this.newTags.indexOf(t) < 0) {
              const next = this.newTags.slice()
              next.push(t)
              this.newTags = next
            }
            this.newTagInput = ''
          })
      }
      .width('100%')

      Flex({ wrap: FlexWrap.Wrap }) {
        ForEach(this.bookTags, (tag: TagItem) => {
          Row({ space: 5 }) {
            Circle({ width: 7, height: 7 }).fill(tag.color || '#0A59F7')
            Text(tag.name)
              .fontSize(13)
              .fontColor(this.selectedTagIds.indexOf(tag.id) >= 0
                ? $r('app.color.color_on_brand_container')
                : $r('app.color.color_text_primary'))
          }
          .padding({ left: 10, right: 12, top: 6, bottom: 6 })
          .borderRadius(999)
          .backgroundColor(this.selectedTagIds.indexOf(tag.id) >= 0
            ? $r('app.color.color_brand_container')
            : $r('app.color.color_bg'))
          .border({
            width: 1,
            color: this.selectedTagIds.indexOf(tag.id) >= 0 ? $r('app.color.color_brand') : $r('app.color.color_divider')
          })
          .margin({ right: 8, bottom: 8 })
          .onClick(() => {
            const next = this.selectedTagIds.slice()
            const idx = next.indexOf(tag.id)
            if (idx >= 0) {
              next.splice(idx, 1)
            } else {
              next.push(tag.id)
            }
            this.selectedTagIds = next
          })
        }, (t: TagItem) => `${t.id}_${this.selectedTagIds.indexOf(t.id) >= 0}`)

        ForEach(this.newTags, (name: string) => {
          Row({ space: 5 }) {
            Text(`#${name}`).fontSize(13).fontColor($r('app.color.color_on_brand_container'))
            SymbolGlyph($r('sys.symbol.xmark')).fontSize(11).fontColor([$r('app.color.color_brand')])
          }
          .padding({ left: 10, right: 10, top: 6, bottom: 6 })
          .borderRadius(999)
          .backgroundColor($r('app.color.color_brand_container'))
          .margin({ right: 8, bottom: 8 })
          .onClick(() => {
            const next = this.newTags.slice()
            const idx = next.indexOf(name)
            if (idx >= 0) {
              next.splice(idx, 1)
            }
            this.newTags = next
          })
        }, (n: string) => `new_${n}`)
      }
      .width('100%')
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 28 })
    .backgroundColor($r('app.color.color_page_bg'))
  }

  @Builder
  private buildLeaveConfirmBody() {
    Column({ space: 12 }) {
      Text('保留当前编辑内容？')
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .width('100%')
      Text('您可以将内容暂存到本地离线草稿箱，稍后继续完善或联网提交。')
        .fontSize(14)
        .fontColor($r('app.color.color_text_secondary'))
        .width('100%')
      FlyGlassActionButton({
        text: '存入离线草稿箱',
        buttonType: FlyGlassActionButtonType.Primary,
        clickAction: () => {
          this.showLeaveConfirm = false
          void this.submitEvent(false)
        }
      })
      FlyGlassActionButton({
        text: '放弃修改并离开',
        buttonType: FlyGlassActionButtonType.Danger,
        clickAction: () => {
          this.showLeaveConfirm = false
          if (!this.routeParam.draftId) {
            SandboxFileManager.cleanupDraftDir(this.draftId)
          }
          this.onDismiss()
        }
      })
      FlyGlassActionButton({
        text: '继续编辑',
        buttonType: FlyGlassActionButtonType.Secondary,
        clickAction: () => {
          this.showLeaveConfirm = false
        }
      })
    }
    .width('100%')
  }

  build() {
    ImmersiveNavPage({
      title: this.routeParam.draftId ? '编辑草稿' : (this.entryType === 'note' ? '新建笔记' : '新建事件'),
      scroller: this.scroller,
      menuItems: this.buildMenuItems(),
      navOnBackPressed: (): boolean => {
        if (this.hasContent() && !this.submitting) {
          this.showLeaveConfirm = true
          return true
        }
        return false
      }
    }) {
      Stack({ alignContent: Alignment.Center }) {
        Column() {
          Scroll(this.scroller) {
            Column({ space: 12 }) {
              // Entry type (事件 / 笔记) & Editor mode bar
              Row({ space: 8 }) {
                Row({ space: 8 }) {
                  Row() {
                    LuminousChip({
                      chipHeight: 32,
                      horizontalPadding: 12,
                      luminousSurfaceColor: this.entryType !== 'note'
                        ? $r('app.color.color_brand')
                        : $r('app.color.luminous_chip_bg'),
                      luminousBorderColor: this.entryType !== 'note'
                        ? $r('app.color.color_brand')
                        : $r('app.color.luminous_chip_border')
                    }) {
                      Row({ space: 5 }) {
                        SymbolGlyph($r('sys.symbol.bookmark_fill'))
                          .fontSize(12.5)
                          .fontColor([this.entryType !== 'note'
                            ? $r('app.color.color_text_on_brand')
                            : $r('app.color.color_icon_secondary')])
                        Text('事件')
                          .fontSize(12.5)
                          .fontWeight(this.entryType !== 'note' ? FontWeight.Bold : FontWeight.Medium)
                          .fontColor(this.entryType !== 'note'
                            ? $r('app.color.color_text_on_brand')
                            : $r('app.color.color_text_secondary'))
                      }
                      .alignItems(VerticalAlign.Center)
                    }
                  }
                  .onClick(() => {
                    HapticUtil.soft()
                    this.entryType = 'event'
                  })

                  Row() {
                    LuminousChip({
                      chipHeight: 32,
                      horizontalPadding: 12,
                      luminousSurfaceColor: this.entryType === 'note'
                        ? $r('app.color.color_brand')
                        : $r('app.color.luminous_chip_bg'),
                      luminousBorderColor: this.entryType === 'note'
                        ? $r('app.color.color_brand')
                        : $r('app.color.luminous_chip_border')
                    }) {
                      Row({ space: 5 }) {
                        SymbolGlyph($r('sys.symbol.doc_plaintext'))
                          .fontSize(12.5)
                          .fontColor([this.entryType === 'note'
                            ? $r('app.color.color_text_on_brand')
                            : $r('app.color.color_icon_secondary')])
                        Text('笔记')
                          .fontSize(12.5)
                          .fontWeight(this.entryType === 'note' ? FontWeight.Bold : FontWeight.Medium)
                          .fontColor(this.entryType === 'note'
                            ? $r('app.color.color_text_on_brand')
                            : $r('app.color.color_text_secondary'))
                      }
                      .alignItems(VerticalAlign.Center)
                    }
                  }
                  .onClick(() => {
                    HapticUtil.soft()
                    this.entryType = 'note'
                  })
                }
                .alignItems(VerticalAlign.Center)

                Blank()

                FlySegmentedSelector({ params: this.buildEditorModeSegment() })
              }
              .width('100%')
              .alignItems(VerticalAlign.Center)

              // Main Markdown Editor Card
              Column({ space: 10 }) {
                Row() {
                  TextInput({
                    placeholder: this.entryType === 'note'
                      ? '笔记标题（可选，AI 模式可自动归纳）'
                      : '事件标题（可选，AI 模式可自动总结）',
                    text: this.title
                  })
                    .layoutWeight(1)
                    .height(40)
                    .backgroundColor(Color.Transparent)
                    .fontSize(17)
                    .fontWeight(600)
                    .fontColor($r('app.color.color_text_primary'))
                    .placeholderColor($r('app.color.color_text_tertiary'))
                    .maxLength(120)
                    .onChange((v: string): void => {
                      this.title = v
                    })
                }
                .width('100%')

                Divider().strokeWidth(1).color($r('app.color.color_divider'))

                if (this.editorModeIndex === 0) {
                  TextArea({
                    placeholder: '写下事件经过、关键信息或 Markdown 笔记（支持标题、列表、加粗、`行内代码` 与表格），也可拍张照、录段音…',
                    text: this.note
                  })
                    .width('100%')
                    .constraintSize({ minHeight: 190 })
                    .backgroundColor(Color.Transparent)
                    .fontSize(15)
                    .lineHeight(23)
                    .fontColor($r('app.color.color_text_primary'))
                    .placeholderColor($r('app.color.color_text_tertiary'))
                    .maxLength(5000)
                    .onChange((v: string): void => {
                      this.note = v
                    })
                } else {
                  Column() {
                    if (this.note.trim().length > 0) {
                      FlyMarkdownView({ content: this.note })
                    } else {
                      Text('暂无 Markdown 正文可预览')
                        .fontSize(14)
                        .fontColor($r('app.color.color_text_tertiary'))
                        .padding({ top: 32, bottom: 32 })
                    }
                  }
                  .width('100%')
                  .constraintSize({ minHeight: 190 })
                }

                Row() {
                  Text(`${this.note.length} / 5000`)
                    .fontSize(11.5)
                    .fontColor($r('app.color.color_text_tertiary'))
                  Blank()
                  if (this.getImageAttachments().length > 0) {
                    Text(`图片 ${this.getImageAttachments().length}/${this.getMaxImages()}`)
                      .fontSize(11.5)
                      .fontColor($r('app.color.color_brand'))
                      .margin({ right: 8 })
                  }
                  if (this.getAudioAttachments().length > 0) {
                    Text(`语音 ${this.getAudioAttachments().length}/5`)
                      .fontSize(11.5)
                      .fontColor($r('app.color.color_warning'))
                  }
                }
                .width('100%')
              }
              .width('100%')
              .padding(16)
              .borderRadius(20)
              .backgroundColor($r('app.color.color_bg'))
              .border({ width: 1, color: $r('app.color.color_outline') })

              // Live M4A Recording Banner
              if (this.isRecording) {
                Row({ space: 12 }) {
                  Circle({ width: 12, height: 12 })
                    .fill($r('app.color.color_error'))
                  Column({ space: 2 }) {
                    Text(`正在录制 M4A 语音 · ${DateTimeUtil.formatDuration(this.recordSeconds)}`)
                      .fontSize(14)
                      .fontWeight(600)
                      .fontColor($r('app.color.color_error'))
                    Row({ space: 3 }) {
                      ForEach([0.4, 0.7, 1.0, 0.85, 0.6, 0.9, 0.5], (factor: number, i: number) => {
                        Row()
                          .width(4)
                          .height(Math.max(6, Math.round(22 * this.recordAmplitude * factor)))
                          .borderRadius(2)
                          .backgroundColor($r('app.color.color_error'))
                      }, (_f: number, i: number) => `bar_${i}`)
                    }
                    .height(22)
                    .alignItems(VerticalAlign.Center)
                  }
                  .alignItems(HorizontalAlign.Start)
                  .layoutWeight(1)

                  Button('取消')
                    .height(34)
                    .fontSize(12.5)
                    .backgroundColor($r('app.color.color_bg'))
                    .fontColor($r('app.color.color_text_secondary'))
                    .borderRadius(10)
                    .onClick(() => {
                      void this.cancelRecording()
                    })

                  Button('完成')
                    .height(34)
                    .fontSize(12.5)
                    .backgroundColor($r('app.color.color_error'))
                    .fontColor('#FFFFFF')
                    .borderRadius(10)
                    .onClick(() => {
                      void this.stopRecording()
                    })
                }
                .width('100%')
                .padding(14)
                .borderRadius(18)
                .backgroundColor($r('app.color.color_error_container'))
              }

              // Image attachments horizontal strip
              if (this.getImageAttachments().length > 0) {
                Scroll() {
                  Row({ space: 10 }) {
                    ForEach(this.getImageAttachments(), (att: DraftAttachment, idx: number) => {
                      Stack({ alignContent: Alignment.TopEnd }) {
                        Image(`file://${att.sandboxPath}`)
                          .width(92)
                          .height(92)
                          .objectFit(ImageFit.Cover)
                          .borderRadius(14)
                          .onClick(() => {
                            const paths: string[] = []
                            const imgs = this.getImageAttachments()
                            for (let k = 0; k < imgs.length; k++) {
                              paths.push(imgs[k].sandboxPath)
                            }
                            this.appState.openLocalImageLightbox(paths, idx)
                          })

                        Text(`${idx + 1}`)
                          .fontSize(10.5)
                          .fontWeight(FontWeight.Bold)
                          .fontColor('#FFFFFF')
                          .padding({ left: 6, right: 6, top: 2, bottom: 2 })
                          .borderRadius(999)
                          .backgroundColor('rgba(0,0,0,0.55)')
                          .position({ x: 6, y: 6 })

                        Button({ type: ButtonType.Circle }) {
                          SymbolGlyph($r('sys.symbol.xmark'))
                            .fontSize(11)
                            .fontColor(['#FFFFFF'])
                        }
                        .width(24)
                        .height(24)
                        .backgroundColor('rgba(0,0,0,0.6)')
                        .margin(4)
                        .onClick(() => {
                          this.removeAttachment(att.id)
                        })
                      }
                      .width(92)
                      .height(92)
                    }, (att: DraftAttachment) => att.id)
                  }
                }
                .scrollable(ScrollDirection.Horizontal)
                .scrollBar(BarState.Off)
                .align(Alignment.Start)
                .width('100%')
              }

              // Audio attachments list
              if (this.getAudioAttachments().length > 0) {
                Column({ space: 8 }) {
                  ForEach(this.getAudioAttachments(), (att: DraftAttachment) => {
                    AudioInlinePlayer({
                      audioId: att.id,
                      title: att.fileName,
                      sourceUrlOrPath: att.sandboxPath,
                      durationSeconds: att.durationSeconds,
                      isLocalFile: true,
                      showDelete: true,
                      onDelete: () => {
                        this.removeAttachment(att.id)
                      }
                    })
                  }, (att: DraftAttachment) => att.id)
                }
                .width('100%')
              }

              // Property pills bar
              Scroll() {
                Row({ space: 8 }) {
                  // Book selector chip
                  Row() {
                    LuminousChip({
                      chipHeight: 32,
                      horizontalPadding: 11,
                      luminousSurfaceColor: $r('app.color.luminous_chip_bg'),
                      luminousBorderColor: $r('app.color.luminous_chip_border')
                    }) {
                      Row({ space: 6 }) {
                        if (this.getBookCoverUrl(this.getSelectedBook()).length > 0) {
                          Image(this.getBookCoverUrl(this.getSelectedBook()))
                            .width(16)
                            .height(16)
                            .borderRadius(4)
                            .objectFit(ImageFit.Cover)
                        } else {
                          SymbolGlyph($r('sys.symbol.book_pages_fill'))
                            .fontSize(13)
                            .fontColor([$r('app.color.color_brand')])
                        }
                        Text(this.getSelectedBookName())
                          .fontSize(12.5)
                          .fontWeight(FontWeight.Medium)
                          .fontColor($r('app.color.color_text_primary'))
                          .maxLines(1)
                          .textOverflow({ overflow: TextOverflow.Ellipsis })
                        SymbolGlyph($r('sys.symbol.chevron_down'))
                          .fontSize(11)
                          .fontColor([$r('app.color.color_text_tertiary')])
                      }
                      .alignItems(VerticalAlign.Center)
                    }
                  }
                  .onClick(() => {
                    HapticUtil.soft()
                    this.showBookSheet = true
                  })

                  // Save mode chip (AI / Raw)
                  Row() {
                    LuminousChip({
                      chipHeight: 32,
                      horizontalPadding: 11,
                      luminousSurfaceColor: this.saveMode === 'ai'
                        ? $r('app.color.color_brand_container')
                        : $r('app.color.luminous_chip_bg'),
                      luminousBorderColor: this.saveMode === 'ai'
                        ? $r('app.color.accent_blue_border')
                        : $r('app.color.luminous_chip_border')
                    }) {
                      Row({ space: 5 }) {
                        SymbolGlyph(this.saveMode === 'ai'
                          ? $r('sys.symbol.wand_and_stars')
                          : $r('sys.symbol.doc_plaintext'))
                          .fontSize(12.5)
                          .fontColor([this.saveMode === 'ai'
                            ? $r('app.color.color_on_brand_container')
                            : $r('app.color.color_icon_secondary')])
                        Text(this.saveMode === 'ai' ? 'AI 分析保存' : '原样保存')
                          .fontSize(12.5)
                          .fontWeight(FontWeight.Medium)
                          .fontColor(this.saveMode === 'ai'
                            ? $r('app.color.color_on_brand_container')
                            : $r('app.color.color_text_secondary'))
                      }
                      .alignItems(VerticalAlign.Center)
                    }
                  }
                  .onClick(() => {
                    HapticUtil.soft()
                    if (this.saveMode === 'ai') {
                      this.saveMode = 'raw'
                    } else if (this.hasDefaultLlm()) {
                      this.saveMode = 'ai'
                    } else {
                      this.appState.showToast('服务器尚未配置大模型，当前仅支持原样保存')
                    }
                  })

                  // Model chip
                  if (this.saveMode === 'ai' && this.appState.llmOptions.length > 1) {
                    Row() {
                      LuminousChip({
                        chipHeight: 32,
                        horizontalPadding: 11,
                        luminousSurfaceColor: $r('app.color.luminous_chip_bg'),
                        luminousBorderColor: $r('app.color.luminous_chip_border')
                      }) {
                        Row({ space: 4 }) {
                          Text(`模型：${this.getSelectedModelName()}`)
                            .fontSize(12.5)
                            .fontWeight(FontWeight.Medium)
                            .fontColor($r('app.color.color_text_secondary'))
                            .maxLines(1)
                            .textOverflow({ overflow: TextOverflow.Ellipsis })
                          SymbolGlyph($r('sys.symbol.chevron_down'))
                            .fontSize(11)
                            .fontColor([$r('app.color.color_text_tertiary')])
                        }
                        .alignItems(VerticalAlign.Center)
                      }
                    }
                    .onClick(() => {
                      HapticUtil.soft()
                      this.showModelSheet = true
                    })
                  }

                  // Tags chip
                  Row() {
                    LuminousChip({
                      chipHeight: 32,
                      horizontalPadding: 11,
                      luminousSurfaceColor: this.selectedTagIds.length + this.newTags.length > 0
                        ? $r('app.color.color_brand_container')
                        : $r('app.color.luminous_chip_bg'),
                      luminousBorderColor: this.selectedTagIds.length + this.newTags.length > 0
                        ? $r('app.color.accent_blue_border')
                        : $r('app.color.luminous_chip_border')
                    }) {
                      Row({ space: 4 }) {
                        Text('#')
                          .fontSize(13)
                          .fontWeight(FontWeight.Bold)
                          .fontColor($r('app.color.color_brand'))
                        Text(this.selectedTagIds.length + this.newTags.length > 0
                          ? `标签 (${this.selectedTagIds.length + this.newTags.length})`
                          : '添加标签')
                          .fontSize(12.5)
                          .fontWeight(FontWeight.Medium)
                          .fontColor(this.selectedTagIds.length + this.newTags.length > 0
                            ? $r('app.color.color_on_brand_container')
                            : $r('app.color.color_text_primary'))
                      }
                      .alignItems(VerticalAlign.Center)
                    }
                  }
                  .onClick(() => {
                    HapticUtil.soft()
                    this.showTagSheet = true
                  })
                }
                .alignItems(VerticalAlign.Center)
                .padding({ top: 2, bottom: 4 })
              }
              .scrollable(ScrollDirection.Horizontal)
              .scrollBar(BarState.Off)
              .align(Alignment.Start)
              .width('100%')
            }
            .width('100%')
            .padding({
              top: this.getTopAvoid() + AppConstants.MINI_TITLE_BAR_HEIGHT + 10,
              bottom: 16,
              left: 16,
              right: 16
            })
          }
          .layoutWeight(1)
          .align(Alignment.TopStart)
          .scrollBar(BarState.Off)

          // Sticky Bottom Capture Toolbar
          Row({ space: 8 }) {
            FlyGlassCloseButton({
              buttonWidth: 40,
              buttonHeight: 40,
              buttonRadius: 20,
              icon: $r('sys.symbol.camera'),
              iconSize: 18,
              iconColor: $r('app.color.color_text_primary'),
              buttonBackgroundColor: $r('app.color.luminous_chip_bg'),
              buttonBorderColor: $r('app.color.color_outline_strong'),
              buttonBorderWidth: 1,
              backdropBlurRadius: 12,
              clickAction: () => {
                HapticUtil.soft()
                void this.takePhotoWithCamera()
              }
            })

            FlyGlassCloseButton({
              buttonWidth: 40,
              buttonHeight: 40,
              buttonRadius: 20,
              icon: $r('sys.symbol.picture'),
              iconSize: 18,
              iconColor: $r('app.color.color_text_primary'),
              buttonBackgroundColor: $r('app.color.luminous_chip_bg'),
              buttonBorderColor: $r('app.color.color_outline_strong'),
              buttonBorderWidth: 1,
              backdropBlurRadius: 12,
              clickAction: () => {
                HapticUtil.soft()
                void this.pickPhotosFromGallery()
              }
            })

            FlyGlassCloseButton({
              buttonWidth: 40,
              buttonHeight: 40,
              buttonRadius: 20,
              icon: $r('sys.symbol.mic'),
              iconSize: 18,
              iconColor: this.isRecording ? '#FFFFFF' : $r('app.color.color_text_primary'),
              buttonType: this.isRecording ? FlyGlassActionButtonType.Danger : FlyGlassActionButtonType.Secondary,
              buttonBackgroundColor: this.isRecording ? $r('app.color.color_error') : $r('app.color.luminous_chip_bg'),
              buttonBorderColor: this.isRecording ? $r('app.color.color_error') : $r('app.color.color_outline_strong'),
              buttonBorderWidth: 1,
              backdropBlurRadius: 12,
              clickAction: () => {
                if (this.isRecording) {
                  void this.stopRecording()
                } else {
                  void this.startRecording()
                }
              }
            })

            FlyGlassCloseButton({
              buttonWidth: 40,
              buttonHeight: 40,
              buttonRadius: 20,
              icon: $r('sys.symbol.music'),
              iconSize: 18,
              iconColor: $r('app.color.color_text_primary'),
              buttonBackgroundColor: $r('app.color.luminous_chip_bg'),
              buttonBorderColor: $r('app.color.color_outline_strong'),
              buttonBorderWidth: 1,
              backdropBlurRadius: 12,
              clickAction: () => {
                HapticUtil.soft()
                void this.pickAudioDocument()
              }
            })

            FlyGlassCloseButton({
              buttonWidth: 40,
              buttonHeight: 40,
              buttonRadius: 20,
              icon: $r('sys.symbol.doc_filled_on_doc'),
              iconSize: 17,
              iconColor: $r('app.color.color_text_primary'),
              buttonBackgroundColor: $r('app.color.luminous_chip_bg'),
              buttonBorderColor: $r('app.color.color_outline_strong'),
              buttonBorderWidth: 1,
              backdropBlurRadius: 12,
              clickAction: () => {
                HapticUtil.soft()
                void this.pasteFromClipboard()
              }
            })

            Blank()

            Button(this.saveMode === 'ai' ? 'AI 保存' : '保存')
              .height(40)
              .padding({ left: 18, right: 18 })
              .fontSize(14)
              .fontWeight(600)
              .backgroundColor($r('app.color.color_brand'))
              .fontColor($r('app.color.color_text_on_brand'))
              .borderRadius(20)
              .clickEffect({ scale: 0.96, level: ClickEffectLevel.LIGHT })
              .enabled(!this.submitting && this.hasContent())
              .onClick(() => {
                void this.submitEvent(true)
              })
          }
          .width('100%')
          .alignItems(VerticalAlign.Center)
          .padding({
            left: 14,
            right: 14,
            top: 10,
            bottom: this.getBottomAvoid() + 10
          })
          .backgroundColor($r('app.color.color_bg'))
          .border({ width: { top: 1 }, color: $r('app.color.color_outline') })
        }
        .width('100%')
        .height('100%')
        .backgroundColor($r('app.color.color_page_bg'))

        Row().width(0).height(0).bindSheet($$this.showBookSheet, this.buildBookSelectSheet(), {
          detents: [SheetSize.MEDIUM],
          dragBar: true,
          showClose: false,
          backgroundColor: $r('app.color.color_page_bg'),
          onDisappear: () => {
            this.showBookSheet = false
          }
        })

        Row().width(0).height(0).bindSheet($$this.showModelSheet, this.buildModelSelectSheet(), {
          detents: [SheetSize.MEDIUM],
          dragBar: true,
          showClose: false,
          backgroundColor: $r('app.color.color_page_bg'),
          onDisappear: () => {
            this.showModelSheet = false
          }
        })

        Row().width(0).height(0).bindSheet($$this.showTagSheet, this.buildTagSelectSheet(), {
          detents: [SheetSize.MEDIUM],
          dragBar: true,
          showClose: false,
          backgroundColor: $r('app.color.color_page_bg'),
          onDisappear: () => {
            this.showTagSheet = false
          }
        })

        Row().width(0).height(0).bindSheet($$this.showPhotoSourceSheet, this.buildPhotoSourceSheet(), {
          detents: [SheetSize.FIT_CONTENT],
          dragBar: true,
          showClose: false,
          backgroundColor: $r('app.color.color_page_bg'),
          onDisappear: () => {
            this.showPhotoSourceSheet = false
          }
        })

        if (this.showLeaveConfirm) {
          FlyImmersiveGlassPanel({
            onBackdropClick: () => {
              this.showLeaveConfirm = false
            },
            panelContent: () => {
              this.buildLeaveConfirmBody()
            }
          })
        }
      }
      .width('100%')
      .height('100%')
    }
  }
}
