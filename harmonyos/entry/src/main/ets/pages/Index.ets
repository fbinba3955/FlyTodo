import {
  HdsNavigation,
  HdsNavigationTitleMode,
  HdsTabs,
  HdsTabsController
} from '@kit.UIDesignKit'
import { HdsButtonMaterialLevel, HdsButtonMaterialType, HdsMiniBarButton } from 'hds_button'
import { ImageLightboxOverlay } from '../components/ImageLightboxOverlay'
import { QuickCaptureMenuOverlay } from '../components/QuickCaptureMenuOverlay'
import { HdsMaterialCompat } from '../designsystem/HdsMaterialCompat'
import { AppConstants } from '../model/AppConstants'
import { ComposerRouteParam, EventDetailRouteParam } from '../model/LocalModels'
import { AppStateStore } from '../services/AppStateStore'
import { HapticUtil } from '../utils/HapticUtil'
import { AuthPage } from './AuthPage'
import { BookTabView } from './BookTabView'
import { BookWallPage } from './BookWallPage'
import { DraftBoxPage } from './DraftBoxPage'
import { EventDetailNotePage } from './EventDetailNotePage'
import { MeTabView } from './MeTabView'
import { NotesTabView } from './NotesTabView'
import { ServerConnectPage } from './ServerConnectPage'
import { SettingsPage } from './SettingsPage'
import { TodoTabView } from './TodoTabView'
import { UnifiedComposerPage } from './UnifiedComposerPage'

@Entry
@ComponentV2
struct Index {
  @Local private currentTab: number = 2 // 0=事件簿, 1=笔记, 2=待办(默认首屏), 3=我的
  @Local private fabMenuOpen: boolean = false
  @Local private showServerConnectOverlay: boolean = false
  @Local private toastVisible: boolean = false
  @Local private displayedToast: string = ''

  @Local private appState: AppStateStore = AppStateStore.getInstance()
  private readonly tabsController: HdsTabsController = new HdsTabsController()
  private readonly navPathStack: NavPathStack = new NavPathStack()
  private toastTimer: number = -1
  private deepLinkTimer: number = -1

  aboutToAppear(): void {
    this.startDeepLinkWatcher()
  }

  aboutToDisappear(): void {
    if (this.toastTimer >= 0) {
      clearTimeout(this.toastTimer)
      this.toastTimer = -1
    }
    if (this.deepLinkTimer >= 0) {
      clearInterval(this.deepLinkTimer)
      this.deepLinkTimer = -1
    }
  }

  @Monitor('appState.toastSeq')
  private onToastChanged(): void {
    const msg = this.appState.toastMessage
    if (!msg) {
      return
    }
    this.displayedToast = msg
    this.toastVisible = true
    if (this.toastTimer >= 0) {
      clearTimeout(this.toastTimer)
    }
    this.toastTimer = setTimeout((): void => {
      this.toastVisible = false
      this.toastTimer = -1
    }, 2400)
  }

  private getBottomAvoid(): number {
    return AppStorage.get<number>(AppConstants.BOTTOM_AVOID_HEIGHT) ?? 0
  }

  private startDeepLinkWatcher(): void {
    this.deepLinkTimer = setInterval((): void => {
      if (this.appState.appStage !== 'main') {
        return
      }
      const pending = AppStorage.get<string>(AppConstants.PENDING_DEEP_LINK_KEY) || ''
      if (pending.length > 0) {
        AppStorage.setOrCreate(AppConstants.PENDING_DEEP_LINK_KEY, '')
        this.handleDeepLink(pending)
      }
    }, 350)
  }

  private handleDeepLink(uri: string): void {
    const cleaned = uri.trim()
    if (cleaned.startsWith('flytodo://event/')) {
      const eventId = cleaned.substring('flytodo://event/'.length).split('?')[0]
      if (eventId) {
        this.openEventDetail(eventId)
      }
    } else if (cleaned.startsWith('flytodo://todo/')) {
      this.currentTab = 2
      this.tabsController.changeIndex(2)
      void this.appState.refreshTodos()
    } else if (cleaned.startsWith('flytodo://notes')) {
      this.currentTab = 1
      this.tabsController.changeIndex(1)
      void this.appState.refreshNotes()
    } else if (cleaned.startsWith('flytodo://drafts')) {
      this.openDraftBox()
    } else if (cleaned.startsWith('flytodo://composer')) {
      let action = 'note'
      if (cleaned.indexOf('action=camera') >= 0) {
        action = 'camera'
      } else if (cleaned.indexOf('action=audio') >= 0) {
        action = 'audio'
      }
      this.openComposer(action, '')
    }
  }

