import { BookFormSheet } from '../components/BookFormSheet'
import { BookTagManageSheet } from '../components/BookTagManageSheet'
import { DeleteEventConfirmPanel } from '../components/DeleteEventConfirmPanel'
import { EventCardView } from '../components/EventCardView'
import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { FlyImmersiveGlassPanel } from '../designsystem/FlyImmersiveGlassPanel'
import { LuminousChip } from '../designsystem/LuminousChip'
import { EventBookItem, EventImageItem, EventItem, TagItem, TodoItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { BookTabActionController } from '../model/HomeTabControllers'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { MediaUrlHelper } from '../network/MediaUrlHelper'
import { AppStateStore } from '../services/AppStateStore'
import { HapticUtil } from '../utils/HapticUtil'

@ComponentV2
export struct BookTabView {
  @Param controller: BookTabActionController = new BookTabActionController()
  @Param onOpenEventDetail: (eventId: string) => void = () => {}
  @Param onOpenBookWall: () => void = () => {}

  @Local private showBookPicker: boolean = false
  @Local private showTagManage: boolean = false
  @Local private showCreateBook: boolean = false
  @Local private showSearchBar: boolean = false
  @Local private showAllTagsPanel: boolean = false
  @Local private refreshing: boolean = false

  @Local private deleteTargetEvent?: EventItem = undefined
  @Local private archiveTargetEvent?: EventItem = undefined
  @Local private convertTargetEvent?: EventItem = undefined

  private readonly appState: AppStateStore = AppStateStore.getInstance()

  aboutToAppear(): void {
    this.controller.openBookPicker = (): void => {
      this.showBookPicker = true
    }
    this.controller.openTagManage = (): void => {
      this.showTagManage = true
    }
    this.controller.toggleSearch = (): void => {
      this.showSearchBar = !this.showSearchBar
      this.controller.onSearchStateChanged(this.showSearchBar)
      if (this.showSearchBar) {
        this.controller.scroller.scrollToIndex(0, true)
      } else if (this.appState.eventSearchQuery.length > 0) {
        this.appState.setEventSearchQuery('')
      }
    }
    this.controller.onSearchStateChanged(this.showSearchBar)
  }

  private getTopAvoid(): number {
    return AppStorage.get<number>(AppConstants.TOP_AVOID_HEIGHT) ?? 0
  }

  private getBottomAvoid(): number {
    return AppStorage.get<number>(AppConstants.BOTTOM_AVOID_HEIGHT) ?? 0
  }

  private getBookCoverUrl(book?: EventBookItem): string {
    if (!book) {
      return ''
    }
    return MediaUrlHelper.resolveBookCoverUrl(book.cover_thumb_url, book.cover_url, book.updated_at)
  }

  private getBookInitial(book?: EventBookItem): string {
    const name = (book?.name || '').trim()
    return name.length > 0 ? name.substring(0, 1) : ''
  }

  private isTagSelected(tagId: string): boolean {
    return this.appState.selectedTagIds.indexOf(tagId) >= 0
  }

  private getArchivedModeLabel(): string {
    if (this.appState.archivedMode === 'archived') {
      return '已归档'
    }
    if (this.appState.archivedMode === 'note') {
      const noteCount = this.appState.getActiveBook()?.note_count ?? 0
      return noteCount > 0 ? `笔记(${noteCount})` : '笔记'
    }
    return '进行中'
  }

  private getNoteMenuLabel(): string {
    const noteCount = this.appState.getActiveBook()?.note_count ?? 0
    return noteCount > 0 ? `笔记 (${noteCount})` : '笔记'
  }

  private countIncompleteTodos(ev: EventItem): number {
    let count = 0
    for (let i = 0; i < ev.todos.length; i++) {
      if (ev.todos[i].status !== 'done' && ev.todos[i].status !== 'archived') {
        count += 1
      }
    }
    return count
  }

  private async handleArchiveTap(ev: EventItem): Promise<void> {
    if (ev.is_archived) {
      await this.executeArchive(ev, false, false)
      return
    }
    const incomplete = this.countIncompleteTodos(ev)
    if (incomplete > 0) {
      this.archiveTargetEvent = ev
    } else {
      await this.executeArchive(ev, true, false)
    }
  }

  private async executeArchive(ev: EventItem, archive: boolean, archiveTodos: boolean): Promise<void> {
    this.archiveTargetEvent = undefined
    try {
      const updated = await FlyTodoApiClient.getInstance().updateEvent(ev.id, {
        is_archived: archive,
        archive_todos: archiveTodos
      })
      this.appState.upsertEventInList(updated)
      void this.appState.refreshBooks()
      void this.appState.refreshTodos()
      void this.appState.syncReminders()
      this.appState.showToast(archive ? '已归档' : '已恢复进行中')
    } catch (_) {
      this.appState.showToast('操作失败，请重试')
    }
  }

  private async executeDelete(ev: EventItem, deleteTodos: boolean): Promise<void> {
    this.deleteTargetEvent = undefined
    try {
      await FlyTodoApiClient.getInstance().deleteEvent(ev.id, deleteTodos)
      this.appState.removeEventFromList(ev.id)
      void this.appState.refreshBooks()
      void this.appState.refreshBookTags()
      void this.appState.refreshTodos()
      void this.appState.syncReminders()
      this.appState.showToast('事件已删除')
    } catch (_) {
      this.appState.showToast('删除事件失败')
    }
  }

  private async executeConvertToNote(ev: EventItem): Promise<void> {
    this.convertTargetEvent = undefined
    HapticUtil.click()
    await this.appState.convertEventToNote(ev.id)
  }

  @Builder
  private buildBookAvatar(book: EventBookItem | undefined, size: number, radius: number, fontSize: number) {
    if (this.getBookCoverUrl(book).length > 0) {
      Image(this.getBookCoverUrl(book))
        .width(size)
        .height(size)
        .borderRadius(radius)
        .objectFit(ImageFit.Cover)
        .backgroundColor($r('app.color.bg_subtle'))
    } else {
      Column() {
        if (this.getBookInitial(book).length > 0) {
          Text(this.getBookInitial(book))
            .fontSize(fontSize)
            .fontWeight(FontWeight.Bold)
            .fontColor('#FFFFFF')
            .maxLines(1)
        } else {
          SymbolGlyph(book?.is_default ? $r('sys.symbol.bookmark_fill') : $r('sys.symbol.book_pages_fill'))
            .fontSize(fontSize)
            .fontColor(['#FFFFFF'])
        }
      }
      .width(size)
      .height(size)
      .borderRadius(radius)
      .justifyContent(FlexAlign.Center)
      .alignItems(HorizontalAlign.Center)
      .backgroundColor(book?.cover_color || '#0A59F7')
    }
  }

  @Builder
  private buildAllTagChipContent() {
    Row({ space: 3 }) {
      Text('全部')
        .fontSize(12.5)
        .fontWeight(this.appState.selectedTagIds.length === 0 ? FontWeight.Bold : FontWeight.Medium)
        .fontColor(this.appState.selectedTagIds.length === 0
          ? $r('app.color.accent_blue')
          : $r('app.color.color_text_secondary'))
        .maxLines(1)
      if (this.appState.selectedTagIds.length === 0) {
        SymbolGlyph($r('sys.symbol.chevron_down'))
          .fontSize(11)
          .fontColor([$r('app.color.accent_blue')])
      }
    }
    .alignItems(VerticalAlign.Center)
  }

  @Builder
  private buildTagChipContent(name: string, selected: boolean) {
    Text(`# ${name}`)
      .fontSize(12.5)
      .fontWeight(selected ? FontWeight.Bold : FontWeight.Medium)
      .fontColor(selected ? $r('app.color.accent_blue') : $r('app.color.color_text_secondary'))
      .maxLines(1)
  }

  @Builder
  private buildStatusChipContent() {
    Row({ space: 4 }) {
      Text(this.getArchivedModeLabel())
        .fontSize(12.5)
        .fontWeight(600)
        .fontColor($r('app.color.color_text_primary'))
        .maxLines(1)
      SymbolGlyph($r('sys.symbol.chevron_down'))
        .fontSize(11)
        .fontColor([$r('app.color.color_text_tertiary')])
    }
    .alignItems(VerticalAlign.Center)
  }

  @Builder
  private buildStatusMenu() {
    Menu() {
      MenuItem({ content: '进行中' })
        .selected(this.appState.archivedMode === 'active')
        .selectIcon(true)
        .contentFont({
          size: 14,
          weight: this.appState.archivedMode === 'active' ? FontWeight.Bold : FontWeight.Medium
        })
        .contentFontColor(this.appState.archivedMode === 'active'
          ? $r('app.color.accent_blue')
          : $r('app.color.color_text_primary'))
        .onClick(() => {
          HapticUtil.soft()
          this.appState.setArchivedMode('active')
        })

      MenuItem({ content: '已归档' })
        .selected(this.appState.archivedMode === 'archived')
        .selectIcon(true)
        .contentFont({
          size: 14,
          weight: this.appState.archivedMode === 'archived' ? FontWeight.Bold : FontWeight.Medium
        })
        .contentFontColor(this.appState.archivedMode === 'archived'
          ? $r('app.color.accent_blue')
          : $r('app.color.color_text_primary'))
        .onClick(() => {
          HapticUtil.soft()
          this.appState.setArchivedMode('archived')
        })

      MenuItem({ content: this.getNoteMenuLabel() })
        .selected(this.appState.archivedMode === 'note')
        .selectIcon(true)
        .contentFont({
          size: 14,
          weight: this.appState.archivedMode === 'note' ? FontWeight.Bold : FontWeight.Medium
        })
        .contentFontColor(this.appState.archivedMode === 'note'
          ? $r('app.color.accent_blue')
          : $r('app.color.color_text_primary'))
        .onClick(() => {
          HapticUtil.soft()
          this.appState.setArchivedMode('note')
        })
    }
    .radius(16)
    .width(156)
  }

  @Builder
  private buildAllTagsPanelBody() {
    Column({ space: 12 }) {
      Row() {
        Text(`全部标签 (${this.appState.bookTags.length})`)
          .fontSize(17)
          .fontWeight(FontWeight.Bold)
          .fontColor($r('app.color.color_text_primary'))
          .layoutWeight(1)

        Text('管理标签')
          .fontSize(13)
          .fontWeight(FontWeight.Medium)
          .fontColor($r('app.color.accent_blue'))
          .padding({ left: 8, top: 4, bottom: 4 })
          .onClick(() => {
            HapticUtil.soft()
            this.showAllTagsPanel = false
            this.showTagManage = true
          })
      }
      .width('100%')
      .alignItems(VerticalAlign.Center)

      if (this.appState.bookTags.length === 0) {
        Text('当前事件簿暂无标签，可点击右上角「管理标签」新建。')
          .fontSize(13.5)
          .lineHeight(20)
          .fontColor($r('app.color.color_text_tertiary'))
          .width('100%')
          .padding({ top: 6, bottom: 6 })
      } else {
        Text('支持多选标签筛选当前列表')
          .fontSize(12.5)
          .fontColor($r('app.color.color_text_tertiary'))
          .width('100%')

        Scroll() {
          Flex({ wrap: FlexWrap.Wrap }) {
            ForEach(this.appState.bookTags, (tag: TagItem) => {
              Row({ space: 6 }) {
                Circle({ width: 7, height: 7 })
                  .fill(tag.color || '#0A59F7')
                Text(tag.event_count > 0 ? `${tag.name} (${tag.event_count})` : tag.name)
                  .fontSize(13)
                  .fontWeight(this.isTagSelected(tag.id) ? FontWeight.Bold : FontWeight.Medium)
                  .fontColor(this.isTagSelected(tag.id)
                    ? $r('app.color.accent_blue')
                    : $r('app.color.color_text_primary'))
                  .maxLines(1)
                if (this.isTagSelected(tag.id)) {
                  SymbolGlyph($r('sys.symbol.checkmark'))
                    .fontSize(12)
                    .fontColor([$r('app.color.accent_blue')])
                }
              }
              .height(34)
              .padding({ left: 10, right: 11 })
              .borderRadius(999)
              .backgroundColor(this.isTagSelected(tag.id)
                ? $r('app.color.accent_blue_soft')
                : $r('app.color.luminous_chip_bg'))
              .border({
                width: 1,
                color: this.isTagSelected(tag.id)
                  ? $r('app.color.accent_blue_border')
                  : $r('app.color.luminous_chip_border')
              })
              .alignItems(VerticalAlign.Center)
              .margin({ right: 8, bottom: 8 })
              .clickEffect({ scale: 0.96, level: ClickEffectLevel.LIGHT })
              .onClick(() => {
                HapticUtil.soft()
                this.appState.toggleTagFilter(tag.id)
              })
            }, (tag: TagItem) => `all_${tag.id}_${tag.event_count}_${this.isTagSelected(tag.id)}`)
          }
          .width('100%')
        }
        .width('100%')
        .constraintSize({ maxHeight: 260 })
        .scrollBar(BarState.Off)
      }

      Row({ space: 10 }) {
        Column() {
          FlyGlassActionButton({
            text: '清空全部',
            buttonType: FlyGlassActionButtonType.Secondary,
            clickAction: () => {
              HapticUtil.soft()
              this.appState.clearTagFilters()
              this.showAllTagsPanel = false
            }
          })
        }
        .layoutWeight(1)

        Column() {
          FlyGlassActionButton({
            text: '完成',
            buttonType: FlyGlassActionButtonType.Primary,
            clickAction: () => {
              HapticUtil.soft()
              this.showAllTagsPanel = false
            }
          })
        }
        .layoutWeight(1)
      }
      .width('100%')
      .padding({ top: 4 })
    }
    .width('100%')
  }

  @Builder
  private buildAllTagsPanel() {
    FlyImmersiveGlassPanel({
      onBackdropClick: () => {
        this.showAllTagsPanel = false
      },
      panelContent: () => {
        this.buildAllTagsPanelBody()
      }
    })
  }

  @Builder
  private buildSwipeActions(ev: EventItem) {
    Row({ space: 8 }) {
      if (ev.entry_type !== 'note') {
        Button(ev.is_archived ? '恢复' : '搞定')
          .height('100%')
          .width(64)
          .borderRadius(16)
          .fontSize(13)
          .fontWeight(FontWeight.Medium)
          .backgroundColor(ev.is_archived ? $r('app.color.color_brand') : $r('app.color.color_success'))
          .fontColor('#FFFFFF')
          .onClick(() => {
            HapticUtil.click()
            void this.handleArchiveTap(ev)
          })

        Button('转笔记')
          .height('100%')
          .width(66)
          .borderRadius(16)
          .fontSize(13)
          .fontWeight(FontWeight.Medium)
          .backgroundColor($r('app.color.color_brand'))
          .fontColor('#FFFFFF')
          .onClick(() => {
            HapticUtil.soft()
            this.convertTargetEvent = ev
          })
      }

      Button('删除')
        .height('100%')
        .width(64)
        .borderRadius(16)
        .fontSize(13)
        .fontWeight(FontWeight.Medium)
        .backgroundColor($r('app.color.color_error'))
        .fontColor('#FFFFFF')
        .onClick(() => {
          HapticUtil.soft()
          this.deleteTargetEvent = ev
        })
    }
    .padding({ left: 8 })
  }

  @Builder
  private buildBookPickerSheet() {
    Column({ space: 12 }) {
      Row() {
        Text('切换事件簿')
          .fontSize(18)
          .fontWeight(FontWeight.Bold)
          .fontColor($r('app.color.color_text_primary'))
          .layoutWeight(1)
        Button('封面墙管理')
          .height(34)
          .fontSize(12.5)
          .backgroundColor($r('app.color.color_brand_container'))
          .fontColor($r('app.color.color_on_brand_container'))
          .borderRadius(999)
          .onClick(() => {
            this.showBookPicker = false
            this.onOpenBookWall()
          })
      }
      .width('100%')

      Scroll() {
        Column({ space: 8 }) {
          ForEach(this.appState.books, (book: EventBookItem) => {
            Row({ space: 12 }) {
              this.buildBookAvatar(book, 40, 12, 17)

              Column({ space: 3 }) {
                Row({ space: 6 }) {
                  Text(book.name)
                    .fontSize(15)
                    .fontWeight(600)
                    .fontColor($r('app.color.color_text_primary'))
                  if (book.is_default) {
                    Text('默认')
                      .fontSize(10.5)
                      .fontColor($r('app.color.color_on_brand_container'))
                      .padding({ left: 6, right: 6, top: 2, bottom: 2 })
                      .borderRadius(999)
                      .backgroundColor($r('app.color.color_brand_container'))
                  }
                }
                Text(`${book.event_count} 事件 · ${book.note_count ?? 0} 笔记 · ${book.pending_todo_count} 待办`)
                  .fontSize(12)
                  .fontColor($r('app.color.color_text_tertiary'))
              }
              .alignItems(HorizontalAlign.Start)
              .layoutWeight(1)

              if (book.id === this.appState.activeBookId) {
                SymbolGlyph($r('sys.symbol.checkmark_circle_fill'))
                  .fontSize(20)
                  .fontColor([$r('app.color.color_brand')])
              }
            }
            .width('100%')
            .padding(12)
            .borderRadius(16)
            .backgroundColor($r('app.color.color_bg'))
            .border({
              width: book.id === this.appState.activeBookId ? 1.5 : 1,
              color: book.id === this.appState.activeBookId ? $r('app.color.color_brand') : $r('app.color.color_divider')
            })
            .onClick(() => {
              this.showBookPicker = false
              void this.appState.selectActiveBook(book.id)
            })
          }, (b: EventBookItem) => `${b.id}_${b.event_count}_${b.pending_todo_count}_${b.updated_at}`)
        }
        .width('100%')
      }
      .width('100%')
      .constraintSize({ maxHeight: 360 })
      .align(Alignment.TopStart)
      .scrollBar(BarState.Off)

      Row({ space: 10 }) {
        Button('# 管理当前标签')
          .layoutWeight(1)
          .height(42)
          .fontSize(14)
          .backgroundColor($r('app.color.color_bg'))
          .fontColor($r('app.color.color_text_primary'))
          .border({ width: 1, color: $r('app.color.color_outline'), radius: 14 })
          .onClick(() => {
            this.showBookPicker = false
            this.showTagManage = true
          })

        Button('+ 新建事件簿')
          .layoutWeight(1)
          .height(42)
          .fontSize(14)
          .backgroundColor($r('app.color.color_brand'))
          .fontColor($r('app.color.color_text_on_brand'))
          .borderRadius(14)
          .onClick(() => {
            this.showBookPicker = false
            this.showCreateBook = true
          })
      }
      .width('100%')
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: this.getBottomAvoid() + 20 })
    .backgroundColor($r('app.color.color_page_bg'))
  }

  @Builder
  private buildTagManageSheet() {
    BookTagManageSheet({
      bookId: this.appState.activeBookId,
      bookName: this.appState.getActiveBook()?.name ?? '',
      onChanged: () => {
        void this.appState.refreshBookTags()
        void this.appState.refreshBooks()
        void this.appState.refreshEvents()
      },
      onClose: () => {
        this.showTagManage = false
      }
    })
  }

  @Builder
  private buildCreateBookSheet() {
    BookFormSheet({
      onSaved: (book: EventBookItem) => {
        this.showCreateBook = false
        void this.appState.refreshBooks().then((): void => {
          void this.appState.selectActiveBook(book.id)
        })
      },
      onClose: () => {
        this.showCreateBook = false
      }
    })
  }

  @Builder
  private buildArchiveConfirmBody() {
    Column({ space: 14 }) {
      Text('搞定归档')
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .width('100%')
      Text(`该事件下仍有 ${this.archiveTargetEvent ? this.countIncompleteTodos(this.archiveTargetEvent) : 0} 条未完成待办，是否一并标记为已完成？`)
        .fontSize(14)
        .lineHeight(20)
        .fontColor($r('app.color.color_text_secondary'))
        .width('100%')
      FlyGlassActionButton({
        text: '归档并完成全部待办',
        buttonType: FlyGlassActionButtonType.Primary,
        clickAction: () => {
          if (this.archiveTargetEvent) {
            void this.executeArchive(this.archiveTargetEvent, true, true)
          }
        }
      })
      FlyGlassActionButton({
        text: '仅归档事件（保留待办）',
        buttonType: FlyGlassActionButtonType.Secondary,
        clickAction: () => {
          if (this.archiveTargetEvent) {
            void this.executeArchive(this.archiveTargetEvent, true, false)
          }
        }
      })
    }
    .width('100%')
  }

  @Builder
  private buildArchiveConfirmPanel() {
    if (this.archiveTargetEvent) {
      FlyImmersiveGlassPanel({
        onBackdropClick: () => {
          this.archiveTargetEvent = undefined
        },
        panelContent: () => {
          this.buildArchiveConfirmBody()
        }
      })
    }
  }

  @Builder
  private buildConvertConfirmBody() {
    Column({ space: 14 }) {
      Text('转化为笔记')
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .width('100%')
      Text(this.convertTargetEvent && this.convertTargetEvent.todos.length > 0
        ? `转化为笔记后，关联的 ${this.convertTargetEvent.todos.length} 条待办将自动整理为正文记录并从待办列表移除，事件也将移入「笔记」长期沉淀。`
        : '转化为笔记后，该记录将从事件流移入「笔记」作为长期知识沉淀保存。')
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
              this.convertTargetEvent = undefined
            }
          })
        }
        .layoutWeight(1)

        Column() {
          FlyGlassActionButton({
            text: '确认转笔记',
            buttonType: FlyGlassActionButtonType.Primary,
            clickAction: () => {
              if (this.convertTargetEvent) {
                void this.executeConvertToNote(this.convertTargetEvent)
              }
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
  private buildConvertConfirmPanel() {
    if (this.convertTargetEvent) {
      FlyImmersiveGlassPanel({
        onBackdropClick: () => {
          this.convertTargetEvent = undefined
        },
        panelContent: () => {
          this.buildConvertConfirmBody()
        }
      })
    }
  }

  build() {
    Stack({ alignContent: Alignment.Center }) {
      // Full-screen Refresh + Unified Scrollable List (scrolls underneath native HdsNavigation title bar)
      Refresh({ refreshing: $$this.refreshing }) {
        List({ space: 12, scroller: this.controller.scroller }) {
            // Item 0: Scrollable Header Group (Optional Search + Compact Filter Bar)
            ListItem() {
              Column({ space: 8 }) {
                if (this.showSearchBar) {
                  Search({ value: this.appState.eventSearchQuery, placeholder: '搜索标题、正文、AI 总结…' })
                    .width('100%')
                    .height(40)
                    .margin(0)
                    .backgroundColor($r('app.color.color_bg'))
                    .border({ width: 1, color: $r('app.color.color_outline'), radius: 20 })
                    .placeholderColor($r('app.color.color_text_tertiary'))
                    .fontColor($r('app.color.color_text_primary'))
                    .searchIcon({ size: 16, color: $r('app.color.color_icon_secondary') })
                    .cancelButton({
                      style: CancelButtonStyle.INPUT,
                      icon: { size: 15, color: $r('app.color.color_icon_secondary') }
                    })
                    .onChange((v: string): void => {
                      this.appState.setEventSearchQuery(v)
                    })
                }

                // Single-line Compact Filter Bar: Scrollable Tags (left) + Status Dropdown (right)
                Row({ space: 8 }) {
                  Scroll() {
                    Row({ space: 8 }) {
                      Row() {
                        LuminousChip({
                          chipHeight: 32,
                          horizontalPadding: 11,
                          luminousSurfaceColor: this.appState.selectedTagIds.length === 0
                            ? $r('app.color.accent_blue_soft')
                            : $r('app.color.luminous_chip_bg'),
                          luminousBorderColor: this.appState.selectedTagIds.length === 0
                            ? $r('app.color.accent_blue_border')
                            : $r('app.color.luminous_chip_border'),
                          luminousContent: () => {
                            this.buildAllTagChipContent()
                          }
                        })
                      }
                      .onClick(() => {
                        HapticUtil.soft()
                        if (this.appState.selectedTagIds.length === 0) {
                          this.showAllTagsPanel = true
                        } else {
                          this.appState.clearTagFilters()
                        }
                      })

                      ForEach(this.appState.bookTags, (tag: TagItem) => {
                        Row() {
                          LuminousChip({
                            chipHeight: 32,
                            horizontalPadding: 11,
                            luminousSurfaceColor: this.isTagSelected(tag.id)
                              ? $r('app.color.accent_blue_soft')
                              : $r('app.color.luminous_chip_bg'),
                            luminousBorderColor: this.isTagSelected(tag.id)
                              ? $r('app.color.accent_blue_border')
                              : $r('app.color.luminous_chip_border'),
                            luminousContent: () => {
                              this.buildTagChipContent(tag.name, this.isTagSelected(tag.id))
                            }
                          })
                        }
                        .onClick(() => {
                          HapticUtil.soft()
                          this.appState.toggleTagFilter(tag.id)
                        })
                      }, (tag: TagItem) => `${tag.id}_${tag.event_count}_${this.isTagSelected(tag.id)}`)
                    }
                    .alignItems(VerticalAlign.Center)
                    .padding({ top: 3, bottom: 3, right: 2 })
                  }
                  .layoutWeight(1)
                  .scrollable(ScrollDirection.Horizontal)
                  .scrollBar(BarState.Off)
                  .align(Alignment.Start)

                  // Fixed right status dropdown pill (进行中 / 已归档 / 笔记)
                  Row() {
                    LuminousChip({
                      chipHeight: 32,
                      horizontalPadding: 11,
                      luminousSurfaceColor: $r('app.color.luminous_chip_bg'),
                      luminousBorderColor: $r('app.color.luminous_chip_border'),
                      luminousContent: () => {
                        this.buildStatusChipContent()
                      }
                    })
                  }
                  .padding({ top: 3, bottom: 3 })
                  .bindMenu(this.buildStatusMenu())
                }
                .width('100%')
                .alignItems(VerticalAlign.Center)
              }
              .width('100%')
            }

            if (this.appState.eventsLoading && this.appState.events.length === 0) {
              ForEach([1, 2, 3], (n: number) => {
                ListItem() {
                  Column({ space: 10 }) {
                    Row().width('60%').height(18).borderRadius(6).backgroundColor($r('app.color.skeleton_base'))
                    Row().width('90%').height(14).borderRadius(6).backgroundColor($r('app.color.skeleton_base'))
                    Row().width('45%').height(14).borderRadius(6).backgroundColor($r('app.color.skeleton_base'))
                  }
                  .width('100%')
                  .padding(16)
                  .borderRadius(20)
                  .backgroundColor($r('app.color.color_bg'))
                  .alignItems(HorizontalAlign.Start)
                }
              }, (n: number) => `sk_${n}`)
            } else if (this.appState.events.length === 0) {
              ListItem() {
                Column({ space: 10 }) {
                  SymbolGlyph($r('sys.symbol.doc_plaintext'))
                    .fontSize(44)
                    .fontColor([$r('app.color.color_text_tertiary')])
                  Text(this.appState.archivedMode === 'note'
                    ? '当前事件簿暂无笔记'
                    : (this.appState.archivedMode === 'archived' ? '暂无已归档事件' : '当前事件簿还没有记录'))
                    .fontSize(16)
                    .fontWeight(FontWeight.Medium)
                    .fontColor($r('app.color.color_text_secondary'))
                  Text('点击右下角「+」随手拍照、录音或写下 Markdown 事件')
                    .fontSize(13)
                    .fontColor($r('app.color.color_text_tertiary'))
                }
                .width('100%')
                .constraintSize({ minHeight: 340 })
                .padding({ top: 48, bottom: 48 })
                .justifyContent(FlexAlign.Center)
                .alignItems(HorizontalAlign.Center)
              }
            } else {
              ForEach(this.appState.events, (ev: EventItem) => {
                ListItem() {
                  EventCardView({
                    event: ev,
                    profileId: this.appState.activeProfile?.profileId ?? '',
                    onCardClick: () => {
                      this.onOpenEventDetail(ev.id)
                    },
                    onImageClick: (imgs: EventImageItem[], index: number) => {
                      this.appState.openImageLightbox(imgs, index)
                    },
                    onToggleTodo: (todo: TodoItem) => {
                      void this.appState.toggleTodoStatus(todo)
                    },
                    onArchiveClick: () => {
                      void this.handleArchiveTap(ev)
                    },
                    onConvertToNote: () => {
                      this.convertTargetEvent = ev
                    },
                    onDeleteClick: () => {
                      this.deleteTargetEvent = ev
                    }
                  })
                }
                .swipeAction({
                  end: {
                    builder: () => {
                      this.buildSwipeActions(ev)
                    }
                  }
                })
              }, (ev: EventItem) => `${ev.id}_${ev.updated_at}_${ev.ai_status}_${ev.is_archived}_${ev.todos.length}`)
            }
          }
          .width('100%')
          .height('100%')
          .padding({ left: 16, right: 16 })
          .contentStartOffset(this.getTopAvoid() + AppConstants.MINI_TITLE_BAR_HEIGHT + 4)
          .contentEndOffset(AppConstants.TAB_BAR_CONTENT_END_OFFSET + this.getBottomAvoid())
          .scrollBar(BarState.Off)
        }
        .width('100%')
        .height('100%')
        .backgroundColor($r('app.color.color_page_bg'))
        .onRefreshing(() => {
          void Promise.all([
            this.appState.refreshBooks(),
            this.appState.refreshBookTags(),
            this.appState.refreshEvents()
          ]).finally((): void => {
            this.refreshing = false
          })
        })

      Row().width(0).height(0).bindSheet($$this.showBookPicker, this.buildBookPickerSheet(), {
        detents: [SheetSize.FIT_CONTENT],
        dragBar: true,
        showClose: false,
        backgroundColor: $r('app.color.color_page_bg'),
        onDisappear: () => {
          this.showBookPicker = false
        }
      })

      Row().width(0).height(0).bindSheet($$this.showTagManage, this.buildTagManageSheet(), {
        detents: [SheetSize.MEDIUM, SheetSize.LARGE],
        dragBar: true,
        showClose: false,
        backgroundColor: $r('app.color.color_page_bg'),
        onDisappear: () => {
          this.showTagManage = false
        }
      })

      Row().width(0).height(0).bindSheet($$this.showCreateBook, this.buildCreateBookSheet(), {
        detents: [SheetSize.LARGE],
        dragBar: true,
        showClose: false,
        backgroundColor: $r('app.color.color_page_bg'),
        onDisappear: () => {
          this.showCreateBook = false
        }
      })

      if (this.showAllTagsPanel) {
        this.buildAllTagsPanel()
      }

      if (this.deleteTargetEvent) {
        DeleteEventConfirmPanel({
          eventTitle: this.deleteTargetEvent.title || this.deleteTargetEvent.note.substring(0, 20),
          todoCount: this.deleteTargetEvent.todos.length,
          onCancel: () => {
            this.deleteTargetEvent = undefined
          },
          onConfirm: (deleteTodos: boolean) => {
            void this.executeDelete(this.deleteTargetEvent!, deleteTodos)
          }
        })
      }

      if (this.archiveTargetEvent) {
        this.buildArchiveConfirmPanel()
      }

      if (this.convertTargetEvent) {
        this.buildConvertConfirmPanel()
      }
    }
    .width('100%')
    .height('100%')
  }
}
