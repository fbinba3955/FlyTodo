import { DeleteEventConfirmPanel } from '../components/DeleteEventConfirmPanel'
import { EventCardView } from '../components/EventCardView'
import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { FlyImmersiveGlassPanel } from '../designsystem/FlyImmersiveGlassPanel'
import { LuminousChip } from '../designsystem/LuminousChip'
import { EventBookItem, EventImageItem, EventItem, TagItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { NotesTabActionController } from '../model/HomeTabControllers'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { MediaUrlHelper } from '../network/MediaUrlHelper'
import { AppStateStore } from '../services/AppStateStore'
import { HapticUtil } from '../utils/HapticUtil'

@ComponentV2
export struct NotesTabView {
  @Param controller: NotesTabActionController = new NotesTabActionController()
  @Param onOpenEventDetail: (eventId: string) => void = () => {}

  @Local private showSearchBar: boolean = false
  @Local private showAllTagsPanel: boolean = false
  @Local private refreshing: boolean = false
  @Local private deleteTargetNote?: EventItem = undefined

  private readonly appState: AppStateStore = AppStateStore.getInstance()

  aboutToAppear(): void {
    this.controller.toggleSearch = (): void => {
      this.showSearchBar = !this.showSearchBar
      this.controller.onSearchStateChanged(this.showSearchBar)
      if (this.showSearchBar) {
        this.controller.scroller.scrollToIndex(0, true)
      } else if (this.appState.notesSearchQuery.length > 0) {
        this.appState.setNotesSearchQuery('')
      }
    }
    this.controller.refresh = (): void => {
      void Promise.all([this.appState.refreshBooks(), this.appState.refreshNotes()])
    }
    this.controller.onSearchStateChanged(this.showSearchBar)
  }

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

  private getBookCoverUrl(book: EventBookItem): string {
    return MediaUrlHelper.resolveBookCoverUrl(book.cover_thumb_url, book.cover_url, book.updated_at)
  }

  private isNoteTagSelected(tagId: string): boolean {
    return this.appState.notesSelectedTagIds.indexOf(tagId) >= 0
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
  private buildAllBooksChipContent() {
    Text(`全部事件簿 (${this.getTotalNoteCount()})`)
      .fontSize(12.5)
      .fontWeight(!this.appState.notesBookFilterId ? FontWeight.Bold : FontWeight.Medium)
      .fontColor(!this.appState.notesBookFilterId
        ? $r('app.color.accent_blue')
        : $r('app.color.color_text_secondary'))
      .maxLines(1)
  }

  @Builder
  private buildBookFilterChipContent(book: EventBookItem, selected: boolean) {
    Row({ space: 6 }) {
      if (this.getBookCoverUrl(book).length > 0) {
        Image(this.getBookCoverUrl(book))
          .width(16)
          .height(16)
          .borderRadius(5)
          .objectFit(ImageFit.Cover)
          .backgroundColor($r('app.color.bg_subtle'))
      } else {
        Circle({ width: 7, height: 7 })
          .fill(book.cover_color || '#0A59F7')
      }
      Text(`${book.name} (${book.note_count ?? 0})`)
        .fontSize(12.5)
        .fontWeight(selected ? FontWeight.Bold : FontWeight.Medium)
        .fontColor(selected ? $r('app.color.accent_blue') : $r('app.color.color_text_secondary'))
        .maxLines(1)
    }
    .alignItems(VerticalAlign.Center)
  }

  @Builder
  private buildAllTagsChipContent() {
    Row({ space: 3 }) {
      Text('全部标签')
        .fontSize(12.5)
        .fontWeight(this.appState.notesSelectedTagIds.length === 0 ? FontWeight.Bold : FontWeight.Medium)
        .fontColor(this.appState.notesSelectedTagIds.length === 0
          ? $r('app.color.accent_blue')
          : $r('app.color.color_text_secondary'))
        .maxLines(1)
      if (this.appState.notesSelectedTagIds.length === 0) {
        SymbolGlyph($r('sys.symbol.chevron_down'))
          .fontSize(11)
          .fontColor([$r('app.color.accent_blue')])
      }
    }
    .alignItems(VerticalAlign.Center)
  }

  @Builder
  private buildNoteTagChipContent(name: string, selected: boolean) {
    Text(`# ${name}`)
      .fontSize(12.5)
      .fontWeight(selected ? FontWeight.Bold : FontWeight.Medium)
      .fontColor(selected ? $r('app.color.accent_blue') : $r('app.color.color_text_secondary'))
      .maxLines(1)
  }

  @Builder
  private buildAllTagsPanelBody() {
    Column({ space: 12 }) {
      Row() {
        Text(`全部标签 (${this.appState.notesTags.length})`)
          .fontSize(17)
          .fontWeight(FontWeight.Bold)
          .fontColor($r('app.color.color_text_primary'))
          .layoutWeight(1)
      }
      .width('100%')

      Text('支持多选标签筛选当前事件簿笔记')
        .fontSize(12.5)
        .fontColor($r('app.color.color_text_tertiary'))
        .width('100%')

      Scroll() {
        Flex({ wrap: FlexWrap.Wrap }) {
          ForEach(this.appState.notesTags, (tag: TagItem) => {
            Row({ space: 6 }) {
              Circle({ width: 7, height: 7 })
                .fill(tag.color || '#0A59F7')
              Text(tag.event_count > 0 ? `${tag.name} (${tag.event_count})` : tag.name)
                .fontSize(13)
                .fontWeight(this.isNoteTagSelected(tag.id) ? FontWeight.Bold : FontWeight.Medium)
                .fontColor(this.isNoteTagSelected(tag.id)
                  ? $r('app.color.accent_blue')
                  : $r('app.color.color_text_primary'))
                .maxLines(1)
              if (this.isNoteTagSelected(tag.id)) {
                SymbolGlyph($r('sys.symbol.checkmark'))
                  .fontSize(12)
                  .fontColor([$r('app.color.accent_blue')])
              }
            }
            .height(34)
            .padding({ left: 10, right: 11 })
            .borderRadius(999)
            .backgroundColor(this.isNoteTagSelected(tag.id)
              ? $r('app.color.accent_blue_soft')
              : $r('app.color.luminous_chip_bg'))
            .border({
              width: 1,
              color: this.isNoteTagSelected(tag.id)
                ? $r('app.color.accent_blue_border')
                : $r('app.color.luminous_chip_border')
            })
            .alignItems(VerticalAlign.Center)
            .margin({ right: 8, bottom: 8 })
            .clickEffect({ scale: 0.96, level: ClickEffectLevel.LIGHT })
            .onClick(() => {
              HapticUtil.soft()
              this.appState.toggleNotesTagFilter(tag.id)
            })
          }, (tag: TagItem) => `nall_${tag.id}_${tag.event_count}_${this.isNoteTagSelected(tag.id)}`)
        }
        .width('100%')
      }
      .width('100%')
      .constraintSize({ maxHeight: 260 })
      .scrollBar(BarState.Off)

      Row({ space: 10 }) {
        Column() {
          FlyGlassActionButton({
            text: '清空全部',
            buttonType: FlyGlassActionButtonType.Secondary,
            clickAction: () => {
              HapticUtil.soft()
              this.appState.clearNotesTagFilters()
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
      // Full-screen Refresh + Unified Scrollable List (scrolls underneath native HdsNavigation title bar)
      Refresh({ refreshing: $$this.refreshing }) {
        List({ space: 12, scroller: this.controller.scroller }) {
            // Item 0: Scrollable Header Group (Optional Search + Book Filter + Tag Filter)
            ListItem() {
              Column({ space: 8 }) {
                if (this.showSearchBar) {
                  Search({ value: this.appState.notesSearchQuery, placeholder: '搜索笔记标题、正文或 AI 总结…' })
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
                      this.appState.setNotesSearchQuery(v)
                    })
                }

                // Horizontal Book Filter Pills using LuminousChip (chipHeight: 32) + server cover icons
                Scroll() {
                  Row({ space: 8 }) {
                    Row() {
                      LuminousChip({
                        chipHeight: 32,
                        horizontalPadding: 12,
                        luminousSurfaceColor: !this.appState.notesBookFilterId
                          ? $r('app.color.accent_blue_soft')
                          : $r('app.color.luminous_chip_bg'),
                        luminousBorderColor: !this.appState.notesBookFilterId
                          ? $r('app.color.accent_blue_border')
                          : $r('app.color.luminous_chip_border'),
                        luminousContent: () => {
                          this.buildAllBooksChipContent()
                        }
                      })
                    }
                    .onClick(() => {
                      HapticUtil.soft()
                      this.appState.setNotesBookFilter('')
                    })

                    ForEach(this.appState.books, (book: EventBookItem) => {
                      Row() {
                        LuminousChip({
                          chipHeight: 32,
                          horizontalPadding: 10,
                          luminousSurfaceColor: this.appState.notesBookFilterId === book.id
                            ? $r('app.color.accent_blue_soft')
                            : $r('app.color.luminous_chip_bg'),
                          luminousBorderColor: this.appState.notesBookFilterId === book.id
                            ? $r('app.color.accent_blue_border')
                            : $r('app.color.luminous_chip_border'),
                          luminousContent: () => {
                            this.buildBookFilterChipContent(book, this.appState.notesBookFilterId === book.id)
                          }
                        })
                      }
                      .onClick(() => {
                        HapticUtil.soft()
                        this.appState.setNotesBookFilter(book.id)
                      })
                    }, (b: EventBookItem) => `${b.id}_${b.note_count ?? 0}_${b.updated_at}_${this.appState.notesBookFilterId === b.id}`)
                  }
                  .alignItems(VerticalAlign.Center)
                  .padding({ top: 3, bottom: 3, right: 2 })
                }
                .scrollable(ScrollDirection.Horizontal)
                .scrollBar(BarState.Off)
                .align(Alignment.Start)
                .width('100%')

                // Aligned Tag Filter Row: unified LuminousChip (chipHeight: 32) + VerticalAlign.Center
                if (this.appState.notesBookFilterId && this.appState.notesTags.length > 0) {
                  Scroll() {
                    Row({ space: 8 }) {
                      Row() {
                        LuminousChip({
                          chipHeight: 32,
                          horizontalPadding: 11,
                          luminousSurfaceColor: this.appState.notesSelectedTagIds.length === 0
                            ? $r('app.color.accent_blue_soft')
                            : $r('app.color.luminous_chip_bg'),
                          luminousBorderColor: this.appState.notesSelectedTagIds.length === 0
                            ? $r('app.color.accent_blue_border')
                            : $r('app.color.luminous_chip_border'),
                          luminousContent: () => {
                            this.buildAllTagsChipContent()
                          }
                        })
                      }
                      .onClick(() => {
                        HapticUtil.soft()
                        if (this.appState.notesSelectedTagIds.length === 0) {
                          this.showAllTagsPanel = true
                        } else {
                          this.appState.clearNotesTagFilters()
                        }
                      })

                      ForEach(this.appState.notesTags, (tag: TagItem) => {
                        Row() {
                          LuminousChip({
                            chipHeight: 32,
                            horizontalPadding: 11,
                            luminousSurfaceColor: this.isNoteTagSelected(tag.id)
                              ? $r('app.color.accent_blue_soft')
                              : $r('app.color.luminous_chip_bg'),
                            luminousBorderColor: this.isNoteTagSelected(tag.id)
                              ? $r('app.color.accent_blue_border')
                              : $r('app.color.luminous_chip_border'),
                            luminousContent: () => {
                              this.buildNoteTagChipContent(tag.name, this.isNoteTagSelected(tag.id))
                            }
                          })
                        }
                        .onClick(() => {
                          HapticUtil.soft()
                          this.appState.toggleNotesTagFilter(tag.id)
                        })
                      }, (t: TagItem) => `${t.id}_${t.event_count}_${this.isNoteTagSelected(t.id)}`)
                    }
                    .alignItems(VerticalAlign.Center)
                    .padding({ top: 3, bottom: 3, right: 2 })
                  }
                  .scrollable(ScrollDirection.Horizontal)
                  .scrollBar(BarState.Off)
                  .align(Alignment.Start)
                  .width('100%')
                }
              }
              .width('100%')
            }

            if (this.appState.notesLoading && this.appState.notes.length === 0) {
              ForEach([1, 2, 3], (n: number) => {
                ListItem() {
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
                }
              }, (n: number) => `nsk_${n}`)
            } else if (this.appState.notes.length === 0) {
              ListItem() {
                Column({ space: 10 }) {
                  SymbolGlyph($r('sys.symbol.doc_plaintext'))
                    .fontSize(44)
                    .fontColor([$r('app.color.color_text_tertiary')])
                  Text('还没有沉淀下来的笔记')
                    .fontSize(16)
                    .fontWeight(FontWeight.Medium)
                    .fontColor($r('app.color.color_text_secondary'))
                  Text('可直接点击右上角「+」，或在事件流中点击转笔记图标将重要事件转为长期知识沉淀')
                    .fontSize(13)
                    .lineHeight(20)
                    .fontColor($r('app.color.color_text_tertiary'))
                    .textAlign(TextAlign.Center)
                    .padding({ left: 28, right: 28 })
                }
                .width('100%')
                .constraintSize({ minHeight: 340 })
                .padding({ top: 48, bottom: 48 })
                .justifyContent(FlexAlign.Center)
                .alignItems(HorizontalAlign.Center)
              }
            } else {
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
            this.appState.refreshNotes()
          ]).finally((): void => {
            this.refreshing = false
          })
        })

      if (this.showAllTagsPanel) {
        this.buildAllTagsPanel()
      }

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