  private openComposer(initialAction: string, draftId: string = '', entryTypeOverride?: string, bookIdOverride?: string): void {
    this.fabMenuOpen = false
    const resolvedEntryType = entryTypeOverride
      ? entryTypeOverride
      : (this.currentTab === 1 ? 'note' : 'event')
    const param: ComposerRouteParam = {
      bookId: bookIdOverride || (this.currentTab === 1 && this.appState.notesBookFilterId
        ? this.appState.notesBookFilterId
        : this.appState.activeBookId),
      draftId: draftId,
      initialAction: initialAction,
      entryType: resolvedEntryType
    }
    this.navPathStack.pushPathByName(AppConstants.ROUTE_COMPOSER, param, true)
  }

  private openEventDetail(eventId: string): void {
    const param: EventDetailRouteParam = { eventId: eventId }
    this.navPathStack.pushPathByName(AppConstants.ROUTE_EVENT_DETAIL, param, true)
  }

  private openBookWall(): void {
    this.navPathStack.pushPathByName(AppConstants.ROUTE_BOOK_WALL, undefined, true)
  }

  private openDraftBox(): void {
    this.navPathStack.pushPathByName(AppConstants.ROUTE_DRAFT_BOX, undefined, true)
  }

  private openSettings(): void {
    this.navPathStack.pushPathByName(AppConstants.ROUTE_SETTINGS, undefined, true)
  }

  @Builder
  private buildTabBarItem(index: number, label: string, symbol: Resource) {
    Column({ space: 3 }) {
      Stack({ alignContent: Alignment.TopEnd }) {
        SymbolGlyph(symbol)
          .fontSize(22)
          .fontColor([this.currentTab === index
            ? $r('app.color.color_brand')
            : $r('app.color.color_icon_secondary')])
        if (index === 2 && this.appState.overdueCount > 0) {
          Circle({ width: 7, height: 7 })
            .fill($r('app.color.color_error'))
            .offset({ x: 3, y: -1 })
        } else if (index === 3 && this.appState.pendingDraftCount > 0) {
          Circle({ width: 7, height: 7 })
            .fill($r('app.color.color_warning'))
            .offset({ x: 3, y: -1 })
        }
      }
      Text(label)
        .fontSize(10.5)
        .fontWeight(this.currentTab === index ? FontWeight.Bold : FontWeight.Medium)
        .fontColor(this.currentTab === index
          ? $r('app.color.color_brand')
          : $r('app.color.color_text_tertiary'))
    }
    .justifyContent(FlexAlign.Center)
    .alignItems(HorizontalAlign.Center)
    .width('100%')
    .height('100%')
  }

  @Builder
  private buildMainTabContents() {
    TabContent() {
      BookTabView({
        onOpenEventDetail: (eventId: string) => {
          this.openEventDetail(eventId)
        },
        onOpenBookWall: () => {
          this.openBookWall()
        }
      })
    }
    .tabBar(this.buildTabBarItem(0, '事件簿', $r('sys.symbol.book_pages_fill')))

    TabContent() {
      NotesTabView({
        onOpenEventDetail: (eventId: string) => {
          this.openEventDetail(eventId)
        },
        onCreateNote: (bookId: string) => {
          this.openComposer('note', '', 'note', bookId)
        }
      })
    }
    .tabBar(this.buildTabBarItem(1, '笔记', $r('sys.symbol.doc_plaintext')))

    TabContent() {
      TodoTabView({
        onOpenEventDetail: (eventId: string) => {
          this.openEventDetail(eventId)
        }
      })
    }
    .tabBar(this.buildTabBarItem(2, '待办', $r('sys.symbol.checkmark_circle_fill')))

    TabContent() {
      MeTabView({
        onOpenDraftBox: () => {
          this.openDraftBox()
        },
        onOpenSettings: () => {
          this.openSettings()
        },
        onOpenServerConnect: () => {
          this.showServerConnectOverlay = true
        }
      })
    }
    .tabBar(this.buildTabBarItem(3, '我的', $r('sys.symbol.person_fill')))
  }

