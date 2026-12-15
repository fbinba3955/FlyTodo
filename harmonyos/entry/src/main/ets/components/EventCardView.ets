import { EventAudioItem, EventImageItem, EventItem, EventTagRef, TodoItem } from '../model/ApiModels'
import { MediaUrlHelper } from '../network/MediaUrlHelper'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { HapticUtil } from '../utils/HapticUtil'
import { AudioInlinePlayer } from './AudioInlinePlayer'
import { FlyMarkdownView } from './FlyMarkdownView'

@Component
export struct EventCardView {
  @Prop event: EventItem
  @Prop profileId: string = ''
  @Prop showBookBadge: boolean = false
  onCardClick: () => void = () => {}
  onImageClick: (images: EventImageItem[], index: number) => void = () => {}
  onToggleTodo: (todo: TodoItem) => void = () => {}
  onArchiveClick: () => void = () => {}
  onConvertToNote: () => void = () => {}
  onDeleteClick: () => void = () => {}

  private isNoteEntry(): boolean {
    return this.event.entry_type === 'note'
  }

  private getDisplayTitle(): string {
    if (this.event.title && this.event.title.trim().length > 0) {
      return this.event.title.trim()
    }
    if (this.event.note && this.event.note.trim().length > 0) {
      const firstLine = this.event.note.trim().split('\n')[0]
      return firstLine.length > 36 ? `${firstLine.substring(0, 36)}…` : firstLine
    }
    if (this.event.images.length > 0) {
      return `图片记录 (${this.event.images.length} 张)`
    }
    if (this.event.audios.length > 0) {
      return `语音记录 (${this.event.audios.length} 段)`
    }
    return DateTimeUtil.formatRelativeTime(this.event.created_at) || '未命名事件'
  }

  private getAiStatusText(): string {
    if (this.event.save_mode === 'raw' && this.event.ai_status === 'none') {
      return '原样记录'
    }
    switch (this.event.ai_status) {
      case 'pending':
        return '等待 AI'
      case 'processing':
        return 'AI 分析中…'
      case 'completed':
        return 'AI 已总结'
      case 'failed':
        return '分析失败'
      default:
        return '原样记录'
    }
  }

  private getAiStatusColor(): ResourceColor {
    switch (this.event.ai_status) {
      case 'completed':
        return $r('app.color.color_on_brand_container')
      case 'processing':
      case 'pending':
        return $r('app.color.color_warning')
      case 'failed':
        return $r('app.color.color_error')
      default:
        return $r('app.color.color_text_tertiary')
    }
  }

  private getAiStatusBg(): ResourceColor {
    switch (this.event.ai_status) {
      case 'completed':
        return $r('app.color.color_brand_container')
      case 'processing':
      case 'pending':
        return $r('app.color.color_warning_container')
      case 'failed':
        return $r('app.color.color_error_container')
      default:
        return $r('app.color.bg_subtle')
    }
  }

  private hasAiBrief(): boolean {
    return this.event.ai_brief !== undefined && this.event.ai_brief.trim().length > 0
  }

  private hasAiSummaryOnly(): boolean {
    return !this.hasAiBrief() && this.event.ai_status === 'completed' &&
      this.event.ai_summary !== undefined && this.event.ai_summary.trim().length > 0
  }

  private getVisibleTodos(): TodoItem[] {
    if (!this.event.todos || this.event.todos.length === 0) {
      return []
    }
    return this.event.todos.slice(0, 3)
  }

  private getImageColumns(): number {
    const count = this.event.images.length
    if (count <= 1) {
      return 1
    }
    if (count === 2 || count === 4) {
      return 2
    }
    return 3
  }

  @Builder
  private buildImageGrid() {
    if (this.event.images.length === 1) {
      Image(MediaUrlHelper.resolveDisplayUrl(this.event.images[0].thumb_url))
        .width('100%')
        .height(196)
        .objectFit(ImageFit.Cover)
        .borderRadius(12)
        .backgroundColor($r('app.color.bg_subtle'))
        .onClick(() => {
          this.onImageClick(this.event.images, 0)
        })
    } else if (this.event.images.length > 1) {
      Grid() {
        ForEach(this.event.images.slice(0, 9), (img: EventImageItem, idx: number) => {
          GridItem() {
            Image(MediaUrlHelper.resolveDisplayUrl(img.thumb_url))
              .width('100%')
              .height(this.getImageColumns() === 2 ? 128 : 96)
              .objectFit(ImageFit.Cover)
              .borderRadius(10)
              .backgroundColor($r('app.color.bg_subtle'))
              .onClick(() => {
                this.onImageClick(this.event.images, idx)
              })
          }
        }, (img: EventImageItem) => img.id)
      }
      .columnsTemplate(this.getImageColumns() === 2 ? '1fr 1fr' : '1fr 1fr 1fr')
      .columnsGap(6)
      .rowsGap(6)
      .width('100%')
    }
  }

