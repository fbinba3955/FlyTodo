import { DeleteEventConfirmPanel } from '../components/DeleteEventConfirmPanel'
import { EventCardView } from '../components/EventCardView'
import { EventBookItem, EventImageItem, EventItem, TagItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { AppStateStore } from '../services/AppStateStore'
import { HapticUtil } from '../utils/HapticUtil'

@ComponentV2
export struct NotesTabView {
  @Param onOpenEventDetail: (eventId: string) => void = () => {}
  @Param onCreateNote: (bookId: string) => void = () => {}

  @Local private showSearchBar: boolean = false
  @Local private refreshing: boolean = false
  @Local private deleteTargetNote?: EventItem = undefined

  private readonly appState: AppStateStore = AppStateStore.getInstance()

  private getTopAvoid(): number {
    return AppStorage.get<number>(AppConstants.TOP_AVOID_HEIGHT) ?? 0
  }

  private getBottomAvoid(): number {
    return AppStorage.get<number>(AppConstants.BOTTOM_AVOID_HEIGHT) ?? 0
  }

  private getTotalNoteCount(): number {
    let total = 0
    for (let i = 0; i < this.appState.books.length; i++) {
      total += (this.appState.books[i].note_count ?? 0)
    }
    return total
  }

  private async executeDelete(noteItem: EventItem): Promise<void> {
    this.deleteTargetNote = undefined
    try {
      await FlyTodoApiClient.getInstance().deleteEvent(noteItem.id, true)
      this.appState.removeEventFromList(noteItem.id)
      void this.appState.refreshBooks()
      void this.appState.refreshBookTags()
      this.appState.showToast('笔记已删除')
    } catch (_) {
      this.appState.showToast('删除笔记失败')
    }
  }

  @Builder
  private buildSwipeActions(noteItem: EventItem) {
    Row({ space: 8 }) {
      Button('删除')
        .height('100%')
        .width(68)
        .borderRadius(16)
        .fontSize(13)
        .fontWeight(FontWeight.Medium)
        .backgroundColor($r('app.color.color_error'))
        .fontColor('#FFFFFF')
        .onClick(() => {
          HapticUtil.soft()
          this.deleteTargetNote = noteItem
        })
    }
    .padding({ left: 8 })
  }

  build() {
    Stack({ alignContent: Alignment.Center }) {
      Column() {
        // Top Header
        Row({ space: 8 }) {
          Text('笔记')
            .fontSize(24)
            .fontWeight(FontWeight.Bold)
            .fontColor($r('app.color.color_text_primary'))

          Blank()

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
            if (!this.showSearchBar && this.appState.notesSearchQuery.length > 0) {
              this.appState.setNotesSearchQuery('')
            }
          })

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
            void Promise.all([this.appState.refreshBooks(), this.appState.refreshNotes()])
          })

          Button('+ 新建笔记')
            .height(36)
            .padding({ left: 12, right: 12 })
            .fontSize(12.5)
            .fontWeight(600)
            .backgroundColor($r('app.color.color_brand'))
            .fontColor($r('app.color.color_text_on_brand'))
            .borderRadius(999)
            .clickEffect({ scale: 0.94, level: ClickEffectLevel.LIGHT })
            .onClick(() => {
              HapticUtil.click()
              this.onCreateNote(this.appState.notesBookFilterId || this.appState.activeBookId)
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
            TextInput({ placeholder: '搜索笔记标题、正文或 AI 总结…', text: this.appState.notesSearchQuery })
              .layoutWeight(1)
              .height(40)
              .borderRadius(12)
              .backgroundColor($r('app.color.color_bg'))
              .fontColor($r('app.color.color_text_primary'))
              .placeholderColor($r('app.color.color_text_tertiary'))
              .onChange((v: string): void => {
                this.appState.setNotesSearchQuery(v)
              })
            if (this.appState.notesSearchQuery.length > 0) {
              Text('清除')
                .fontSize(13)
                .fontColor($r('app.color.color_brand'))
                .onClick(() => {
                  this.appState.setNotesSearchQuery('')
                })
            }
          }
          .width('100%')
          .padding({ left: 16, right: 16, bottom: 8 })
        }

        // Horizontal Book Filter Pills (全部事件簿 + 各事件簿与 note_count)
        Scroll() {
          Row({ space: 8 }) {
            Row({ space: 4 }) {
              Text(`全部事件簿 (${this.getTotalNoteCount()})`)
                .fontSize(12.5)
                .fontWeight(!this.appState.notesBookFilterId ? FontWeight.Bold : FontWeight.Medium)
                .fontColor(!this.appState.notesBookFilterId
                  ? $r('app.color.color_text_on_brand')
                  : $r('app.color.color_text_secondary'))
            }
            .padding({ left: 12, right: 12, top: 7, bottom: 7 })
            .borderRadius(999)
            .backgroundColor(!this.appState.notesBookFilterId
              ? $r('app.color.color_brand')
              : $r('app.color.color_bg'))
            .onClick(() => {
              HapticUtil.soft()
              this.appState.setNotesBookFilter('')
            })

            ForEach(this.appState.books, (book: EventBookItem) => {
              Row({ space: 5 }) {
                Circle({ width: 7, height: 7 })
                  .fill(book.cover_color || '#0A59F7')
                Text(`${book.name} (${book.note_count ?? 0})`)
                  .fontSize(12.5)
                  .fontWeight(this.appState.notesBookFilterId === book.id ? FontWeight.Bold : FontWeight.Medium)
                  .fontColor(this.appState.notesBookFilterId === book.id
                    ? $r('app.color.color_on_brand_container')
                    : $r('app.color.color_text_secondary'))
              }
              .padding({ left: 10, right: 12, top: 7, bottom: 7 })
              .borderRadius(999)
              .backgroundColor(this.appState.notesBookFilterId === book.id
                ? $r('app.color.color_brand_container')
                : $r('app.color.color_bg'))
              .border({
                width: 1,
                color: this.appState.notesBookFilterId === book.id
                  ? $r('app.color.color_brand')
                  : Color.Transparent
              })
              .onClick(() => {
                HapticUtil.soft()
                this.appState.setNotesBookFilter(book.id)
              })
            }, (b: EventBookItem) => `${b.id}_${b.note_count ?? 0}_${this.appState.notesBookFilterId === b.id}`)
          }
          .padding({ left: 16, right: 16 })
        }
        .scrollable(ScrollDirection.Horizontal)
        .scrollBar(BarState.Off)
        .width('100%')
        .padding({ bottom: 8 })

        // Optional Book Tag Filter Pills when a specific book is chosen
        if (this.appState.notesBookFilterId && this.appState.notesTags.length > 0) {
          Scroll() {
            Row({ space: 8 }) {
              Text('全部标签')
                .fontSize(12)
                .fontWeight(this.appState.notesSelectedTagIds.length === 0 ? FontWeight.Bold : FontWeight.Medium)
                .fontColor(this.appState.notesSelectedTagIds.length === 0
                  ? $r('app.color.color_on_brand_container')
                  : $r('app.color.color_text_secondary'))
                .padding({ left: 10, right: 10, top: 5, bottom: 5 })
                .borderRadius(999)
                .backgroundColor(this.appState.notesSelectedTagIds.length === 0
                  ? $r('app.color.color_brand_container')
                  : $r('app.color.color_bg'))
                .onClick(() => {
                  this.appState.clearNotesTagFilters()
                })

              ForEach(this.appState.notesTags, (tag: TagItem) => {
                Row({ space: 4 }) {
                  Circle({ width: 6, height: 6 }).fill(tag.color || '#0A59F7')
                  Text(tag.name)
                    .fontSize(12)
                    .fontColor(this.appState.notesSelectedTagIds.indexOf(tag.id) >= 0
                      ? $r('app.color.color_on_brand_container')
                      : $r('app.color.color_text_secondary'))
                }
                .padding({ left: 9, right: 10, top: 5, bottom: 5 })
                .borderRadius(999)
                .backgroundColor(this.appState.notesSelectedTagIds.indexOf(tag.id) >= 0
                  ? $r('app.color.color_brand_container')
                  : $r('app.color.color_bg'))
                .border({
                  width: 1,
                  color: this.appState.notesSelectedTagIds.indexOf(tag.id) >= 0
                    ? $r('app.color.color_brand')
                    : Color.Transparent
                })
                .onClick(() => {
                  this.appState.toggleNotesTagFilter(tag.id)
                })
              }, (t: TagItem) => `${t.id}_${this.appState.notesSelectedTagIds.indexOf(t.id) >= 0}`)
            }
            .padding({ left: 16, right: 16 })
          }
          .scrollable(ScrollDirection.Horizontal)
          .scrollBar(BarState.Off)
          .width('100%')
          .padding({ bottom: 8 })
        }

        // Notes List
        Refresh({ refreshing: $$this.refreshing }) {
          if (this.appState.notesLoading && this.appState.notes.length === 0) {
            Column({ space: 12 }) {
              ForEach([1, 2, 3], (n: number) => {
                Column({ space: 10 }) {
                  Row().width('55%').height(18).borderRadius(6).backgroundColor($r('app.color.skeleton_base'))
                  Row().width('90%').height(14).borderRadius(6).backgroundColor($r('app.color.skeleton_base'))
                  Row().width('45%').height(14).borderRadius(6).backgroundColor($r('app.color.skeleton_base'))
                }
                .width('100%')
                .padding(16)
                .borderRadius(20)
                .backgroundColor($r('app.color.color_bg'))
                .alignItems(HorizontalAlign.Start)
              }, (n: number) => `nsk_${n}`)
            }
            .width('100%')
            .padding({ left: 16, right: 16 })
          } else if (this.appState.notes.length === 0) {
            Column({ space: 10 }) {
              SymbolGlyph($r('sys.symbol.doc_plaintext'))
                .fontSize(44)
                .fontColor([$r('app.color.color_text_tertiary')])
              Text('还没有沉淀下来的笔记')
                .fontSize(16)
                .fontWeight(FontWeight.Medium)
                .fontColor($r('app.color.color_text_secondary'))
              Text('可直接点击「+ 新建笔记」，或在事件流中点击「转笔记」将重要事件转为长期知识沉淀')
                .fontSize(13)
                .lineHeight(20)
                .fontColor($r('app.color.color_text_tertiary'))
                .textAlign(TextAlign.Center)
                .padding({ left: 28, right: 28 })
            }
            .width('100%')
            .height('58%')
            .justifyContent(FlexAlign.Center)
          } else {
            List({ space: 12 }) {
              ForEach(this.appState.notes, (noteItem: EventItem) => {
                ListItem() {
                  EventCardView({
                    event: noteItem,
                    profileId: this.appState.activeProfile?.profileId ?? '',
                    showBookBadge: !this.appState.notesBookFilterId,
                    onCardClick: () => {
                      this.onOpenEventDetail(noteItem.id)
                    },
                    onImageClick: (imgs: EventImageItem[], index: number) => {
                      this.appState.openImageLightbox(imgs, index)
                    },
                    onDeleteClick: () => {
                      this.deleteTargetNote = noteItem
                    }
                  })
                }
                .swipeAction({
                  end: {
                    builder: () => {
                      this.buildSwipeActions(noteItem)
                    }
                  }
                })
              }, (ev: EventItem) => `${ev.id}_${ev.updated_at}_${ev.ai_status}_${ev.entry_type ?? 'note'}`)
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
            this.appState.refreshNotes()
          ]).finally((): void => {
            this.refreshing = false
          })
        })
      }
      .width('100%')
      .height('100%')
      .backgroundColor($r('app.color.color_page_bg'))

      if (this.deleteTargetNote) {
        DeleteEventConfirmPanel({
          eventTitle: this.deleteTargetNote.title || this.deleteTargetNote.note.substring(0, 20),
          todoCount: 0,
          onCancel: () => {
            this.deleteTargetNote = undefined
          },
          onConfirm: () => {
            void this.executeDelete(this.deleteTargetNote!)
          }
        })
      }
    }
    .width('100%')
    .height('100%')
  }
}
