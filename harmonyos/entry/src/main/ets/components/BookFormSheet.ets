import { photoAccessHelper } from '@kit.MediaLibraryKit'
import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { SandboxFileManager } from '../media/SandboxFileManager'
import { EventBookItem, TagItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { PresetTagDraft } from '../model/LocalModels'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { MediaUrlHelper } from '../network/MediaUrlHelper'
import { AppStateStore } from '../services/AppStateStore'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { HapticUtil } from '../utils/HapticUtil'

@Component
export struct BookFormSheet {
  @Prop editingBook?: EventBookItem = undefined
  onSaved: (book: EventBookItem) => void = () => {}
  onDeleted: (bookId: string) => void = () => {}
  onClose: () => void = () => {}

  @State private name: string = ''
  @State private description: string = ''
  @State private coverColor: string = '#0A59F7'
  @State private coverLocalPath: string = ''
  @State private coverRemoteUrl: string = ''
  @State private deleteCoverFlag: boolean = false

  // Preset tags when creating new book
  @State private presetTags: PresetTagDraft[] = []
  // Existing tags when editing book
  @State private existingTags: TagItem[] = []
  @State private tagInputName: string = ''
  @State private tagInputColor: string = '#0A59F7'

  @State private saving: boolean = false
  @State private errorMsg: string = ''
  @State private showDeleteConfirm: boolean = false
  @State private deleteStrategy: string = 'move_to_default'

  aboutToAppear(): void {
    if (this.editingBook) {
      this.name = this.editingBook.name
      this.description = this.editingBook.description || ''
      this.coverColor = this.editingBook.cover_color || '#0A59F7'
      this.coverRemoteUrl = this.editingBook.cover_thumb_url || this.editingBook.cover_url || ''
      void this.loadExistingTags(this.editingBook.id)
    }
  }

  private async loadExistingTags(bookId: string): Promise<void> {
    try {
      this.existingTags = await FlyTodoApiClient.getInstance().listBookTags(bookId)
    } catch (_) {
    }
  }

  private async pickCoverImage(): Promise<void> {
    try {
      const picker = new photoAccessHelper.PhotoViewPicker()
      const opts = new photoAccessHelper.PhotoSelectOptions()
      opts.MIMEType = photoAccessHelper.PhotoViewMIMETypes.IMAGE_TYPE
      opts.maxSelectNumber = 1
      const res = await picker.select(opts)
      if (res.photoUris && res.photoUris.length > 0) {
        const tempId = `cover_${DateTimeUtil.generateUuid()}`
        const copied = SandboxFileManager.copyUriToDraftSandbox(res.photoUris[0], tempId, 'image', 0)
        if (copied) {
          this.coverLocalPath = copied.sandboxPath
          this.deleteCoverFlag = false
        }
      }
    } catch (_) {
    }
  }

  private async addTagAction(): Promise<void> {
    const cleaned = this.tagInputName.trim()
    if (!cleaned) {
      return
    }
    if (this.editingBook) {
      try {
        await FlyTodoApiClient.getInstance().createBookTag(this.editingBook.id, {
          name: cleaned,
          color: this.tagInputColor
        })
        this.tagInputName = ''
        await this.loadExistingTags(this.editingBook.id)
        HapticUtil.soft()
      } catch (err) {
        this.errorMsg = (err as Error).message || '添加标签失败'
      }
    } else {
      let dup = false
      for (let i = 0; i < this.presetTags.length; i++) {
        if (this.presetTags[i].name.toLowerCase() === cleaned.toLowerCase()) {
          dup = true
          break
        }
      }
      if (!dup) {
        const next = this.presetTags.slice()
        next.push({ name: cleaned, color: this.tagInputColor })
        this.presetTags = next
      }
      this.tagInputName = ''
    }
  }

  private async removeExistingTag(tagId: string): Promise<void> {
    if (!this.editingBook) {
      return
    }
    try {
      await FlyTodoApiClient.getInstance().deleteBookTag(this.editingBook.id, tagId)
      await this.loadExistingTags(this.editingBook.id)
    } catch (_) {
    }
  }

  private removePresetTag(index: number): void {
    const next = this.presetTags.slice()
    next.splice(index, 1)
    this.presetTags = next
  }

  private async submit(): Promise<void> {
    const cleanedName = this.name.trim()
    if (!cleanedName) {
      this.errorMsg = '请输入事件簿名称'
      return
    }
    this.saving = true
    this.errorMsg = ''
    try {
      const api = FlyTodoApiClient.getInstance()
      let resultBook: EventBookItem
      if (this.editingBook) {
        resultBook = await api.updateBook(this.editingBook.id, {
          name: cleanedName,
          description: this.description.trim(),
          cover_color: this.coverColor
        })
        if (this.coverLocalPath) {
          resultBook = await api.uploadBookCover(resultBook.id, this.coverLocalPath, 'cover.jpg', 'image/jpeg')
        } else if (this.deleteCoverFlag) {
          resultBook = await api.deleteBookCover(resultBook.id)
        }
      } else {
        resultBook = await api.createBook({
          name: cleanedName,
          description: this.description.trim(),
          cover_color: this.coverColor
        })
        if (this.coverLocalPath) {
          try {
            resultBook = await api.uploadBookCover(resultBook.id, this.coverLocalPath, 'cover.jpg', 'image/jpeg')
          } catch (_) {
          }
        }
        // Batch create preset initial tags for AI reuse
        for (let i = 0; i < this.presetTags.length; i++) {
          const t = this.presetTags[i]
          try {
            await api.createBookTag(resultBook.id, { name: t.name, color: t.color })
          } catch (_) {
          }
        }
      }
      HapticUtil.click()
      this.onSaved(resultBook)
    } catch (err) {
      this.errorMsg = (err as Error).message || '保存失败'
    } finally {
      this.saving = false
    }
  }

  private async confirmDeleteBook(): Promise<void> {
    if (!this.editingBook || this.editingBook.is_default) {
      return
    }
    this.saving = true
    try {
      await FlyTodoApiClient.getInstance().deleteBook(this.editingBook.id, this.deleteStrategy)
      HapticUtil.click()
      AppStateStore.getInstance().showToast('事件簿已删除')
      this.onDeleted(this.editingBook.id)
    } catch (err) {
      this.errorMsg = (err as Error).message || '删除事件簿失败'
    } finally {
      this.saving = false
    }
  }

  build() {
    Scroll() {
      Column({ space: 14 }) {
        // Header
        Row() {
          Text(this.editingBook ? '编辑事件簿' : '新建事件簿')
            .fontSize(18)
            .fontWeight(FontWeight.Bold)
            .fontColor($r('app.color.color_text_primary'))
            .layoutWeight(1)
          Button({ type: ButtonType.Circle }) {
            SymbolGlyph($r('sys.symbol.xmark'))
              .fontSize(16)
              .fontColor([$r('app.color.color_text_secondary')])
          }
          .width(36)
          .height(36)
          .backgroundColor($r('app.color.bg_subtle'))
          .onClick(() => {
            this.onClose()
          })
        }
        .width('100%')

        // Cover preview & color swatches
        Row({ space: 14 }) {
          Stack({ alignContent: Alignment.Center }) {
            if (this.coverLocalPath) {
              Image(`file://${this.coverLocalPath}`)
                .width(72)
                .height(72)
                .objectFit(ImageFit.Cover)
                .borderRadius(16)
            } else if (!this.deleteCoverFlag && this.coverRemoteUrl) {
              Image(MediaUrlHelper.resolveDisplayUrl(this.coverRemoteUrl))
                .width(72)
                .height(72)
                .objectFit(ImageFit.Cover)
                .borderRadius(16)
            } else {
              Column() {
                SymbolGlyph($r('sys.symbol.book_pages_fill'))
                  .fontSize(28)
                  .fontColor(['#FFFFFF'])
              }
              .width(72)
              .height(72)
              .justifyContent(FlexAlign.Center)
              .borderRadius(16)
              .backgroundColor(this.coverColor)
            }
          }
          .width(72)
          .height(72)

          Column({ space: 8 }) {
            Row({ space: 8 }) {
              Button('选择封面图')
                .height(34)
                .fontSize(12.5)
                .backgroundColor($r('app.color.color_bg'))
                .fontColor($r('app.color.color_brand'))
                .border({ width: 1, color: $r('app.color.color_outline'), radius: 10 })
                .onClick(() => {
                  void this.pickCoverImage()
                })
              if (this.coverLocalPath || (!this.deleteCoverFlag && this.coverRemoteUrl)) {
                Button('移除封面')
                  .height(34)
                  .fontSize(12.5)
                  .backgroundColor($r('app.color.color_error_container'))
                  .fontColor($r('app.color.color_error'))
                  .borderRadius(10)
                  .onClick(() => {
                    this.coverLocalPath = ''
                    this.deleteCoverFlag = true
                  })
              }
            }

            Scroll() {
              Row({ space: 8 }) {
                ForEach(AppConstants.PRESET_COLORS, (hex: string) => {
                  Stack({ alignContent: Alignment.Center }) {
                    Circle({ width: 22, height: 22 }).fill(hex)
                    if (this.coverColor.toUpperCase() === hex.toUpperCase()) {
                      SymbolGlyph($r('sys.symbol.checkmark')).fontSize(11).fontColor(['#FFFFFF'])
                    }
                  }
                  .width(28)
                  .height(28)
                  .onClick(() => {
                    this.coverColor = hex
                  })
                }, (hex: string) => hex)
              }
            }
            .scrollable(ScrollDirection.Horizontal)
            .scrollBar(BarState.Off)
            .align(Alignment.Start)
            .width('100%')
          }
          .layoutWeight(1)
          .alignItems(HorizontalAlign.Start)
        }
        .width('100%')

        // Name & Description
        Column({ space: 10 }) {
          TextInput({ placeholder: '事件簿名称（如：工作项目、家庭账单）', text: this.name })
            .height(44)
            .borderRadius(12)
            .backgroundColor($r('app.color.color_bg'))
            .fontColor($r('app.color.color_text_primary'))
            .placeholderColor($r('app.color.color_text_tertiary'))
            .maxLength(64)
            .onChange((v: string): void => {
              this.name = v
            })

          TextArea({ placeholder: '简介说明（可选，帮助自己或 AI 更好理解该事件簿主题）', text: this.description })
            .height(76)
            .borderRadius(12)
            .backgroundColor($r('app.color.color_bg'))
            .fontColor($r('app.color.color_text_primary'))
            .placeholderColor($r('app.color.color_text_tertiary'))
            .maxLength(500)
            .onChange((v: string): void => {
              this.description = v
            })
        }
        .width('100%')

        // Preset / Inline Tags section
        Column({ space: 8 }) {
          Text(this.editingBook ? '事件簿标签' : '预置初始标签（供 AI 优先复用）')
            .fontSize(13.5)
            .fontWeight(600)
            .fontColor($r('app.color.color_text_primary'))
            .width('100%')

          Row({ space: 8 }) {
            TextInput({ placeholder: '输入标签名并添加', text: this.tagInputName })
              .layoutWeight(1)
              .height(38)
              .borderRadius(10)
              .backgroundColor($r('app.color.color_bg'))
              .fontColor($r('app.color.color_text_primary'))
              .onChange((v: string): void => {
                this.tagInputName = v
              })
              .onSubmit(() => {
                void this.addTagAction()
              })
            Button('添加')
              .height(38)
              .fontSize(13)
              .backgroundColor($r('app.color.color_brand_container'))
              .fontColor($r('app.color.color_on_brand_container'))
              .borderRadius(10)
              .onClick(() => {
                void this.addTagAction()
              })
          }
          .width('100%')

          if (this.editingBook) {
            if (this.existingTags.length > 0) {
              Flex({ wrap: FlexWrap.Wrap }) {
                ForEach(this.existingTags, (tag: TagItem) => {
                  Row({ space: 5 }) {
                    Circle({ width: 7, height: 7 }).fill(tag.color || '#0A59F7')
                    Text(tag.name).fontSize(12.5).fontColor($r('app.color.color_text_primary'))
                    SymbolGlyph($r('sys.symbol.xmark'))
                      .fontSize(11)
                      .fontColor([$r('app.color.color_text_tertiary')])
                      .onClick(() => {
                        void this.removeExistingTag(tag.id)
                      })
                  }
                  .padding({ left: 10, right: 8, top: 5, bottom: 5 })
                  .borderRadius(999)
                  .backgroundColor($r('app.color.color_bg'))
                  .border({ width: 1, color: $r('app.color.color_divider') })
                  .margin({ right: 6, bottom: 6 })
                }, (tag: TagItem) => tag.id)
              }
              .width('100%')
            }
          } else if (this.presetTags.length > 0) {
            Flex({ wrap: FlexWrap.Wrap }) {
              ForEach(this.presetTags, (t: PresetTagDraft, idx: number) => {
                Row({ space: 5 }) {
                  Circle({ width: 7, height: 7 }).fill(t.color)
                  Text(t.name).fontSize(12.5).fontColor($r('app.color.color_text_primary'))
                  SymbolGlyph($r('sys.symbol.xmark'))
                    .fontSize(11)
                    .fontColor([$r('app.color.color_text_tertiary')])
                    .onClick(() => {
                      this.removePresetTag(idx)
                    })
                }
                .padding({ left: 10, right: 8, top: 5, bottom: 5 })
                .borderRadius(999)
                .backgroundColor($r('app.color.color_bg'))
                .border({ width: 1, color: $r('app.color.color_divider') })
                .margin({ right: 6, bottom: 6 })
              }, (t: PresetTagDraft, idx: number) => `${t.name}_${idx}`)
            }
            .width('100%')
          }
        }
        .width('100%')
        .padding(12)
        .borderRadius(14)
        .backgroundColor($r('app.color.bg_subtle'))

        if (this.errorMsg.length > 0) {
          Text(this.errorMsg)
            .fontSize(12.5)
            .fontColor($r('app.color.color_error'))
            .width('100%')
        }

        // Submit button
        FlyGlassActionButton({
          text: this.saving ? '保存中…' : (this.editingBook ? '保存修改' : '创建事件簿'),
          buttonType: FlyGlassActionButtonType.Primary,
          buttonEnabled: !this.saving && this.name.trim().length > 0,
          clickAction: () => {
            void this.submit()
          }
        })

        // Delete section for non-default books
        if (this.editingBook && !this.editingBook.is_default) {
          Column({ space: 10 }) {
            if (!this.showDeleteConfirm) {
              Button('删除此事件簿')
                .width('100%')
                .height(42)
                .fontSize(14)
                .fontColor($r('app.color.color_error'))
                .backgroundColor($r('app.color.color_error_container'))
                .borderRadius(14)
                .onClick(() => {
                  this.showDeleteConfirm = true
                })
            } else {
              Column({ space: 10 }) {
                Text('选择删除策略')
                  .fontSize(14)
                  .fontWeight(FontWeight.Bold)
                  .fontColor($r('app.color.color_error'))
                  .width('100%')

                Row({ space: 8 }) {
                  Radio({ value: 'move', group: 'delStrategy' })
                    .checked(this.deleteStrategy === 'move_to_default')
                    .onChange((checked: boolean): void => {
                      if (checked) {
                        this.deleteStrategy = 'move_to_default'
                      }
                    })
                  Column({ space: 2 }) {
                    Text('迁移至默认事件簿（推荐）')
                      .fontSize(13.5)
                      .fontWeight(FontWeight.Medium)
                      .fontColor($r('app.color.color_text_primary'))
                    Text('安全保留所有事件、待办和原图并移入默认事件簿')
                      .fontSize(11.5)
                      .fontColor($r('app.color.color_text_tertiary'))
                  }
                  .alignItems(HorizontalAlign.Start)
                  .layoutWeight(1)
                }
                .width('100%')
                .onClick(() => {
                  this.deleteStrategy = 'move_to_default'
                })

                Row({ space: 8 }) {
                  Radio({ value: 'cascade', group: 'delStrategy' })
                    .checked(this.deleteStrategy === 'cascade_delete')
                    .onChange((checked: boolean): void => {
                      if (checked) {
                        this.deleteStrategy = 'cascade_delete'
                      }
                    })
                  Column({ space: 2 }) {
                    Text('彻底清除全部内容')
                      .fontSize(13.5)
                      .fontWeight(FontWeight.Medium)
                      .fontColor($r('app.color.color_error'))
                    Text('不可恢复地删除该事件簿下所有事件、待办及图片音频')
                      .fontSize(11.5)
                      .fontColor($r('app.color.color_text_tertiary'))
                  }
                  .alignItems(HorizontalAlign.Start)
                  .layoutWeight(1)
                }
                .width('100%')
                .onClick(() => {
                  this.deleteStrategy = 'cascade_delete'
                })

                Row({ space: 10 }) {
                  Button('取消')
                    .layoutWeight(1)
                    .height(38)
                    .backgroundColor($r('app.color.color_bg'))
                    .fontColor($r('app.color.color_text_secondary'))
                    .onClick(() => {
                      this.showDeleteConfirm = false
                    })
                  Button('确认删除')
                    .layoutWeight(1)
                    .height(38)
                    .backgroundColor($r('app.color.color_error'))
                    .fontColor('#FFFFFF')
                    .onClick(() => {
                      void this.confirmDeleteBook()
                    })
                }
                .width('100%')
              }
              .width('100%')
              .padding(12)
              .borderRadius(14)
              .backgroundColor($r('app.color.color_error_container'))
            }
          }
          .width('100%')
          .margin({ top: 4 })
        }
      }
      .width('100%')
      .padding({ left: 16, right: 16, top: 14, bottom: 28 })
    }
    .width('100%')
    .height('100%')
    .align(Alignment.TopStart)
    .scrollBar(BarState.Off)
    .backgroundColor($r('app.color.color_page_bg'))
  }
}