  build() {
    Column({ space: 10 }) {
      // Header Row: Title + Top-right Archive & Delete actions
      Row({ space: 6 }) {
        Column({ space: 4 }) {
          Text(this.getDisplayTitle())
            .fontSize(16)
            .fontWeight(600)
            .fontColor($r('app.color.color_text_primary'))
            .maxLines(2)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
            .width('100%')

          Row({ space: 6 }) {
            if (this.isNoteEntry()) {
              Text('笔记')
                .fontSize(10.5)
                .fontWeight(FontWeight.Bold)
                .fontColor($r('app.color.color_on_brand_container'))
                .padding({ left: 7, right: 7, top: 2, bottom: 2 })
                .borderRadius(999)
                .backgroundColor($r('app.color.color_brand_container'))
            }

            if (this.showBookBadge && this.event.book_name) {
              Text(this.event.book_name)
                .fontSize(11)
                .fontWeight(FontWeight.Medium)
                .fontColor($r('app.color.color_text_secondary'))
                .padding({ left: 7, right: 7, top: 2, bottom: 2 })
                .borderRadius(999)
                .backgroundColor($r('app.color.bg_subtle'))
                .maxLines(1)
            }

            Text(DateTimeUtil.formatRelativeTime(this.event.created_at))
              .fontSize(12)
              .fontColor($r('app.color.color_text_tertiary'))

            Row({ space: 4 }) {
              if (this.event.ai_status === 'processing' || this.event.ai_status === 'pending') {
                LoadingProgress()
                  .width(12)
                  .height(12)
                  .color(this.getAiStatusColor())
              }
              Text(this.getAiStatusText())
                .fontSize(11)
                .fontWeight(FontWeight.Medium)
                .fontColor(this.getAiStatusColor())
            }
            .padding({ left: 7, right: 7, top: 2, bottom: 2 })
            .borderRadius(999)
            .backgroundColor(this.getAiStatusBg())
          }
        }
        .layoutWeight(1)
        .alignItems(HorizontalAlign.Start)

        // Top-right actions: Events have [✓ 搞定 / 恢复] + [转笔记] + [删除]; Notes only have [删除]
        Row({ space: 4 }) {
          if (!this.isNoteEntry()) {
            Button({ type: ButtonType.Normal }) {
              Row({ space: 3 }) {
                SymbolGlyph(this.event.is_archived ? $r('sys.symbol.arrow_counterclockwise') : $r('sys.symbol.checkmark'))
                  .fontSize(12)
                  .fontColor([this.event.is_archived ? $r('app.color.color_brand') : $r('app.color.color_success')])
                Text(this.event.is_archived ? '恢复' : '搞定')
                  .fontSize(11.5)
                  .fontWeight(FontWeight.Medium)
                  .fontColor(this.event.is_archived ? $r('app.color.color_brand') : $r('app.color.color_success'))
              }
              .padding({ left: 8, right: 8, top: 6, bottom: 6 })
            }
            .height(32)
            .backgroundColor(this.event.is_archived ? $r('app.color.color_brand_container') : $r('app.color.color_success_container'))
            .borderRadius(16)
            .clickEffect({ scale: 0.94, level: ClickEffectLevel.LIGHT })
            .onClick(() => {
              HapticUtil.click()
              this.onArchiveClick()
            })

            Button({ type: ButtonType.Normal }) {
              Text('转笔记')
                .fontSize(11.5)
                .fontWeight(FontWeight.Medium)
                .fontColor($r('app.color.color_on_brand_container'))
                .padding({ left: 8, right: 8, top: 6, bottom: 6 })
            }
            .height(32)
            .backgroundColor($r('app.color.color_brand_container'))
            .borderRadius(16)
            .clickEffect({ scale: 0.94, level: ClickEffectLevel.LIGHT })
            .onClick(() => {
              HapticUtil.soft()
              this.onConvertToNote()
            })
          }

          Button({ type: ButtonType.Circle }) {
            SymbolGlyph($r('sys.symbol.trash'))
              .fontSize(15)
              .fontColor([$r('app.color.color_text_tertiary')])
          }
          .width(34)
          .height(34)
          .backgroundColor($r('app.color.bg_subtle'))
          .clickEffect({ scale: 0.92, level: ClickEffectLevel.LIGHT })
          .onClick(() => {
            HapticUtil.soft()
            this.onDeleteClick()
          })
        }
      }
      .width('100%')
      .alignItems(VerticalAlign.Top)

      // Tags row
      if (this.event.tags && this.event.tags.length > 0) {
        Flex({ wrap: FlexWrap.Wrap }) {
          ForEach(this.event.tags, (tag: EventTagRef) => {
            Row({ space: 5 }) {
              Circle({ width: 6, height: 6 })
                .fill(tag.color || '#0A59F7')
              Text(tag.name)
                .fontSize(11.5)
                .fontWeight(FontWeight.Medium)
                .fontColor($r('app.color.color_text_secondary'))
            }
            .padding({ left: 8, right: 9, top: 3, bottom: 3 })
            .borderRadius(999)
            .backgroundColor($r('app.color.bg_subtle'))
            .margin({ right: 6, bottom: 4 })
          }, (tag: EventTagRef) => tag.id)
        }
        .width('100%')
      }

      // Adaptive Image Grid
      if (this.event.images && this.event.images.length > 0) {
        this.buildImageGrid()
      }

      // Inline Audio Players
      if (this.event.audios && this.event.audios.length > 0) {
        Column({ space: 6 }) {
          ForEach(this.event.audios, (aud: EventAudioItem) => {
            AudioInlinePlayer({
              audioId: aud.id,
              title: aud.original_filename || '语音记录',
              sourceUrlOrPath: aud.audio_url,
              durationSeconds: aud.duration_seconds,
              isLocalFile: false,
              profileId: this.profileId
            })
          }, (aud: EventAudioItem) => aud.id)
        }
        .width('100%')
      }

      // Tiered Summary / Note Presentation:
      // Has AI summary -> show concise ai_brief (1-2 sentences with left 2.5vp bar)
      // No AI summary -> show user's note rendered via FlyMarkdownView
      if (this.hasAiBrief()) {
        Row({ space: 10 }) {
          Column()
            .width(2.5)
            .constraintSize({ minHeight: 20 })
            .backgroundColor($r('app.color.summary_bar'))
            .borderRadius(2)
          Text(this.event.ai_brief.trim())
            .fontSize(13.5)
            .lineHeight(20)
            .fontColor($r('app.color.color_text_secondary'))
            .maxLines(3)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
            .layoutWeight(1)
        }
        .width('100%')
        .padding({ top: 2, bottom: 2 })
      } else if (this.hasAiSummaryOnly()) {
        Row({ space: 10 }) {
          Column()
            .width(2.5)
            .constraintSize({ minHeight: 20 })
            .backgroundColor($r('app.color.summary_bar'))
            .borderRadius(2)
          Text(this.event.ai_summary.trim().split('\n')[0])
            .fontSize(13.5)
            .lineHeight(20)
            .fontColor($r('app.color.color_text_secondary'))
            .maxLines(2)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
            .layoutWeight(1)
        }
        .width('100%')
      } else if (this.event.note && this.event.note.trim().length > 0) {
        FlyMarkdownView({
          content: this.event.note,
          compact: true,
          maxBlocks: 4
        })
      }

      // Decoupled interactive related todos (max 3; hidden for Note entries)
      if (!this.isNoteEntry() && this.event.todos && this.event.todos.length > 0) {
        Column({ space: 6 }) {
          Divider()
            .strokeWidth(1)
            .color($r('app.color.color_divider'))
            .margin({ bottom: 2 })

          ForEach(this.getVisibleTodos(), (todo: TodoItem) => {
            Row({ space: 8 }) {
              Row() {
                SymbolGlyph(todo.status === 'done'
                  ? $r('sys.symbol.checkmark_circle_fill')
                  : $r('sys.symbol.circle'))
                  .fontSize(19)
                  .fontColor([todo.status === 'done'
                    ? $r('app.color.color_brand')
                    : $r('app.color.chk_border')])
              }
              .width(34)
              .height(34)
              .justifyContent(FlexAlign.Center)
              .alignItems(VerticalAlign.Center)
              .onClick(() => {
                HapticUtil.soft()
                this.onToggleTodo(todo)
              })

              Text(todo.title)
                .fontSize(14)
                .fontColor(todo.status === 'done' ? $r('app.color.color_text_tertiary') : $r('app.color.color_text_primary'))
                .decoration({ type: todo.status === 'done' ? TextDecorationType.LineThrough : TextDecorationType.None })
                .maxLines(1)
                .textOverflow({ overflow: TextOverflow.Ellipsis })
                .layoutWeight(1)

              if (todo.due_at) {
                Text(DateTimeUtil.formatDueLabel(todo.due_at))
                  .fontSize(11)
                  .fontColor(DateTimeUtil.isOverdue(todo.due_at, todo.status)
                    ? $r('app.color.color_error')
                    : $r('app.color.color_text_tertiary'))
              }
            }
            .width('100%')
            .alignItems(VerticalAlign.Center)
          }, (todo: TodoItem) => `${todo.id}_${todo.status}`)

          if (this.event.todos.length > 3) {
            Text(`还有 ${this.event.todos.length - 3} 条待办 →`)
              .fontSize(12)
              .fontColor($r('app.color.color_brand'))
              .padding({ left: 34, top: 2 })
          }
        }
        .width('100%')
      }
    }
    .width('100%')
    .padding(16)
    .borderRadius(20)
    .backgroundColor($r('app.color.color_bg'))
    .opacity(!this.isNoteEntry() && this.event.is_archived ? 0.78 : 1)
    .onClick(() => {
      this.onCardClick()
    })
  }
}