  @Builder
  private buildNavDestination(name: string, param: Object) {
    if (name === AppConstants.ROUTE_BOOK_WALL) {
      BookWallPage({
        onSelectBook: (bookId: string) => {
          void this.appState.selectActiveBook(bookId)
          this.currentTab = 0
          this.tabsController.changeIndex(0)
          this.navPathStack.pop()
        }
      })
    } else if (name === AppConstants.ROUTE_EVENT_DETAIL) {
      EventDetailNotePage({
        eventId: (param as EventDetailRouteParam)?.eventId ?? '',
        onDismiss: () => {
          this.navPathStack.pop()
        }
      })
    } else if (name === AppConstants.ROUTE_COMPOSER) {
      UnifiedComposerPage({
        routeParam: (param as ComposerRouteParam) ?? { bookId: '', draftId: '', initialAction: 'note' },
        onDismiss: () => {
          this.navPathStack.pop()
        }
      })
    } else if (name === AppConstants.ROUTE_DRAFT_BOX) {
      DraftBoxPage({
        onEditDraft: (draftId: string) => {
          this.openComposer('note', draftId)
        }
      })
    } else if (name === AppConstants.ROUTE_SETTINGS) {
      SettingsPage()
    }
  }

  @Builder
  private buildMainShell() {
    HdsNavigation(this.navPathStack) {
      Stack({ alignContent: Alignment.BottomEnd }) {
        if (HdsMaterialCompat.isFloatingStyleSupported()) {
          HdsTabs({ index: this.currentTab, controller: this.tabsController }) {
            this.buildMainTabContents()
          }
          .vertical(false)
          .barPosition(BarPosition.End)
          .barMode(BarMode.Fixed)
          .barOverlap(true)
          .scrollable(false)
          .barFloatingStyle({
            barWidth: {
              smallWidth: this.currentTab === 3 ? 296 : 272,
              mediumWidth: 320,
              largeWidth: 360
            },
            barSideMargin: this.currentTab === 3 ? 0 : 12,
            barBottomMargin: this.getBottomAvoid() + 12,
            systemMaterialEffect: HdsMaterialCompat.buildImmersiveSystemMaterialEffect()
          })
          .onChange((idx: number): void => {
            this.currentTab = idx
            if (idx === 3 && this.fabMenuOpen) {
              this.fabMenuOpen = false
            }
          })
          .width('100%')
          .height('100%')
          .backgroundColor($r('app.color.color_page_bg'))
        } else {
          // API 21/22 graceful fallback with BlurStyle.COMPONENT_THIN
          HdsTabs({ index: this.currentTab, controller: this.tabsController }) {
            this.buildMainTabContents()
          }
          .vertical(false)
          .barPosition(BarPosition.End)
          .barMode(BarMode.Fixed)
          .barHeight(58 + this.getBottomAvoid() / 2)
          .barOverlap(true)
          .barBackgroundBlurStyle(BlurStyle.COMPONENT_THIN)
          .scrollable(false)
          .onChange((idx: number): void => {
            this.currentTab = idx
            if (idx === 3 && this.fabMenuOpen) {
              this.fabMenuOpen = false
            }
          })
          .width('100%')
          .height('100%')
          .backgroundColor($r('app.color.color_page_bg'))
        }

        // Quick Capture 3-Action Speed Dial Overlay
        if (this.fabMenuOpen) {
          QuickCaptureMenuOverlay({
            bottomOffset: this.getBottomAvoid() + 82,
            defaultIsNote: this.currentTab === 1,
            onNewEvent: () => {
              this.openComposer('note')
            },
            onPickOrShootPhotos: () => {
              this.openComposer('camera')
            },
            onRecordAudio: () => {
              this.openComposer('audio')
            },
            onDismiss: () => {
              this.fabMenuOpen = false
            }
          })
        }

        // Independent Optical Glass Circular "+" Button (hidden on "我的" tab)
        if (this.currentTab !== 3) {
          HdsMiniBarButton({
            barWidth: 52,
            barHeight: 52,
            contentPadding: 4,
            iconResource: this.fabMenuOpen ? $r('sys.symbol.xmark') : $r('sys.symbol.plus'),
            iconSize: 24,
            iconColor: [this.fabMenuOpen
              ? $r('app.color.color_text_primary')
              : $r('app.color.color_brand')],
            materialType: HdsButtonMaterialType.IMMERSIVE,
            materialLevel: HdsButtonMaterialLevel.ADAPTIVE,
            fallbackBackgroundColor: $r('app.color.color_bg'),
            fallbackBorderColor: $r('app.color.color_outline'),
            fallbackShadowColor: $r('app.color.popup_menu_panel_shadow'),
            fallbackShadowRadius: 12,
            fallbackShadowOffsetY: 4,
            onButtonClick: () => {
              HapticUtil.click()
              this.getUIContext().animateTo({ duration: 220, curve: Curve.EaseOut }, (): void => {
                this.fabMenuOpen = !this.fabMenuOpen
              })
            }
          })
          .margin({ right: 12, bottom: this.getBottomAvoid() + 8 })
        }
      }
      .width('100%')
      .height('100%')
    }
    .hideTitleBar(true)
    .hideBackButton(true)
    .mode(NavigationMode.Stack)
    .titleMode(HdsNavigationTitleMode.MINI)
    .navDestination(this.buildNavDestination)
    .ignoreLayoutSafeArea([LayoutSafeAreaType.SYSTEM], [LayoutSafeAreaEdge.TOP, LayoutSafeAreaEdge.BOTTOM])
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.color_page_bg'))
  }

