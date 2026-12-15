import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { TagItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { AppStateStore } from '../services/AppStateStore'
import { HapticUtil } from '../utils/HapticUtil'

@Component
export struct BookTagManageSheet {
  @Prop bookId: string = ''
  @Prop bookName: string = ''
  onChanged: () => void = () => {}
  onClose: () => void = () => {}

  @State private tags: TagItem[] = []
  @State private loading: boolean = false
  @State private newTagName: string = ''
  @State private newTagColor: string = '#0A59F7'
  @State private editingTagId: string = ''
  @State private editingTagName: string = ''
  @State private editingTagColor: string = '#0A59F7'
  @State private errorMsg: string = ''

  aboutToAppear(): void {
    void this.loadTags()
  }

  private async loadTags(): Promise<void> {
    if (!this.bookId) {
      return
    }
    this.loading = true
    try {
      this.tags = await FlyTodoApiClient.getInstance().listBookTags(this.bookId)
    } catch (_) {
      this.errorMsg = '加载标签失败'
    } finally {
      this.loading = false
    }
  }

  private async createTag(): Promise<void> {
    const cleaned = this.newTagName.trim()
    if (!cleaned || !this.bookId) {
      return
    }
    this.errorMsg = ''
    try {
      await FlyTodoApiClient.getInstance().createBookTag(this.bookId, {
        name: cleaned,
        color: this.newTagColor
      })
      this.newTagName = ''
      HapticUtil.soft()
      await this.loadTags()
      this.onChanged()
    } catch (err) {
      const msg = (err as Error).message || '创建标签失败'
      this.errorMsg = msg
    }
  }

  private startEdit(tag: TagItem): void {
    this.editingTagId = tag.id
    this.editingTagName = tag.name
    this.editingTagColor = tag.color || '#0A59F7'
    this.errorMsg = ''
  }

  private async saveEdit(): Promise<void> {
    if (!this.editingTagId || !this.editingTagName.trim()) {
      return
    }
    this.errorMsg = ''
    try {
      await FlyTodoApiClient.getInstance().updateBookTag(this.bookId, this.editingTagId, {
        name: this.editingTagName.trim(),
        color: this.editingTagColor
      })
      this.editingTagId = ''
      HapticUtil.soft()
      await this.loadTags()
      this.onChanged()
    } catch (err) {
      this.errorMsg = (err as Error).message || '更新标签失败'
    }
  }

  private async removeTag(tagId: string): Promise<void> {
    this.errorMsg = ''
    try {
      await FlyTodoApiClient.getInstance().deleteBookTag(this.bookId, tagId)
      HapticUtil.click()
      if (this.editingTagId === tagId) {
        this.editingTagId = ''
      }
      await this.loadTags()
      this.onChanged()
      AppStateStore.getInstance().showToast('标签已删除')
    } catch (err) {
      this.errorMsg = (err as Error).message || '删除标签失败'
    }
  }

  @Builder
  private buildColorPicker(selected: string, onPick: (c: string) => void) {
    Scroll() {
      Row({ space: 8 }) {
        ForEach(AppConstants.PRESET_COLORS, (hex: string) => {
          Stack({ alignContent: Alignment.Center }) {
            Circle({ width: 24, height: 24 })
              .fill(hex)
            if (selected.toUpperCase() === hex.toUpperCase()) {
              SymbolGlyph($r('sys.symbol.checkmark'))
                .fontSize(12)
                .fontColor(['#FFFFFF'])
            }
          }
          .width(30)
          .height(30)
          .borderRadius(15)
          .border({
            width: selected.toUpperCase() === hex.toUpperCase() ? 2 : 0,
            color: $r('app.color.color_text_primary')
          })
          .onClick(() => {
            onPick(hex)
          })
        }, (hex: string) => hex)
      }
    }
    .scrollable(ScrollDirection.Horizontal)
    .scrollBar(BarState.Off)
    .align(Alignment.Start)
    .width('100%')
  }

  build() {
    Column({ space: 14 }) {
      Row() {
        Column({ space: 2 }) {
          Text('管理标签')
            .fontSize(18)
            .fontWeight(FontWeight.Bold)
            .fontColor($r('app.color.color_text_primary'))
          if (this.bookName) {
            Text(`事件簿：${this.bookName} · AI 总结时将优先复用已有标签`)
              .fontSize(12)
              .fontColor($r('app.color.color_text_tertiary'))
          }
        }
        .alignItems(HorizontalAlign.Start)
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

      // Create tag card
      Column({ space: 10 }) {
        Row({ space: 8 }) {
          TextInput({ placeholder: '输入新标签名称（如：发票、报销、客户）', text: this.newTagName })
            .layoutWeight(1)
            .height(42)
            .borderRadius(12)
            .backgroundColor($r('app.color.color_bg'))
            .fontColor($r('app.color.color_text_primary'))
            .placeholderColor($r('app.color.color_text_tertiary'))
            .maxLength(32)
            .onChange((v: string): void => {
              this.newTagName = v
            })
            .onSubmit(() => {
              void this.createTag()
            })

          FlyGlassActionButton({
            text: '添加',
            buttonType: FlyGlassActionButtonType.Primary,
            adaptiveContent: true,
            contentHorizontalPadding: 16,
            contentVerticalPadding: 10,
            borderRadiusValue: 12,
            buttonEnabled: this.newTagName.trim().length > 0,
            clickAction: () => {
              void this.createTag()
            }
          })
        }
        .width('100%')

        this.buildColorPicker(this.newTagColor, (c: string): void => {
          this.newTagColor = c
        })
      }
      .width('100%')
      .padding(12)
      .borderRadius(16)
      .backgroundColor($r('app.color.bg_subtle'))

      if (this.errorMsg.length > 0) {
        Text(this.errorMsg)
          .fontSize(12.5)
          .fontColor($r('app.color.color_error'))
          .width('100%')
      }

      // Existing tags list
      if (this.loading && this.tags.length === 0) {
        Row() {
          LoadingProgress().width(24).height(24).color($r('app.color.color_brand'))
        }
        .width('100%')
        .height(100)
        .justifyContent(FlexAlign.Center)
      } else if (this.tags.length === 0) {
        Column({ space: 6 }) {
          Text('暂无标签')
            .fontSize(15)
            .fontWeight(FontWeight.Medium)
            .fontColor($r('app.color.color_text_secondary'))
          Text('预先创建标签后，AI 解析新事件会自动优先归类复用')
            .fontSize(12.5)
            .fontColor($r('app.color.color_text_tertiary'))
        }
        .width('100%')
        .padding({ top: 28, bottom: 28 })
      } else {
        List({ space: 8 }) {
          ForEach(this.tags, (tag: TagItem) => {
            ListItem() {
              if (this.editingTagId === tag.id) {
                Column({ space: 10 }) {
                  Row({ space: 8 }) {
                    TextInput({ text: this.editingTagName })
                      .layoutWeight(1)
                      .height(38)
                      .borderRadius(10)
                      .backgroundColor($r('app.color.color_bg'))
                      .fontColor($r('app.color.color_text_primary'))
                      .onChange((v: string): void => {
                        this.editingTagName = v
                      })
                    Button('保存')
                      .height(36)
                      .fontSize(13)
                      .backgroundColor($r('app.color.color_brand'))
                      .fontColor($r('app.color.color_text_on_brand'))
                      .onClick(() => {
                        void this.saveEdit()
                      })
                    Button('取消')
                      .height(36)
                      .fontSize(13)
                      .backgroundColor($r('app.color.color_bg'))
                      .fontColor($r('app.color.color_text_secondary'))
                      .onClick(() => {
                        this.editingTagId = ''
                      })
                  }
                  .width('100%')
                  this.buildColorPicker(this.editingTagColor, (c: string): void => {
                    this.editingTagColor = c
                  })
                }
                .width('100%')
                .padding(12)
                .borderRadius(14)
                .backgroundColor($r('app.color.bg_subtle'))
              } else {
                Row({ space: 10 }) {
                  Circle({ width: 12, height: 12 })
                    .fill(tag.color || '#0A59F7')
                  Text(tag.name)
                    .fontSize(15)
                    .fontWeight(FontWeight.Medium)
                    .fontColor($r('app.color.color_text_primary'))
                  if (tag.is_ai_created) {
                    Text('AI')
                      .fontSize(10)
                      .fontWeight(FontWeight.Bold)
                      .fontColor($r('app.color.color_on_brand_container'))
                      .padding({ left: 6, right: 6, top: 2, bottom: 2 })
                      .borderRadius(999)
                      .backgroundColor($r('app.color.color_brand_container'))
                  }
                  Blank()
                  Text(`${tag.event_count} 条事件`)
                    .fontSize(12)
                    .fontColor($r('app.color.color_text_tertiary'))

                  Button({ type: ButtonType.Circle }) {
                    SymbolGlyph($r('sys.symbol.square_and_pencil'))
                      .fontSize(15)
                      .fontColor([$r('app.color.color_text_secondary')])
                  }
                  .width(34)
                  .height(34)
                  .backgroundColor(Color.Transparent)
                  .onClick(() => {
                    this.startEdit(tag)
                  })

                  Button({ type: ButtonType.Circle }) {
                    SymbolGlyph($r('sys.symbol.trash'))
                      .fontSize(15)
                      .fontColor([$r('app.color.color_error')])
                  }
                  .width(34)
                  .height(34)
                  .backgroundColor(Color.Transparent)
                  .onClick(() => {
                    void this.removeTag(tag.id)
                  })
                }
                .width('100%')
                .padding({ left: 14, right: 8, top: 10, bottom: 10 })
                .borderRadius(14)
                .backgroundColor($r('app.color.color_bg'))
                .border({ width: 1, color: $r('app.color.color_divider') })
              }
            }
          }, (tag: TagItem) => `${tag.id}_${tag.name}_${tag.color}_${tag.event_count}`)
        }
        .width('100%')
        .constraintSize({ maxHeight: 320 })
      }
    }
    .width('100%')
    .height('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 24 })
    .backgroundColor($r('app.color.color_page_bg'))
  }
}
