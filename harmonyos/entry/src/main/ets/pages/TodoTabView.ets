import { TodoEditorSheet } from '../components/TodoEditorSheet'
import { LuminousChip } from '../designsystem/LuminousChip'
import { EventBookItem, TodoItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { TodoTabActionController } from '../model/HomeTabControllers'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { MediaUrlHelper } from '../network/MediaUrlHelper'
import { AppStateStore } from '../services/AppStateStore'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { HapticUtil } from '../utils/HapticUtil'

interface TodoViewTabMeta {
  key: string
  label: string
}

const TODO_VIEWS: TodoViewTabMeta[] = [
  { key: 'all', label: '全部' },
  { key: 'today', label: '今日' },
  { key: 'upcoming', label: '即将到期' },
  { key: 'overdue', label: '已逾期' },
  { key: 'completed', label: '已完成' }
]

@ComponentV2
export struct TodoTabView {
  @Param controller: TodoTabActionController = new TodoTabActionController()
  @Param onOpenEventDetail: (eventId: string) => void = () => {}

  @Local private quickTitle: string = ''
  @Local private addingQuick: boolean = false
  @Local private refreshing: boolean = false
  @Local private showSearchBar: boolean = false
  @Local private showTodoEditor: boolean = false
  @Local private editingTodo?: TodoItem = undefined
  @Local private showBookFilterSheet: boolean = false

  private readonly appState: AppStateStore = AppStateStore.getInstance()

  aboutToAppear(): void {
    this.controller.toggleSearch = (): void => {
      this.showSearchBar = !this.showSearchBar
      this.controller.onSearchStateChanged(this.showSearchBar)
      if (this.showSearchBar) {
        this.controller.scroller.scrollToIndex(0, true)
      } else if (this.appState.todoSearchQuery.length > 0) {
        this.appState.setTodoSearchQuery('')
      }
    }
    this.controller.openBookFilter = (): void => {
      this.showBookFilterSheet = true
    }
    this.controller.openCreateTodo = (): void => {
      this.editingTodo = undefined
      this.showTodoEditor = true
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

  private getPriorityColor(priority: string): ResourceColor {
    if (priority === 'high') {
      return $r('app.color.color_error')
    }
    if (priority === 'medium') {
      return $r('app.color.color_warning')
    }
    return $r('app.color.color_text_tertiary')
  }

  private async submitQuickTodo(): Promise<void> {
    const cleaned = this.quickTitle.trim()
    if (!cleaned || this.addingQuick) {
      return
    }
    this.addingQuick = true
    try {
      const targetBook = this.appState.todoBookFilterId || this.appState.activeBookId || undefined
      await FlyTodoApiClient.getInstance().createTodo({
        book_id: targetBook,
        title: cleaned,
        description: '',
        priority: 'medium',
        due_at: null,
        remind_at: null
      })
      this.quickTitle = ''
      HapticUtil.soft()
      await this.appState.refreshTodos()
      void this.appState.refreshBooks()
      void this.appState.syncReminders()
    } catch (_) {
      this.appState.showToast('快速添加待办失败')
    } finally {
      this.addingQuick = false
    }
  }

  @Builder
  private buildTodoEditorSheet() {
    TodoEditorSheet({
      editingTodo: this.editingTodo,
      defaultBookId: this.appState.todoBookFilterId || this.appState.activeBookId,
      onSaved: () => {
        this.showTodoEditor = false
        this.editingTodo = undefined
        void this.appState.refreshTodos()
        void this.appState.refreshBooks()
        void this.appState.syncReminders()
      },
      onDeleted: () => {
        this.showTodoEditor = false
        this.editingTodo = undefined
        void this.appState.refreshTodos()
        void this.appState.refreshBooks()
        void this.appState.syncReminders()
      },
      onClose: () => {
        this.showTodoEditor = false
        this.editingTodo = undefined
      }
    })
  }

  @Builder
  private buildBookFilterSheet() {
    Column({ space: 10 }) {
      Text('按事件簿筛选待办')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .width('100%')

      Row({ space: 10 }) {
        Stack({ alignContent: Alignment.Center }) {
          Row()
            .width(30)
            .height(30)
            .borderRadius(9)
            .backgroundColor($r('app.color.color_brand_container'))
          SymbolGlyph($r('sys.symbol.book_pages_fill'))
            .fontSize(15)
            .fontColor([$r('app.color.color_brand')])
        }
        Text('全部事件簿')
          .fontSize(15)
          .fontWeight(FontWeight.Medium)
          .fontColor($r('app.color.color_text_primary'))
          .layoutWeight(1)
        if (!this.appState.todoBookFilterId) {
          SymbolGlyph($r('sys.symbol.checkmark')).fontSize(18).fontColor([$r('app.color.color_brand')])
        }
      }
      .width('100%')
      .padding(14)
      .borderRadius(14)
      .backgroundColor($r('app.color.color_bg'))
      .border({
        width: !this.appState.todoBookFilterId ? 1.5 : 1,
        color: !this.appState.todoBookFilterId ? $r('app.color.color_brand') : $r('app.color.color_outline')
      })
      .alignItems(VerticalAlign.Center)
      .onClick(() => {
        this.showBookFilterSheet = false
        this.appState.setTodoBookFilter('')
      })

      ForEach(this.appState.books, (book: EventBookItem) => {
        Row({ space: 10 }) {
          if (this.getBookCoverUrl(book).length > 0) {
            Image(this.getBookCoverUrl(book))
              .width(30)
              .height(30)
              .borderRadius(9)
              .objectFit(ImageFit.Cover)
          } else {
            Stack({ alignContent: Alignment.Center }) {
              Row()
                .width(30)
                .height(30)
                .borderRadius(9)
                .backgroundColor(book.cover_color || '#0A59F7')
              SymbolGlyph(book.is_default ? $r('sys.symbol.bookmark_fill') : $r('sys.symbol.book_pages_fill'))
                .fontSize(14)
                .fontColor(['#FFFFFF'])
            }
          }
          Text(book.name)
            .fontSize(15)
            .fontColor($r('app.color.color_text_primary'))
            .layoutWeight(1)
          Text(`${book.pending_todo_count}`)
            .fontSize(12.5)
            .fontColor($r('app.color.color_text_tertiary'))
          if (this.appState.todoBookFilterId === book.id) {
            SymbolGlyph($r('sys.symbol.checkmark')).fontSize(18).fontColor([$r('app.color.color_brand')])
          }
        }
        .width('100%')
        .padding(14)
        .borderRadius(14)
        .backgroundColor($r('app.color.color_bg'))
        .border({
          width: this.appState.todoBookFilterId === book.id ? 1.5 : 1,
          color: this.appState.todoBookFilterId === book.id ? $r('app.color.color_brand') : $r('app.color.color_outline')
        })
        .alignItems(VerticalAlign.Center)
        .onClick(() => {
          this.showBookFilterSheet = false
          this.appState.setTodoBookFilter(book.id)
        })
      }, (b: EventBookItem) => `${b.id}_${b.updated_at}_${b.pending_todo_count}_${this.appState.todoBookFilterId === b.id}`)
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 28 })
    .backgroundColor($r('app.color.color_page_bg'))
  }

  build() {
    Stack({ alignContent: Alignment.Top }) {
      // Full-screen scrollable Todo List (scrolls underneath native HdsNavigation title bar)
      Refresh({ refreshing: $$this.refreshing }) {
        List({ space: 10, scroller: this.controller.scroller }) {
          // Scrollable Header: Search + 5 View Pills + Integrated Quick-Add Capsule (scrolls away on swipe-up!)
          ListItem() {
            Column({ space: 10 }) {
              if (this.showSearchBar) {
                Search({ value: this.appState.todoSearchQuery, placeholder: '搜索待办标题或描述…' })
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
                    this.appState.setTodoSearchQuery(v)
                  })
              }

              // 5 View Label Pills (consistent soft-blue LuminousChip style across all tabs)
              Scroll() {
                Row({ space: 8 }) {
                  ForEach(TODO_VIEWS, (tab: TodoViewTabMeta) => {
                    Row() {
                      LuminousChip({
                        chipHeight: 32,
                        horizontalPadding: 12,
                        luminousSurfaceColor: this.appState.todoView === tab.key
                          ? $r('app.color.accent_blue_soft')
                          : $r('app.color.luminous_chip_bg'),
                        luminousBorderColor: this.appState.todoView === tab.key
                          ? $r('app.color.accent_blue_border')
                          : $r('app.color.luminous_chip_border')
                      }) {
                        Row({ space: 5 }) {
                          Text(tab.label)
                            .fontSize(12.5)
                            .fontWeight(this.appState.todoView === tab.key ? FontWeight.Bold : FontWeight.Medium)
                            .fontColor(this.appState.todoView === tab.key
                              ? $r('app.color.accent_blue')
                              : $r('app.color.color_text_secondary'))

                          if (tab.key === 'overdue' && this.appState.overdueCount > 0) {
                            Text(`${this.appState.overdueCount}`)
                              .fontSize(10)
                              .fontWeight(FontWeight.Bold)
                              .fontColor('#FFFFFF')
                              .padding({ left: 5, right: 5, top: 1, bottom: 1 })
                              .borderRadius(999)
                              .backgroundColor($r('app.color.color_error'))
                          }
                        }
                        .alignItems(VerticalAlign.Center)
                      }
                    }
                    .onClick(() => {
                      HapticUtil.soft()
                      this.appState.setTodoView(tab.key)
                    })
                  }, (t: TodoViewTabMeta) => `${t.key}_${this.appState.todoView}_${this.appState.overdueCount}`)
                }
                .alignItems(VerticalAlign.Center)
                .padding({ top: 3, bottom: 3 })
              }
              .scrollable(ScrollDirection.Horizontal)
              .scrollBar(BarState.Off)
              .align(Alignment.Start)
              .width('100%')

              // Integrated 1-Line Quick Add Capsule
              Row({ space: 6 }) {
                TextInput({ placeholder: '快速添加一条待办，回车即存…', text: this.quickTitle })
                  .layoutWeight(1)
                  .height(42)
                  .backgroundColor(Color.Transparent)
                  .fontSize(14)
                  .fontColor($r('app.color.color_text_primary'))
                  .placeholderColor($r('app.color.color_text_tertiary'))
                  .onChange((v: string): void => {
                    this.quickTitle = v
                  })
                  .onSubmit(() => {
                    void this.submitQuickTodo()
                  })

                Row() {
                  if (this.addingQuick) {
                    LoadingProgress()
                      .width(18)
                      .height(18)
                      .color($r('app.color.accent_blue'))
                  } else {
                    SymbolGlyph($r('sys.symbol.plus'))
                      .fontSize(18)
                      .fontColor([this.quickTitle.trim().length > 0
                        ? $r('app.color.accent_blue')
                        : $r('app.color.color_icon_tertiary')])
                  }
                }
                .width(34)
                .height(34)
                .borderRadius(17)
                .justifyContent(FlexAlign.Center)
                .alignItems(VerticalAlign.Center)
                .backgroundColor(this.quickTitle.trim().length > 0
                  ? $r('app.color.accent_blue_soft')
                  : Color.Transparent)
                .clickEffect({ scale: 0.92, level: ClickEffectLevel.LIGHT })
                .onClick(() => {
                  if (!this.addingQuick && this.quickTitle.trim().length > 0) {
                    void this.submitQuickTodo()
                  }
                })
              }
              .width('100%')
              .padding({ left: 6, right: 8, top: 2, bottom: 2 })
              .borderRadius(16)
              .backgroundColor($r('app.color.color_bg'))
              .border({ width: 1, color: $r('app.color.color_outline') })
              .alignItems(VerticalAlign.Center)
            }
            .width('100%')
            .padding({ bottom: 2 })
          }

          if (this.appState.todosLoading && this.appState.todos.length === 0) {
            ForEach([1, 2, 3, 4], (n: number) => {
              ListItem() {
                Row({ space: 12 }) {
                  Circle({ width: 22, height: 22 }).fill($r('app.color.skeleton_base'))
                  Column({ space: 6 }) {
                    Row().width('70%').height(15).borderRadius(6).backgroundColor($r('app.color.skeleton_base'))
                    Row().width('40%').height(12).borderRadius(6).backgroundColor($r('app.color.skeleton_base'))
                  }
                  .alignItems(HorizontalAlign.Start)
                  .layoutWeight(1)
                }
                .width('100%')
                .padding(14)
                .borderRadius(18)
                .backgroundColor($r('app.color.color_bg'))
                .border({ width: 1, color: $r('app.color.color_outline') })
              }
            }, (n: number) => `tsk_${n}`)
          } else if (this.appState.todos.length === 0) {
            ListItem() {
              Column({ space: 8 }) {
                SymbolGlyph($r('sys.symbol.checkmark_circle'))
                  .fontSize(44)
                  .fontColor([$r('app.color.color_text_tertiary')])
                Text('当前视图没有待办事项')
                  .fontSize(16)
                  .fontWeight(FontWeight.Medium)
                  .fontColor($r('app.color.color_text_secondary'))
                Text('上方一键速记，或点击右下角「+」用 AI 从图文/语音中自动提取')
                  .fontSize(13)
                  .fontColor($r('app.color.color_text_tertiary'))
                  .textAlign(TextAlign.Center)
              }
              .width('100%')
              .padding({ top: 72, bottom: 72, left: 24, right: 24 })
              .justifyContent(FlexAlign.Center)
              .alignItems(HorizontalAlign.Center)
            }
          } else {
            ForEach(this.appState.todos, (todo: TodoItem) => {
              ListItem() {
                Row({ space: 10 }) {
                  // Left-aligned checkbox with 44vp touch target via responseRegion
                  Row() {
                    SymbolGlyph(todo.status === 'done'
                      ? $r('sys.symbol.checkmark_circle_fill')
                      : $r('sys.symbol.circle'))
                      .fontSize(22)
                      .fontColor([todo.status === 'done'
                        ? $r('app.color.color_brand')
                        : $r('app.color.chk_border')])
                  }
                  .width(24)
                  .height(32)
                  .justifyContent(FlexAlign.Start)
                  .alignItems(VerticalAlign.Center)
                  .responseRegion({ x: -10, y: -8, width: 44, height: 48 })
                  .onClick(() => {
                    HapticUtil.soft()
                    void this.appState.toggleTodoStatus(todo)
                  })

                  Column({ space: 5 }) {
                    Row({ space: 6 }) {
                      Circle({ width: 7, height: 7 })
                        .fill(this.getPriorityColor(todo.priority))
                      Text(todo.title)
                        .fontSize(15)
                        .fontWeight(FontWeight.Medium)
                        .fontColor(todo.status === 'done'
                          ? $r('app.color.color_text_tertiary')
                          : $r('app.color.color_text_primary'))
                        .decoration({
                          type: todo.status === 'done' ? TextDecorationType.LineThrough : TextDecorationType.None
                        })
                        .textAlign(TextAlign.Start)
                        .maxLines(2)
                        .textOverflow({ overflow: TextOverflow.Ellipsis })
                        .layoutWeight(1)
                    }
                    .width('100%')
                    .alignItems(VerticalAlign.Center)

                    Row({ space: 8 }) {
                      if (todo.due_at) {
                        Text(DateTimeUtil.formatDueLabel(todo.due_at))
                          .fontSize(12)
                          .fontWeight(DateTimeUtil.isOverdue(todo.due_at, todo.status)
                            ? 600
                            : FontWeight.Regular)
                          .fontColor(DateTimeUtil.isOverdue(todo.due_at, todo.status)
                            ? $r('app.color.color_error')
                            : $r('app.color.color_text_tertiary'))
                      }
                      if (todo.remind_at) {
                        Row({ space: 3 }) {
                          SymbolGlyph($r('sys.symbol.bell_fill'))
                            .fontSize(11)
                            .fontColor([$r('app.color.color_brand')])
                          Text(DateTimeUtil.formatDueLabel(todo.remind_at))
                            .fontSize(11.5)
                            .fontColor($r('app.color.color_brand'))
                        }
                      }
                      if (todo.book_name) {
                        Text(todo.book_name)
                          .fontSize(11.5)
                          .fontColor($r('app.color.color_text_tertiary'))
                          .maxLines(1)
                      }
                      if (todo.is_ai_generated) {
                        Text('AI')
                          .fontSize(10)
                          .fontWeight(FontWeight.Bold)
                          .fontColor($r('app.color.color_on_brand_container'))
                          .padding({ left: 5, right: 5, top: 1, bottom: 1 })
                          .borderRadius(999)
                          .backgroundColor($r('app.color.color_brand_container'))
                      }
                    }
                    .width('100%')
                  }
                  .layoutWeight(1)
                  .alignItems(HorizontalAlign.Start)

                  // Source event thumbnail or badge -> 1-tap jump to EventDetailNotePage
                  if (todo.event_id) {
                    if (todo.event_thumb_url) {
                      Image(MediaUrlHelper.resolveDisplayUrl(todo.event_thumb_url))
                        .width(38)
                        .height(38)
                        .objectFit(ImageFit.Cover)
                        .borderRadius(10)
                        .backgroundColor($r('app.color.bg_subtle'))
                        .onClick(() => {
                          this.onOpenEventDetail(todo.event_id!)
                        })
                    } else {
                      Row() {
                        SymbolGlyph($r('sys.symbol.doc_plaintext'))
                          .fontSize(16)
                          .fontColor([$r('app.color.color_brand')])
                      }
                      .width(36)
                      .height(36)
                      .justifyContent(FlexAlign.Center)
                      .borderRadius(10)
                      .backgroundColor($r('app.color.color_brand_container'))
                      .onClick(() => {
                        this.onOpenEventDetail(todo.event_id!)
                      })
                    }
                  }
                }
                .width('100%')
                .alignItems(VerticalAlign.Center)
                .padding({ left: 14, right: 14, top: 12, bottom: 12 })
                .borderRadius(20)
                .backgroundColor($r('app.color.color_bg'))
                .border({ width: 1, color: $r('app.color.color_outline') })
                .onClick(() => {
                  this.editingTodo = todo
                  this.showTodoEditor = true
                })
              }
            }, (todo: TodoItem) => `${todo.id}_${todo.status}_${todo.updated_at}`)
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
      .onRefreshing(() => {
        void this.appState.refreshTodos().finally((): void => {
          this.refreshing = false
        })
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

      Row().width(0).height(0).bindSheet($$this.showBookFilterSheet, this.buildBookFilterSheet(), {
        detents: [SheetSize.FIT_CONTENT],
        dragBar: true,
        showClose: false,
        backgroundColor: $r('app.color.color_page_bg'),
        onDisappear: () => {
          this.showBookFilterSheet = false
        }
      })
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.color_page_bg'))
  }
}
