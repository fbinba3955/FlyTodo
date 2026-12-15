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
      const lines = this.event.note.split('\n')
      for (let i = 0; i < lines.length; i++) {
        const trimmed = lines[i].trim()
        if (trimmed.length > 0) {
          return trimmed.length > 42 ? `${trimmed.substring(0, 42)}…` : trimmed
        }
      }
    }
    if (this.event.images.length > 0) {
      return `图片记录 (${this.event.images.length} 张)`
    }
    if (this.event.audios.length > 0) {
      return `语音记录 (${this.event.audios.length} 段)`
    }
    return DateTimeUtil.formatRelativeTime(this.event.created_at) || '未命名事件'
  }

  private getSingleLineAiBrief(): string {
    if (this.event.ai_brief && this.event.ai_brief.trim().length > 0) {
      return this.event.ai_brief.trim().replace(/\s+/g, ' ')
    }
    if (this.event.ai_summary && this.event.ai_summary.trim().length > 0) {
      const lines = this.event.ai_summary.split('\n')
      for (let i = 0; i < lines.length; i++) {
        const trimmed = lines[i].trim()
        if (trimmed.length > 0) {
          return trimmed
        }
      }
    }
    return ''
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
        return $r('app.color.accent_blue')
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
        return $r('app.color.accent_blue_soft')
      case 'processing':
      case 'pending':
        return $r('app.color.color_warning_container')
      case 'failed':
        return $r('app.color.color_error_container')
      default:
        return $r('app.color.bg_subtle')
    }
  }

  private getVisibleTodos(): TodoItem[] {
    if (!this.event.todos || this.event.todos.length === 0) {
      return []
    }
    return this.event.todos.slice(0, 3)
  }

  @Builder
  private buildImageStrip() {
    Scroll() {
      Row({ space: 8 }) {
        ForEach(this.event.images, (img: EventImageItem, idx: number) => {
          Image(MediaUrlHelper.resolveDisplayUrl(img.thumb_url))
            .width(72)
            .height(72)
            .borderRadius(12)
            .objectFit(ImageFit.Cover)
            .backgroundColor($r('app.color.bg_subtle'))
            .clickEffect({ scale: 0.96, level: ClickEffectLevel.LIGHT })
            .onClick(() => {
              this.onImageClick(this.event.images, idx)
            })
        }, (img: EventImageItem) => img.id)
      }
      .justifyContent(FlexAlign.Start)
    }
    .scrollable(ScrollDirection.Horizontal)
    .scrollBar(BarState.Off)
    .align(Alignment.Start)
    .width('100%')
  }

  build() {
    Column({ space: 8 }) {
      // 1. Title Row (clean, optional compact book badge on right; no action buttons here)
      Row({ space: 8 }) {
        Text(this.getDisplayTitle())
          .fontSize(15.5)
          .lineHeight(22)
          .fontWeight(600)
          .fontColor(!this.isNoteEntry() && this.event.is_archived
            ? $r('app.color.color_text_secondary')
            : $r('app.color.color_text_primary'))
          .textAlign(TextAlign.Start)
          .maxLines(2)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
          .layoutWeight(1)

        if (this.showBookBadge && this.event.book_name) {
          Text(this.event.book_name)
            .fontSize(11)
            .fontWeight(FontWeight.Medium)
            .fontColor($r('app.color.color_text_secondary'))
            .padding({ left: 7, right: 7, top: 2.5, bottom: 2.5 })
            .borderRadius(999)
            .backgroundColor($r('app.color.bg_subtle'))
            .maxLines(1)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
            .constraintSize({ maxWidth: 96 })
        }
      }
      .width('100%')
      .alignItems(VerticalAlign.Top)

      // 2. Streamlined blue #tag text row
      if (this.event.tags && this.event.tags.length > 0) {
        Flex({ wrap: FlexWrap.Wrap }) {
          ForEach(this.event.tags, (tag: EventTagRef) => {
            Text(`#${tag.name}`)
              .fontSize(12.5)
              .fontWeight(FontWeight.Medium)
              .fontColor($r('app.color.accent_blue'))
              .maxLines(1)
              .textOverflow({ overflow: TextOverflow.Ellipsis })
              .margin({ right: 8, bottom: 2 })
          }, (tag: EventTagRef) => tag.id)
        }
        .width('100%')
      }

      // 3. Single-line AI summary aligned with title/tags (no left bar or box), or compact Markdown note
      if (this.getSingleLineAiBrief().length > 0) {
        Text(this.getSingleLineAiBrief())
          .fontSize(13.5)
          .lineHeight(20)
          .fontColor($r('app.color.color_text_secondary'))
          .textAlign(TextAlign.Start)
          .maxLines(1)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
          .width('100%')
      } else if (this.event.note && this.event.note.trim().length > 0) {
        FlyMarkdownView({
          content: this.event.note,
          compact: true,
          maxBlocks: 2
        })
      }

      // 4. Compact horizontal image thumbnail strip & inline audio pills
      if (this.event.images && this.event.images.length > 0) {
        this.buildImageStrip()
      }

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
        .alignItems(HorizontalAlign.Start)
      }

      // 5. Interactive related todos (non-notes only, max 3)
      if (!this.isNoteEntry() && this.event.todos && this.event.todos.length > 0) {
        Column({ space: 6 }) {
          ForEach(this.getVisibleTodos(), (todo: TodoItem) => {
            Row({ space: 6 }) {
              Row() {
                SymbolGlyph(todo.status === 'done'
                  ? $r('sys.symbol.checkmark_circle_fill')
                  : $r('sys.symbol.circle'))
                  .fontSize(19)
                  .fontColor([todo.status === 'done'
                    ? $r('app.color.color_brand')
                    : $r('app.color.chk_border')])
              }
              .width(22)
              .height(28)
              .justifyContent(FlexAlign.Start)
              .alignItems(VerticalAlign.Center)
              .responseRegion({ x: -6, y: -4, width: 34, height: 36 })

              Text(todo.title)
                .fontSize(13.5)
                .fontColor(todo.status === 'done'
                  ? $r('app.color.color_text_tertiary')
                  : $r('app.color.color_text_primary'))
                .decoration({ type: todo.status === 'done' ? TextDecorationType.LineThrough : TextDecorationType.None })
                .textAlign(TextAlign.Start)
                .maxLines(1)
                .textOverflow({ overflow: TextOverflow.Ellipsis })
                .layoutWeight(1)

              if (todo.due_at) {
                Text(DateTimeUtil.formatDueLabel(todo.due_at))
                  .fontSize(11.5)
                  .fontColor(DateTimeUtil.isOverdue(todo.due_at, todo.status)
                    ? $r('app.color.color_error')
                    : $r('app.color.color_text_tertiary'))
                  .maxLines(1)
              }
            }
            .width('100%')
            .justifyContent(FlexAlign.Start)
            .alignItems(VerticalAlign.Center)
            .onClick(() => {
              HapticUtil.soft()
              this.onToggleTodo(todo)
            })
          }, (todo: TodoItem) => `${todo.id}_${todo.status}`)

          if (this.event.todos.length > 3) {
            Text(`还有 ${this.event.todos.length - 3} 条待办 →`)
              .fontSize(12)
              .fontWeight(FontWeight.Medium)
              .fontColor($r('app.color.accent_blue'))
              .width('100%')
              .textAlign(TextAlign.Start)
              .padding({ top: 1 })
          }
        }
        .width('100%')
        .alignItems(HorizontalAlign.Start)
        .padding({ top: 2 })
      }

      // 6. Unified bottom status + icon-only action row
      Row({ space: 8 }) {
        Row({ space: 6 }) {
          if (this.isNoteEntry()) {
            Text('笔记')
              .fontSize(10.5)
              .fontWeight(FontWeight.Medium)
              .fontColor($r('app.color.color_on_brand_container'))
              .padding({ left: 6, right: 6, top: 2.5, bottom: 2.5 })
              .borderRadius(999)
              .backgroundColor($r('app.color.color_brand_container'))
          }

          Row({ space: 3 }) {
            if (this.event.ai_status === 'processing' || this.event.ai_status === 'pending') {
              LoadingProgress()
                .width(11)
                .height(11)
                .color(this.getAiStatusColor())
            } else if (this.event.ai_status === 'completed') {
              SymbolGlyph($r('sys.symbol.wand_and_stars'))
                .fontSize(11)
                .fontColor([this.getAiStatusColor()])
            }
            Text(this.getAiStatusText())
              .fontSize(11)
              .fontWeight(FontWeight.Medium)
              .fontColor(this.getAiStatusColor())
              .maxLines(1)
          }
          .padding({ left: 7, right: 7, top: 2.5, bottom: 2.5 })
          .borderRadius(999)
          .backgroundColor(this.getAiStatusBg())
          .alignItems(VerticalAlign.Center)

          Text(DateTimeUtil.formatRelativeTime(this.event.created_at))
            .fontSize(12)
            .fontColor($r('app.color.color_text_tertiary'))
            .maxLines(1)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
            .flexShrink(1)
        }
        .layoutWeight(1)
        .alignItems(VerticalAlign.Center)

        Row({ space: 6 }) {
          if (!this.isNoteEntry()) {
            Button({ type: ButtonType.Circle }) {
              SymbolGlyph(this.event.is_archived
                ? $r('sys.symbol.arrow_counterclockwise')
                : $r('sys.symbol.checkmark'))
                .fontSize(15)
                .fontColor([this.event.is_archived
                  ? $r('app.color.accent_blue')
                  : $r('app.color.color_success')])
            }
            .width(32)
            .height(32)
            .backgroundColor(this.event.is_archived
              ? $r('app.color.color_brand_container')
              : $r('app.color.color_success_container'))
            .clickEffect({ scale: 0.90, level: ClickEffectLevel.LIGHT })
            .onClick(() => {
              HapticUtil.click()
              this.onArchiveClick()
            })

            Button({ type: ButtonType.Circle }) {
              SymbolGlyph($r('sys.symbol.doc_plaintext'))
                .fontSize(14)
                .fontColor([$r('app.color.color_warning')])
            }
            .width(32)
            .height(32)
            .backgroundColor($r('app.color.color_warning_container'))
            .clickEffect({ scale: 0.90, level: ClickEffectLevel.LIGHT })
            .onClick(() => {
              HapticUtil.soft()
              this.onConvertToNote()
            })
          }

          Button({ type: ButtonType.Circle }) {
            SymbolGlyph($r('sys.symbol.trash'))
              .fontSize(14)
              .fontColor([$r('app.color.color_text_tertiary')])
          }
          .width(32)
          .height(32)
          .backgroundColor($r('app.color.bg_subtle'))
          .clickEffect({ scale: 0.90, level: ClickEffectLevel.LIGHT })
          .onClick(() => {
            HapticUtil.soft()
            this.onDeleteClick()
          })
        }
        .alignItems(VerticalAlign.Center)
      }
      .width('100%')
      .padding({ top: 2 })
      .alignItems(VerticalAlign.Center)
    }
    .width('100%')
    .alignItems(HorizontalAlign.Start)
    .padding(15)
    .borderRadius(20)
    .backgroundColor($r('app.color.color_bg'))
    .border({ width: 1, color: $r('app.color.color_outline') })
    .opacity(!this.isNoteEntry() && this.event.is_archived ? 0.78 : 1)
    .onClick(() => {
      this.onCardClick()
    })
  }
}
