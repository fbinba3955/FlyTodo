import { TodoEditorSheet } from '../components/TodoEditorSheet'
import { EventBookItem, TodoItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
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
  { key: 'today', label: '今日' },
  { key: 'upcoming', label: '即将到期' },
  { key: 'overdue', label: '已逾期' },
  { key: 'all', label: '全部' },
  { key: 'completed', label: '已完成' }
]

@ComponentV2
export struct TodoTabView {
  @Param onOpenEventDetail: (eventId: string) => void = () => {}

  @Local private quickTitle: string = ''
  @Local private addingQuick: boolean = false
  @Local private refreshing: boolean = false
  @Local private showTodoEditor: boolean = false
  @Local private editingTodo?: TodoItem = undefined
  @Local private showBookFilterSheet: boolean = false

  private readonly appState: AppStateStore = AppStateStore.getInstance()

  private getTopAvoid(): number {
    return AppStorage.get<number>(AppConstants.TOP_AVOID_HEIGHT) ?? 0
  }

  private getBottomAvoid(): number {
    return AppStorage.get<number>(AppConstants.BOTTOM_AVOID_HEIGHT) ?? 0
  }

  private getFilterBookLabel(): string {
    if (!this.appState.todoBookFilterId) {
      return '全部事件簿'
    }
    for (let i = 0; i < this.appState.books.length; i++) {
      if (this.appState.books[i].id === this.appState.todoBookFilterId) {
        return this.appState.books[i].name
      }
    }
    return '全部事件簿'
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
      const dueIso = this.appState.todoView === 'today' ? DateTimeUtil.todayAt(18, 0) : null
      await FlyTodoApiClient.getInstance().createTodo({
        book_id: targetBook,
        title: cleaned,
        description: '',
        priority: 'medium',
        due_at: dueIso,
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

      Row() {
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
      .onClick(() => {
        this.showBookFilterSheet = false
        this.appState.setTodoBookFilter('')
      })

      ForEach(this.appState.books, (book: EventBookItem) => {
        Row({ space: 10 }) {
          Circle({ width: 10, height: 10 }).fill(book.cover_color || '#0A59F7')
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
        .onClick(() => {
          this.showBookFilterSheet = false
          this.appState.setTodoBookFilter(book.id)
        })
      }, (b: EventBookItem) => b.id)
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 28 })
    .backgroundColor($r('app.color.color_page_bg'))
  }

  build() {
    Column() {
      // Top Header
      Row({ space: 8 }) {
        Text('待办')
          .fontSize(24)
          .fontWeight(FontWeight.Bold)
          .fontColor($r('app.color.color_text_primary'))

        Blank()

        Row({ space: 5 }) {
          Text(this.getFilterBookLabel())
            .fontSize(12.5)
            .fontWeight(FontWeight.Medium)
            .fontColor($r('app.color.color_text_secondary'))
            .maxLines(1)
            .constraintSize({ maxWidth: 110 })
            .textOverflow({ overflow: TextOverflow.Ellipsis })
          SymbolGlyph($r('sys.symbol.chevron_down'))
            .fontSize(12)
            .fontColor([$r('app.color.color_text_tertiary')])
        }
        .padding({ left: 11, right: 11, top: 7, bottom: 7 })
        .borderRadius(999)
        .backgroundColor($r('app.color.color_bg'))
        .onClick(() => {
          this.showBookFilterSheet = true
        })

        Button({ type: ButtonType.Circle }) {
          SymbolGlyph($r('sys.symbol.plus'))
            .fontSize(18)
            .fontColor([$r('app.color.color_brand')])
        }
        .width(38)
        .height(38)
        .backgroundColor($r('app.color.color_brand_container'))
        .onClick(() => {
          this.editingTodo = undefined
          this.showTodoEditor = true
        })
      }
      .width('100%')
      .padding({
        top: this.getTopAvoid() + 8,
        left: 16,
        right: 16,
        bottom: 8
      })

      // 5 View Pills (今日 / 即将到期 / 已逾期 / 全部 / 已完成)
      Scroll() {
        Row({ space: 8 }) {
          ForEach(TODO_VIEWS, (tab: TodoViewTabMeta) => {
            Row({ space: 5 }) {
              Text(tab.label)
                .fontSize(13)
                .fontWeight(this.appState.todoView === tab.key ? FontWeight.Bold : FontWeight.Medium)
                .fontColor(this.appState.todoView === tab.key
                  ? $r('app.color.color_text_on_brand')
                  : $r('app.color.color_text_secondary'))

              if (tab.key === 'overdue' && this.appState.overdueCount > 0) {
                Text(`${this.appState.overdueCount}`)
                  .fontSize(10.5)
                  .fontWeight(FontWeight.Bold)
                  .fontColor('#FFFFFF')
                  .padding({ left: 6, right: 6, top: 1, bottom: 1 })
                  .borderRadius(999)
                  .backgroundColor($r('app.color.color_error'))
              }
            }
            .padding({ left: 13, right: 13, top: 7, bottom: 7 })
            .borderRadius(999)
            .backgroundColor(this.appState.todoView === tab.key
              ? $r('app.color.color_brand')
              : $r('app.color.color_bg'))
            .onClick(() => {
              HapticUtil.soft()
              this.appState.setTodoView(tab.key)
            })
          }, (t: TodoViewTabMeta) => `${t.key}_${this.appState.todoView}_${this.appState.overdueCount}`)
        }
        .padding({ left: 16, right: 16 })
      }
      .scrollable(ScrollDirection.Horizontal)
      .scrollBar(BarState.Off)
      .width('100%')
      .padding({ bottom: 10 })

      // 1-Line Quick Add Bar
      Row({ space: 8 }) {
        TextInput({ placeholder: '快速添加一条待办，回车即存…', text: this.quickTitle })
          .layoutWeight(1)
          .height(42)
          .borderRadius(14)
          .backgroundColor($r('app.color.color_bg'))
          .fontColor($r('app.color.color_text_primary'))
          .placeholderColor($r('app.color.color_text_tertiary'))
          .onChange((v: string): void => {
            this.quickTitle = v
          })
          .onSubmit(() => {
            void this.submitQuickTodo()
          })

        Button(this.addingQuick ? '…' : '添加')
          .height(42)
          .fontSize(13.5)
          .fontWeight(FontWeight.Medium)
          .borderRadius(14)
          .backgroundColor($r('app.color.color_brand'))
          .fontColor($r('app.color.color_text_on_brand'))
          .enabled(!this.addingQuick && this.quickTitle.trim().length > 0)
          .onClick(() => {
            void this.submitQuickTodo()
          })
      }
      .width('100%')
      .padding({ left: 16, right: 16, bottom: 10 })

      // Todo List
      Refresh({ refreshing: $$this.refreshing }) {
        if (this.appState.todosLoading && this.appState.todos.length === 0) {
          Column({ space: 10 }) {
            ForEach([1, 2, 3, 4], (n: number) => {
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
            }, (n: number) => `tsk_${n}`)
          }
          .width('100%')
          .padding({ left: 16, right: 16 })
        } else if (this.appState.todos.length === 0) {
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
          .height('56%')
          .padding({ left: 24, right: 24 })
          .justifyContent(FlexAlign.Center)
        } else {
          List({ space: 10 }) {
            ForEach(this.appState.todos, (todo: TodoItem) => {
              ListItem() {
                Row({ space: 10 }) {
                  // 44vp touch target checkbox
                  Row() {
                    SymbolGlyph(todo.status === 'done'
                      ? $r('sys.symbol.checkmark_circle_fill')
                      : $r('sys.symbol.circle'))
                      .fontSize(22)
                      .fontColor([todo.status === 'done'
                        ? $r('app.color.color_brand')
                        : $r('app.color.chk_border')])
                  }
                  .width(44)
                  .height(44)
                  .justifyContent(FlexAlign.Center)
                  .alignItems(VerticalAlign.Center)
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
                        .maxLines(2)
                        .textOverflow({ overflow: TextOverflow.Ellipsis })
                        .layoutWeight(1)
                    }
                    .width('100%')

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
                .padding({ left: 6, right: 14, top: 10, bottom: 10 })
                .borderRadius(20)
                .backgroundColor($r('app.color.color_bg'))
                .onClick(() => {
                  this.editingTodo = todo
                  this.showTodoEditor = true
                })
              }
            }, (todo: TodoItem) => `${todo.id}_${todo.status}_${todo.updated_at}`)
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
        void this.appState.refreshTodos().finally((): void => {
          this.refreshing = false
        })
      })
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.color_page_bg'))
    .bindSheet($$this.showTodoEditor, this.buildTodoEditorSheet(), {
      detents: [SheetSize.MEDIUM, SheetSize.LARGE],
      dragBar: true,
      showClose: false
    })
    .bindSheet($$this.showBookFilterSheet, this.buildBookFilterSheet(), {
      detents: [SheetSize.MEDIUM],
      dragBar: true,
      showClose: false
    })
  }
}
