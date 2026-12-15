import { SegmentButtonV2Items } from '@kit.ArkUI'
import { BookFormSheet } from '../components/BookFormSheet'
import { BookTagManageSheet } from '../components/BookTagManageSheet'
import { DeleteEventConfirmPanel } from '../components/DeleteEventConfirmPanel'
import { EventCardView } from '../components/EventCardView'
import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { FlyImmersiveGlassPanel } from '../designsystem/FlyImmersiveGlassPanel'
import { FlySegmentedSelector, FlySegmentedSelectorParams } from '../designsystem/FlySegmentedSelector'
import { EventBookItem, EventImageItem, EventItem, TagItem, TodoItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { AppStateStore } from '../services/AppStateStore'
import { HapticUtil } from '../utils/HapticUtil'
import { MediaUrlHelper } from '../network/MediaUrlHelper'

@ComponentV2
export struct BookTabView {
  @Param onOpenEventDetail: (eventId: string) => void = () => {}
  @Param onOpenBookWall: () => void = () => {}

  @Local private showBookPicker: boolean = false
  @Local private showTagManage: boolean = false
  @Local private showCreateBook: boolean = false
  @Local private showSearchBar: boolean = false
  @Local private refreshing: boolean = false

  @Local private deleteTargetEvent?: EventItem = undefined
  @Local private archiveTargetEvent?: EventItem = undefined
  @Local private convertTargetEvent?: EventItem = undefined

  private readonly appState: AppStateStore = AppStateStore.getInstance()

  private getTopAvoid(): number {
    return AppStorage.get<number>(AppConstants.TOP_AVOID_HEIGHT) ?? 0
  }

  private getBottomAvoid(): number {
    return AppStorage.get<number>(AppConstants.BOTTOM_AVOID_HEIGHT) ?? 0
  }

  private buildArchivedSegmentParams(): FlySegmentedSelectorParams {
    const p = new FlySegmentedSelectorParams()
    p.items = new SegmentButtonV2Items([
      { text: '进行中' },
      { text: '已归档' },
      { text: '笔记' }
    ])
    p.selectedIndex = this.appState.archivedMode === 'note' ? 2 : (this.appState.archivedMode === 'archived' ? 1 : 0)
    p.width = 216
    p.onSelect = (idx: number): void => {
      if (idx === 2) {
        this.appState.setArchivedMode('note')
      } else if (idx === 1) {
        this.appState.setArchivedMode('archived')
      } else {
        this.appState.setArchivedMode('active')
      }
    }
    return p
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

      List({ space: 8 }) {
        ForEach(this.appState.books, (book: EventBookItem) => {
          ListItem() {
            Row({ space: 12 }) {
              if (book.cover_thumb_url || book.cover_url) {
                Image(MediaUrlHelper.resolveDisplayUrl(book.cover_thumb_url || book.cover_url || ''))
                  .width(40)
                  .height(40)
                  .borderRadius(12)
                  .objectFit(ImageFit.Cover)
              } else {
                Column() {
                  SymbolGlyph(book.is_default ? $r('sys.symbol.bookmark_fill') : $r('sys.symbol.book_pages_fill'))
                    .fontSize(18)
                    .fontColor(['#FFFFFF'])
                }
                .width(40)
                .height(40)
                .borderRadius(12)
                .justifyContent(FlexAlign.Center)
                .backgroundColor(book.cover_color || '#0A59F7')
              }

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
          }
        }, (b: EventBookItem) => `${b.id}_${b.event_count}_${b.pending_todo_count}`)
      }
      .width('100%')
      .constraintSize({ maxHeight: 340 })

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
    .padding({ left: 16, right: 16, top: 14, bottom: 28 })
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
      Column() {
        // Top Header Bar
        Row({ space: 8 }) {
          Row({ space: 6 }) {
            if (this.appState.getActiveBook()?.cover_thumb_url || this.appState.getActiveBook()?.cover_url) {
              Image(MediaUrlHelper.resolveDisplayUrl(
                this.appState.getActiveBook()?.cover_thumb_url || this.appState.getActiveBook()?.cover_url || ''
              ))
                .width(24)
                .height(24)
                .borderRadius(7)
                .objectFit(ImageFit.Cover)
            } else {
              Circle({ width: 10, height: 10 })
                .fill(this.appState.getActiveBook()?.cover_color || '#0A59F7')
            }
            Text(this.appState.getActiveBook()?.name || '事件簿')
              .fontSize(20)
              .fontWeight(FontWeight.Bold)
              .fontColor($r('app.color.color_text_primary'))
              .maxLines(1)
              .textOverflow({ overflow: TextOverflow.Ellipsis })
              .constraintSize({ maxWidth: 165 })
            SymbolGlyph($r('sys.symbol.chevron_down'))
              .fontSize(14)
              .fontColor([$r('app.color.color_text_secondary')])
          }
          .padding({ left: 10, right: 12, top: 8, bottom: 8 })
          .borderRadius(999)
          .backgroundColor($r('app.color.color_bg'))
          .clickEffect({ scale: 0.96, level: ClickEffectLevel.LIGHT })
          .onClick(() => {
            this.showBookPicker = true
          })

          Blank()

          // Prominent "# 管理标签" circular icon button
          Button({ type: ButtonType.Circle }) {
            Text('#')
              .fontSize(17)
              .fontWeight(FontWeight.Bold)
              .fontColor($r('app.color.color_brand'))
          }
          .width(38)
          .height(38)
          .backgroundColor($r('app.color.color_brand_container'))
          .clickEffect({ scale: 0.92, level: ClickEffectLevel.LIGHT })
          .onClick(() => {
            HapticUtil.soft()
            this.showTagManage = true
          })

          // Search toggle button
          Button({ type: ButtonType.Circle }) {
            SymbolGlyph($r('sys.symbol.magnifyingglass'))
              .fontSize(17)
              .fontColor([this.showSearchBar ? $r('app.color.color_brand') : $r('app.color.color_text_primary')])
          }
          .width(38)
          .height(38)
          .backgroundColor($r('app.color.color_bg'))
          .onClick(() => {
            this.showSearchBar = !this.showSearchBar
            if (!this.showSearchBar && this.appState.eventSearchQuery.length > 0) {
              this.appState.setEventSearchQuery('')
            }
          })

          // Sync button
          Button({ type: ButtonType.Circle }) {
            SymbolGlyph($r('sys.symbol.arrow_clockwise'))
              .fontSize(17)
              .fontColor([$r('app.color.color_text_primary')])
          }
          .width(38)
          .height(38)
          .backgroundColor($r('app.color.color_bg'))
          .onClick(() => {
            HapticUtil.soft()
            void this.appState.refreshAllOnline()
          })
        }
        .width('100%')
        .padding({
          top: this.getTopAvoid() + 8,
          left: 16,
          right: 16,
          bottom: 8
        })

        // Optional Search Input
        if (this.showSearchBar) {
          Row({ space: 8 }) {
            TextInput({ placeholder: '搜索标题、正文、AI 总结…', text: this.appState.eventSearchQuery })
              .layoutWeight(1)
              .height(40)
              .borderRadius(12)
              .backgroundColor($r('app.color.color_bg'))
              .fontColor($r('app.color.color_text_primary'))
              .placeholderColor($r('app.color.color_text_tertiary'))
              .onChange((v: string): void => {
                this.appState.setEventSearchQuery(v)
              })
            if (this.appState.eventSearchQuery.length > 0) {
              Text('清除')
                .fontSize(13)
                .fontColor($r('app.color.color_brand'))
                .onClick(() => {
                  this.appState.setEventSearchQuery('')
                })
            }
          }
          .width('100%')
          .padding({ left: 16, right: 16, bottom: 8 })
        }

        // Segment Control (进行中 / 已归档) + Book Wall shortcut
        Row() {
          FlySegmentedSelector({ params: this.buildArchivedSegmentParams() })
          Blank()
          Row({ space: 4 }) {
            SymbolGlyph($r('sys.symbol.square_grid_2x2'))
              .fontSize(14)
              .fontColor([$r('app.color.color_text_secondary')])
            Text('全部簿')
              .fontSize(12.5)
              .fontWeight(FontWeight.Medium)
              .fontColor($r('app.color.color_text_secondary'))
          }
          .padding({ left: 10, right: 10, top: 7, bottom: 7 })
          .borderRadius(999)
          .backgroundColor($r('app.color.color_bg'))
          .onClick(() => {
            this.onOpenBookWall()
          })
        }
        .width('100%')
        .padding({ left: 16, right: 16, bottom: 8 })

        // Horizontal multi-select tag pills
        if (this.appState.bookTags.length > 0) {
          Scroll() {
            Row({ space: 8 }) {
              Text('全部')
                .fontSize(12.5)
                .fontWeight(this.appState.selectedTagIds.length === 0 ? FontWeight.Bold : FontWeight.Medium)
                .fontColor(this.appState.selectedTagIds.length === 0
                  ? $r('app.color.color_text_on_brand')
                  : $r('app.color.color_text_secondary'))
                .padding({ left: 12, right: 12, top: 6, bottom: 6 })
                .borderRadius(999)
                .backgroundColor(this.appState.selectedTagIds.length === 0
                  ? $r('app.color.color_brand')
                  : $r('app.color.color_bg'))
                .onClick(() => {
                  this.appState.clearTagFilters()
                })

              ForEach(this.appState.bookTags, (tag: TagItem) => {
                Row({ space: 5 }) {
                  Circle({ width: 7, height: 7 })
                    .fill(tag.color || '#0A59F7')
                  Text(`${tag.name} (${tag.event_count})`)
                    .fontSize(12.5)
                    .fontWeight(this.appState.selectedTagIds.indexOf(tag.id) >= 0
                      ? FontWeight.Bold
                      : FontWeight.Medium)
                    .fontColor(this.appState.selectedTagIds.indexOf(tag.id) >= 0
                      ? $r('app.color.color_on_brand_container')
                      : $r('app.color.color_text_secondary'))
                }
                .padding({ left: 10, right: 12, top: 6, bottom: 6 })
                .borderRadius(999)
                .backgroundColor(this.appState.selectedTagIds.indexOf(tag.id) >= 0
                  ? $r('app.color.color_brand_container')
                  : $r('app.color.color_bg'))
                .border({
                  width: 1,
                  color: this.appState.selectedTagIds.indexOf(tag.id) >= 0
                    ? $r('app.color.color_brand')
                    : Color.Transparent
                })
                .onClick(() => {
                  this.appState.toggleTagFilter(tag.id)
                })
              }, (tag: TagItem) => `${tag.id}_${tag.event_count}_${this.appState.selectedTagIds.indexOf(tag.id) >= 0}`)
            }
            .padding({ left: 16, right: 16 })
          }
          .scrollable(ScrollDirection.Horizontal)
          .scrollBar(BarState.Off)
          .width('100%')
          .padding({ bottom: 10 })
        }

        // Main Event Feed List
        Refresh({ refreshing: $$this.refreshing }) {
          if (this.appState.eventsLoading && this.appState.events.length === 0) {
            Column({ space: 12 }) {
              ForEach([1, 2, 3], (n: number) => {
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
              }, (n: number) => `sk_${n}`)
            }
            .width('100%')
            .padding({ left: 16, right: 16 })
          } else if (this.appState.events.length === 0) {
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
            .height('60%')
            .justifyContent(FlexAlign.Center)
          } else {
            List({ space: 12 }) {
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
            .width('100%')
            .height('100%')
            .padding({ left: 16, right: 16 })
            .contentEndOffset(AppConstants.TAB_BAR_CONTENT_END_OFFSET + this.getBottomAvoid())
            .scrollBar(BarState.Off)
          }
        }
        .layoutWeight(1)
        .onRefreshing(() => {
          void Promise.all([
            this.appState.refreshBooks(),
            this.appState.refreshBookTags(),
            this.appState.refreshEvents()
          ]).finally((): void => {
            this.refreshing = false
          })
        })
      }
      .width('100%')
      .height('100%')
      .backgroundColor($r('app.color.color_page_bg'))
      .bindSheet($$this.showBookPicker, this.buildBookPickerSheet(), {
        detents: [SheetSize.MEDIUM, SheetSize.LARGE],
        dragBar: true,
        showClose: false
      })
      .bindSheet($$this.showTagManage, this.buildTagManageSheet(), {
        detents: [SheetSize.MEDIUM, SheetSize.LARGE],
        dragBar: true,
        showClose: false
      })
      .bindSheet($$this.showCreateBook, this.buildCreateBookSheet(), {
        detents: [SheetSize.LARGE],
        dragBar: true,
        showClose: false
      })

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
