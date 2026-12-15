import { HdsNavigationMenuItemOptions } from '@kit.UIDesignKit'
import { BookFormSheet } from '../components/BookFormSheet'
import { ImmersiveNavPage } from '../designsystem/ImmersiveNavPage'
import { EventBookItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { MediaUrlHelper } from '../network/MediaUrlHelper'
import { AppStateStore } from '../services/AppStateStore'

@ComponentV2
export struct BookWallPage {
  @Param onSelectBook: (bookId: string) => void = () => {}

  @Local private showFormSheet: boolean = false
  @Local private editingBook?: EventBookItem = undefined

  private readonly appState: AppStateStore = AppStateStore.getInstance()
  private readonly scroller: Scroller = new Scroller()

  private getTopAvoid(): number {
    return AppStorage.get<number>(AppConstants.TOP_AVOID_HEIGHT) ?? 0
  }

  private getBottomAvoid(): number {
    return AppStorage.get<number>(AppConstants.BOTTOM_AVOID_HEIGHT) ?? 0
  }

  private buildMenuItems(): Array<HdsNavigationMenuItemOptions> {
    return [
      {
        content: {
          label: '新建事件簿',
          icon: $r('sys.symbol.plus'),
          isEnabled: true,
          action: () => {
            this.editingBook = undefined
            this.showFormSheet = true
          }
        }
      }
    ]
  }

  @Builder
  private buildFormSheet() {
    BookFormSheet({
      editingBook: this.editingBook,
      onSaved: (book: EventBookItem) => {
        this.showFormSheet = false
        this.editingBook = undefined
        void this.appState.refreshBooks()
        if (this.appState.activeBookId === book.id) {
          void this.appState.refreshBookTags()
        }
      },
      onDeleted: () => {
        this.showFormSheet = false
        this.editingBook = undefined
        void this.appState.refreshBooks()
      },
      onClose: () => {
        this.showFormSheet = false
        this.editingBook = undefined
      }
    })
  }

  build() {
    ImmersiveNavPage({
      title: '全部事件簿',
      scroller: this.scroller,
      menuItems: this.buildMenuItems()
    }) {
      Scroll(this.scroller) {
        Column({ space: 14 }) {
          Grid() {
            ForEach(this.appState.books, (book: EventBookItem) => {
              GridItem() {
                Column({ space: 0 }) {
                  // Cover area
                  Stack({ alignContent: Alignment.TopEnd }) {
                    if (MediaUrlHelper.resolveBookCoverUrl(book.cover_thumb_url, book.cover_url, book.updated_at).length > 0) {
                      Image(MediaUrlHelper.resolveBookCoverUrl(book.cover_thumb_url, book.cover_url, book.updated_at))
                        .width('100%')
                        .height(104)
                        .objectFit(ImageFit.Cover)
                    } else {
                      Column() {
                        SymbolGlyph(book.is_default ? $r('sys.symbol.bookmark_fill') : $r('sys.symbol.book_pages_fill'))
                          .fontSize(32)
                          .fontColor(['#FFFFFF'])
                      }
                      .width('100%')
                      .height(104)
                      .justifyContent(FlexAlign.Center)
                      .backgroundColor(book.cover_color || '#0A59F7')
                    }

                    Row({ space: 4 }) {
                      if (book.is_default) {
                        Text('默认')
                          .fontSize(10)
                          .fontWeight(FontWeight.Bold)
                          .fontColor('#FFFFFF')
                          .padding({ left: 7, right: 7, top: 3, bottom: 3 })
                          .borderRadius(999)
                          .backgroundColor('rgba(0,0,0,0.42)')
                      }
                      Button({ type: ButtonType.Circle }) {
                        SymbolGlyph($r('sys.symbol.square_and_pencil'))
                          .fontSize(13)
                          .fontColor(['#FFFFFF'])
                      }
                      .width(28)
                      .height(28)
                      .backgroundColor('rgba(0,0,0,0.42)')
                      .onClick(() => {
                        this.editingBook = book
                        this.showFormSheet = true
                      })
                    }
                    .padding(8)
                  }
                  .width('100%')
                  .height(104)

                  // Info area
                  Column({ space: 5 }) {
                    Text(book.name)
                      .fontSize(15)
                      .fontWeight(FontWeight.Bold)
                      .fontColor($r('app.color.color_text_primary'))
                      .maxLines(1)
                      .textOverflow({ overflow: TextOverflow.Ellipsis })
                      .width('100%')

                    if (book.description) {
                      Text(book.description)
                        .fontSize(12)
                        .fontColor($r('app.color.color_text_tertiary'))
                        .maxLines(2)
                        .textOverflow({ overflow: TextOverflow.Ellipsis })
                        .width('100%')
                    }

                    Row({ space: 8 }) {
                      Text(`${book.event_count} 事件`)
                        .fontSize(11.5)
                        .fontColor($r('app.color.color_text_secondary'))
                      Text(`${book.note_count ?? 0} 笔记`)
                        .fontSize(11.5)
                        .fontColor($r('app.color.color_brand'))
                      Text(`${book.pending_todo_count} 待办`)
                        .fontSize(11.5)
                        .fontColor($r('app.color.color_text_tertiary'))
                    }
                    .width('100%')
                    .margin({ top: 2 })
                  }
                  .width('100%')
                  .padding(12)
                  .alignItems(HorizontalAlign.Start)
                }
                .width('100%')
                .borderRadius(20)
                .backgroundColor($r('app.color.color_bg'))
                .border({
                  width: book.id === this.appState.activeBookId ? 1.5 : 1,
                  color: book.id === this.appState.activeBookId
                    ? $r('app.color.color_brand')
                    : $r('app.color.color_outline')
                })
                .clip(true)
                .clickEffect({ scale: 0.98, level: ClickEffectLevel.LIGHT })
                .onClick(() => {
                  this.onSelectBook(book.id)
                })
              }
            }, (b: EventBookItem) => `${b.id}_${b.name}_${b.updated_at}_${b.event_count}_${b.id === this.appState.activeBookId}`)
          }
          .columnsTemplate('1fr 1fr')
          .columnsGap(12)
          .rowsGap(12)
          .width('100%')
        }
        .width('100%')
        .padding({
          top: this.getTopAvoid() + AppConstants.MINI_TITLE_BAR_HEIGHT + 12,
          bottom: this.getBottomAvoid() + 32,
          left: 16,
          right: 16
        })
      }
      .align(Alignment.TopStart)
      .scrollBar(BarState.Off)
      .width('100%')
      .height('100%')
      .backgroundColor($r('app.color.color_page_bg'))
      .bindSheet($$this.showFormSheet, this.buildFormSheet(), {
        detents: [SheetSize.LARGE],
        dragBar: true,
        showClose: false,
        backgroundColor: $r('app.color.color_page_bg'),
        onDisappear: () => {
          this.showFormSheet = false
        }
      })
    }
  }
}