  build() {
    Stack({ alignContent: Alignment.Top }) {
      if (this.appState.appStage === 'splash') {
        Column({ space: 14 }) {
          Image($r('app.media.app_icon'))
            .width(80)
            .height(80)
            .borderRadius(20)
          Text('FlyTodo')
            .fontSize(26)
            .fontWeight(FontWeight.Bold)
            .fontColor($r('app.color.color_text_primary'))
          LoadingProgress()
            .width(24)
            .height(24)
            .color($r('app.color.color_brand'))
        }
        .width('100%')
        .height('100%')
        .justifyContent(FlexAlign.Center)
        .alignItems(HorizontalAlign.Center)
        .backgroundColor($r('app.color.color_page_bg'))
      } else if (this.appState.appStage === 'server_connect' || this.showServerConnectOverlay) {
        ServerConnectPage({
          allowBackToMain: this.showServerConnectOverlay && this.appState.appStage === 'main',
          onBackToMain: () => {
            this.showServerConnectOverlay = false
          }
        })
      } else if (this.appState.appStage === 'auth') {
        AuthPage()
      } else {
        this.buildMainShell()
      }

      // Fullscreen High-Res Image Lightbox
      if (this.appState.lightboxVisible) {
        ImageLightboxOverlay({
          images: this.appState.lightboxImages,
          localPaths: this.appState.lightboxLocalPaths,
          initialIndex: this.appState.lightboxIndex,
          onClose: () => {
            this.appState.closeImageLightbox()
          }
        })
      }

      // Non-blocking floating toast
      if (this.toastVisible && this.displayedToast.length > 0) {
        Text(this.displayedToast)
          .fontSize(13.5)
          .fontWeight(FontWeight.Medium)
          .fontColor('#FFFFFF')
          .padding({ left: 16, right: 16, top: 10, bottom: 10 })
          .borderRadius(999)
          .backgroundColor('rgba(17, 24, 39, 0.88)')
          .margin({ top: (AppStorage.get<number>(AppConstants.TOP_AVOID_HEIGHT) ?? 0) + 14 })
          .shadow({ radius: 14, color: 'rgba(0,0,0,0.22)', offsetX: 0, offsetY: 4 })
      }
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.color_page_bg'))
  }
}
