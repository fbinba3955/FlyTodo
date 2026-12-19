import { common } from '@kit.AbilityKit'
import {
  HdsBarLayoutMode,
  HdsBarStyle,
  HdsNavigation,
  HdsNavigationIconOptions,
  HdsNavigationMenuContentOptions,
  HdsNavigationMenuItemOptions,
  HdsNavigationTitle,
  HdsNavigationTitleMode,
  HdsTabs,
  HdsTabsBarChangeMode,
  HdsTabsController,
  HdsTabsMiniBar,
  TitleBarContentOptions
} from '@kit.UIDesignKit'
import { ImageLightboxOverlay } from '../components/ImageLightboxOverlay'
import { QuickCaptureMenuOverlay } from '../components/QuickCaptureMenuOverlay'
import { HdsMaterialCompat } from '../designsystem/HdsMaterialCompat'
import { HdsNavigationUtil } from '../designsystem/HdsNavigationUtil'
import { HomeTitleMaterialCompat } from '../designsystem/HomeTitleMaterialCompat'
import { ThemePreferenceStore } from '../designsystem/ThemePreferenceStore'
import { EventBookItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import {
  BookTabActionController,
  MeTabActionController,
  NotesTabActionController,
  TodoTabActionController
} from '../model/HomeTabControllers'
import { ComposerRouteParam, EventDetailRouteParam } from '../model/LocalModels'
import { MediaUrlHelper } from '../network/MediaUrlHelper'
import { AppStateStore } from '../services/AppStateStore'
import { HapticUtil } from '../utils/HapticUtil'
import { Logger } from '../utils/Logger'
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

const HOME_TITLE_GLASS_HEIGHT: number = 40
const HOME_TITLE_BOOK_AVATAR_SIZE: number = 26
const FALLBACK_DOCK_BAR_HEIGHT: number = 56
const FAB_TOGGLE_DEBOUNCE_MS: number = 220

@Entry
@ComponentV2
struct Index {
  @Local private currentTab: number = 0 // 0=事件簿(默认首屏), 1=笔记, 2=待办, 3=我的
  @Local private fabMenuOpen: boolean = false
  @Local private showServerConnectOverlay: boolean = false
  @Local private toastVisible: boolean = false
  @Local private displayedToast: string = ''
  @Local private bookSearchOpen: boolean = false
  @Local private notesSearchOpen: boolean = false
  @Local private todoSearchOpen: boolean = false

  @Local private appState: AppStateStore = AppStateStore.getInstance()

  private readonly hdsTabsController: HdsTabsController = new HdsTabsController()
  private readonly fallbackTabsController: TabsController = new TabsController()
  private readonly navPathStack: NavPathStack = new NavPathStack()

  private readonly bookCtrl: BookTabActionController = new BookTabActionController()
  private readonly notesCtrl: NotesTabActionController = new NotesTabActionController()
  private readonly todoCtrl: TodoTabActionController = new TodoTabActionController()
  private readonly meCtrl: MeTabActionController = new MeTabActionController()

  private toastTimer: number = -1
  private deepLinkTimer: number = -1
  private lastFabToggleAt: number = 0

  aboutToAppear(): void {
    this.bookCtrl.onSearchStateChanged = (open: boolean): void => {
      this.bookSearchOpen = open
    }
    this.notesCtrl.onSearchStateChanged = (open: boolean): void => {
      this.notesSearchOpen = open
    }
    this.todoCtrl.onSearchStateChanged = (open: boolean): void => {
      this.todoSearchOpen = open
    }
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

  onBackPress(): boolean {
    if (this.appState.lightboxVisible) {
      this.appState.closeImageLightbox()
      return true
    }
    if (this.fabMenuOpen) {
      this.fabMenuOpen = false
      return true
    }
    if (this.showServerConnectOverlay && this.appState.appStage === 'main') {
      this.showServerConnectOverlay = false
      return true
    }
    return false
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

  private isDarkMode(): boolean {
    try {
      const ctx = this.getUIContext().getHostContext() as common.UIAbilityContext
      return ThemePreferenceStore.getInstance().isDarkMode(ctx)
    } catch (_) {
      return false
    }
  }

  private getHomeTitleGlassBackgroundColor(): ResourceColor {
    return this.isDarkMode() ? 'rgba(255, 255, 255, 0.11)' : 'rgba(255, 255, 255, 0.42)'
  }

  private getHomeTitleGlassBorderColor(): ResourceColor {
    return this.isDarkMode() ? 'rgba(255, 255, 255, 0.18)' : 'rgba(18, 31, 44, 0.14)'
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
      this.selectTab(2)
      void this.appState.refreshTodos()
    } else if (cleaned.startsWith('flytodo://notes')) {
      this.selectTab(1)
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

  private selectTab(index: number): void {
    if (this.currentTab !== index) {
      this.currentTab = index
      if (HdsMaterialCompat.isFloatingStyleSupported()) {
        this.hdsTabsController.changeIndex(index)
      } else {
        this.fallbackTabsController.changeIndex(index)
      }
    }
    if (this.fabMenuOpen) {
      this.fabMenuOpen = false
    }
  }

  private toggleFabMenu(): void {
    const now = Date.now()
    if (now - this.lastFabToggleAt < FAB_TOGGLE_DEBOUNCE_MS) {
      return
    }
    this.lastFabToggleAt = now
    HapticUtil.click()
    this.getUIContext().animateTo({ duration: 220, curve: Curve.EaseOut }, (): void => {
      this.fabMenuOpen = !this.fabMenuOpen
    })
  }

  private getCurrentTabScroller(): Scroller {
    if (this.currentTab === 1) {
      return this.notesCtrl.scroller
    }
    if (this.currentTab === 2) {
      return this.todoCtrl.scroller
    }
    if (this.currentTab === 3) {
      return this.meCtrl.scroller
    }
    return this.bookCtrl.scroller
  }

  private getActiveBookCoverUrl(): string {
    const book = this.appState.getActiveBook()
    if (!book) {
      return ''
    }
    return MediaUrlHelper.resolveBookCoverUrl(book.cover_thumb_url, book.cover_url, book.updated_at)
  }

  private getBookInitial(book?: EventBookItem): string {
    const name = (book?.name || '').trim()
    return name.length > 0 ? name.substring(0, 1) : ''
  }

  private getTodoFilterBookName(): string {
    if (!this.appState.todoBookFilterId) {
      return ''
    }
    for (let i = 0; i < this.appState.books.length; i++) {
      if (this.appState.books[i].id === this.appState.todoBookFilterId) {
        return this.appState.books[i].name
      }
    }
    return ''
  }

  private getCurrentTabAccessibilityTitle(): string {
    if (this.currentTab === 1) {
      return '笔记'
    }
    if (this.currentTab === 2) {
      const bookName = this.getTodoFilterBookName()
      return bookName.length > 0 ? `待办 · ${bookName}` : '待办'
    }
    if (this.currentTab === 3) {
      return '我的'
    }
    return this.appState.getActiveBook()?.name || '事件簿'
  }

  private createTitleMenuItem(icon: Resource, action: () => void, label: string): HdsNavigationMenuItemOptions {
    const iconOptions: HdsNavigationIconOptions = {
      icon: icon,
      isEnabled: true,
      label: label,
      action: action
    }
    const item: HdsNavigationMenuItemOptions = {
      content: iconOptions
    }
    return item
  }

  private buildCurrentTabMenuItems(): Array<HdsNavigationMenuItemOptions> {
    if (this.currentTab === 0) {
      return [
        this.createTitleMenuItem($r('sys.symbol.label'), (): void => {
          HapticUtil.soft()
          this.bookCtrl.openTagManage()
        }, '标签管理'),
        this.createTitleMenuItem(
          this.bookSearchOpen ? $r('sys.symbol.xmark') : $r('sys.symbol.magnifyingglass'),
          (): void => {
            HapticUtil.soft()
            this.bookCtrl.toggleSearch()
          },
          this.bookSearchOpen ? '关闭搜索' : '搜索'
        ),
        this.createTitleMenuItem($r('sys.symbol.square_grid_2x2'), (): void => {
          HapticUtil.soft()
          this.openBookWall()
        }, '全部事件簿')
      ]
    }
    if (this.currentTab === 1) {
      return [
        this.createTitleMenuItem(
          this.notesSearchOpen ? $r('sys.symbol.xmark') : $r('sys.symbol.magnifyingglass'),
          (): void => {
            HapticUtil.soft()
            this.notesCtrl.toggleSearch()
          },
          this.notesSearchOpen ? '关闭搜索' : '搜索笔记'
        ),
        this.createTitleMenuItem($r('sys.symbol.arrow_clockwise'), (): void => {
          HapticUtil.soft()
          this.notesCtrl.refresh()
        }, '刷新'),
        this.createTitleMenuItem($r('sys.symbol.plus'), (): void => {
          HapticUtil.click()
          this.openComposer('note', '', 'note', this.appState.notesBookFilterId || this.appState.activeBookId)
        }, '新建笔记')
      ]
    }
    if (this.currentTab === 2) {
      return [
        this.createTitleMenuItem(
          this.todoSearchOpen ? $r('sys.symbol.xmark') : $r('sys.symbol.magnifyingglass'),
          (): void => {
            HapticUtil.soft()
            this.todoCtrl.toggleSearch()
          },
          this.todoSearchOpen ? '关闭搜索' : '搜索待办'
        ),
        this.createTitleMenuItem($r('sys.symbol.book_pages_fill'), (): void => {
          HapticUtil.soft()
          this.todoCtrl.openBookFilter()
        }, '按事件簿筛选'),
        this.createTitleMenuItem($r('sys.symbol.plus'), (): void => {
          HapticUtil.click()
          this.todoCtrl.openCreateTodo()
        }, '新建待办')
      ]
    }
    return []
  }

  private buildCurrentTabTitleBarOptions(): TitleBarContentOptions {
    const titleOptions: HdsNavigationTitle = {
      mainTitle: '',
      mainTitleAccessibilityText: this.getCurrentTabAccessibilityTitle()
    }
    const menuOptions: HdsNavigationMenuContentOptions = {
      value: this.buildCurrentTabMenuItems(),
      maxCount: 3
    }
    return {
      title: titleOptions,
      menu: menuOptions,
      stackBuilder: (): void => this.buildCurrentTabTitleStack()
    }
  }

  @Builder
  private buildBookTitleAvatar() {
    if (this.getActiveBookCoverUrl().length > 0) {
      Image(this.getActiveBookCoverUrl())
        .width(HOME_TITLE_BOOK_AVATAR_SIZE)
        .height(HOME_TITLE_BOOK_AVATAR_SIZE)
        .borderRadius(8)
        .objectFit(ImageFit.Cover)
        .backgroundColor($r('app.color.bg_subtle'))
    } else {
      Column() {
        if (this.getBookInitial(this.appState.getActiveBook()).length > 0) {
          Text(this.getBookInitial(this.appState.getActiveBook()))
            .fontSize(13)
            .fontWeight(FontWeight.Bold)
            .fontColor('#FFFFFF')
            .maxLines(1)
        } else {
          SymbolGlyph(this.appState.getActiveBook()?.is_default
            ? $r('sys.symbol.bookmark_fill')
            : $r('sys.symbol.book_pages_fill'))
            .fontSize(13)
            .fontColor(['#FFFFFF'])
        }
      }
      .width(HOME_TITLE_BOOK_AVATAR_SIZE)
      .height(HOME_TITLE_BOOK_AVATAR_SIZE)
      .borderRadius(8)
      .justifyContent(FlexAlign.Center)
      .alignItems(HorizontalAlign.Center)
      .backgroundColor(this.appState.getActiveBook()?.cover_color || '#0A59F7')
    }
  }

  @Builder
  private buildBookTitleGlassContent() {
    Row({ space: 7 }) {
      this.buildBookTitleAvatar()

      Text(this.appState.getActiveBook()?.name || '事件簿')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .maxLines(1)
        .textOverflow({ overflow: TextOverflow.Ellipsis })
        .constraintSize({ maxWidth: 120 })

      SymbolGlyph($r('sys.symbol.chevron_down'))
        .fontSize(13)
        .fontColor([$r('app.color.color_text_secondary')])
    }
    .height(HOME_TITLE_GLASS_HEIGHT)
    .padding({ left: 7, right: 12 })
    .alignItems(VerticalAlign.Center)
  }

  @Builder
  private buildPlainTitleGlassContent(label: string) {
    Row() {
      Text(label)
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor($r('app.color.color_text_primary'))
        .maxLines(1)
        .textOverflow({ overflow: TextOverflow.Ellipsis })
        .constraintSize({ maxWidth: 168 })
    }
    .height(HOME_TITLE_GLASS_HEIGHT)
    .padding({ left: 14, right: 14 })
    .alignItems(VerticalAlign.Center)
  }

  @Builder
  private buildBookTitleGlassPill() {
    if (HomeTitleMaterialCompat.getMaterial() !== undefined) {
      Row() {
        this.buildBookTitleGlassContent()
      }
      .height(HOME_TITLE_GLASS_HEIGHT)
      .borderRadius(20)
      .systemMaterial(HomeTitleMaterialCompat.getMaterial())
      .onClick(() => {
        HapticUtil.soft()
        this.bookCtrl.openBookPicker()
      })
    } else {
      Row() {
        this.buildBookTitleGlassContent()
      }
      .height(HOME_TITLE_GLASS_HEIGHT)
      .backgroundBlurStyle(BlurStyle.Regular,
        { colorMode: ThemeColorMode.SYSTEM, adaptiveColor: AdaptiveColor.DEFAULT, scale: 1.0 })
      .backdropBlur(18)
      .backgroundColor(this.getHomeTitleGlassBackgroundColor())
      .border({ width: 1, color: this.getHomeTitleGlassBorderColor(), radius: 20 })
      .borderRadius(20)
      .onClick(() => {
        HapticUtil.soft()
        this.bookCtrl.openBookPicker()
      })
    }
  }

  @Builder
  private buildPlainTitleGlassPill(label: string, onTap?: () => void) {
    if (HomeTitleMaterialCompat.getMaterial() !== undefined) {
      Row() {
        this.buildPlainTitleGlassContent(label)
      }
      .height(HOME_TITLE_GLASS_HEIGHT)
      .borderRadius(20)
      .systemMaterial(HomeTitleMaterialCompat.getMaterial())
      .onClick(() => {
        if (onTap) {
          onTap()
        }
      })
    } else {
      Row() {
        this.buildPlainTitleGlassContent(label)
      }
      .height(HOME_TITLE_GLASS_HEIGHT)
      .backgroundBlurStyle(BlurStyle.Regular,
        { colorMode: ThemeColorMode.SYSTEM, adaptiveColor: AdaptiveColor.DEFAULT, scale: 1.0 })
      .backdropBlur(18)
      .backgroundColor(this.getHomeTitleGlassBackgroundColor())
      .border({ width: 1, color: this.getHomeTitleGlassBorderColor(), radius: 20 })
      .borderRadius(20)
      .onClick(() => {
        if (onTap) {
          onTap()
        }
      })
    }
  }

  @Builder
  private buildCurrentTabTitleStack() {
    Stack({ alignContent: Alignment.Start }) {
      Row() {
        if (this.currentTab === 0) {
          this.buildBookTitleGlassPill()
        } else if (this.currentTab === 1) {
          this.buildPlainTitleGlassPill('笔记')
        } else if (this.currentTab === 2) {
          this.buildPlainTitleGlassPill(
            this.getTodoFilterBookName().length > 0 ? `待办 · ${this.getTodoFilterBookName()}` : '待办',
            (): void => {
              HapticUtil.soft()
              this.todoCtrl.openBookFilter()
            }
          )
        } else {
          this.buildPlainTitleGlassPill('我的')
        }
      }
      .height(AppConstants.MINI_TITLE_BAR_HEIGHT)
      .padding({ left: 16, right: 8 })
      .alignItems(VerticalAlign.Center)
    }
    .width('100%')
    .height(AppConstants.MINI_TITLE_BAR_HEIGHT)
    .alignContent(Alignment.Start)
    .hitTestBehavior(HitTestMode.Transparent)
  }

  @Builder
  private buildDockTabItem(index: number, label: string, symbol: Resource) {
    Column({ space: 2 }) {
      Stack({ alignContent: Alignment.TopEnd }) {
        SymbolGlyph(symbol)
          .fontSize(20)
          .fontColor([this.currentTab === index
            ? $r('app.color.accent_blue')
            : $r('app.color.color_icon_secondary')])
        if (index === 2 && this.appState.overdueCount > 0) {
          Text(this.appState.overdueCount > 99 ? '99+' : `${this.appState.overdueCount}`)
            .fontSize(9.5)
            .fontWeight(FontWeight.Bold)
            .fontColor('#FFFFFF')
            .constraintSize({ minWidth: 16 })
            .height(16)
            .padding({ left: 4, right: 4 })
            .textAlign(TextAlign.Center)
            .borderRadius(8)
            .backgroundColor($r('app.color.color_error'))
            .offset({ x: 8, y: -4 })
        } else if (index === 3 && this.appState.pendingDraftCount > 0) {
          Circle({ width: 7, height: 7 })
            .fill($r('app.color.color_warning'))
            .offset({ x: 4, y: -2 })
        }
      }
      Text(label)
        .fontSize(10.5)
        .fontWeight(this.currentTab === index ? FontWeight.Bold : FontWeight.Medium)
        .fontColor(this.currentTab === index
          ? $r('app.color.accent_blue')
          : $r('app.color.color_text_tertiary'))
        .maxLines(1)
    }
    .justifyContent(FlexAlign.Center)
    .alignItems(HorizontalAlign.Center)
    .width('100%')
    .height('100%')
  }

  @Builder
  private buildAddMiniBarContent() {
    Stack({ alignContent: Alignment.Center }) {
      SymbolGlyph(this.fabMenuOpen ? $r('sys.symbol.xmark') : $r('sys.symbol.plus'))
        .fontSize(24)
        .fontColor([this.fabMenuOpen
          ? $r('app.color.color_text_primary')
          : $r('app.color.accent_blue')])
    }
    .width('100%')
    .height('100%')
    .onClick(() => {
      this.toggleFabMenu()
    })
  }

  private createAddMiniBar(): HdsTabsMiniBar {
    return {
      miniBarBuilder: (): void => this.buildAddMiniBarContent(),
      miniBarWidth: { smallWidth: 56, mediumWidth: 56, largeWidth: 56 },
      miniBarStyle: HdsBarStyle.COLLAPSE,
      enableMiniBarBackground: true,
      enableMiniBarClip: true,
      barLayoutMode: HdsBarLayoutMode.HORIZONTAL,
      onBarStyleChange: (
        miniBarStyle: HdsBarStyle,
        tabBarStyle: HdsBarStyle,
        miniBarWidth: number,
        tabBarWidth: number,
        mode: HdsTabsBarChangeMode
      ): void => {
        Logger.info('Index',
          `HdsTabs barStyleChange mini=${miniBarStyle} tab=${tabBarStyle} mw=${miniBarWidth} tw=${tabBarWidth} mode=${mode}`)
        if (mode === HdsTabsBarChangeMode.USER_CLICK) {
          this.toggleFabMenu()
          if (miniBarStyle === HdsBarStyle.EXPAND) {
            this.hdsTabsController.applyMiniBarStyle(HdsBarStyle.COLLAPSE)
          }
        }
      }
    }
  }

  @Builder
  private buildFallbackDockTabItem(index: number, label: string, symbol: Resource) {
    Column({ space: 2 }) {
      Stack({ alignContent: Alignment.TopEnd }) {
        SymbolGlyph(symbol)
          .fontSize(20)
          .fontColor([this.currentTab === index
            ? $r('app.color.accent_blue')
            : $r('app.color.color_icon_secondary')])
        if (index === 2 && this.appState.overdueCount > 0) {
          Text(this.appState.overdueCount > 99 ? '99+' : `${this.appState.overdueCount}`)
            .fontSize(9.5)
            .fontWeight(FontWeight.Bold)
            .fontColor('#FFFFFF')
            .constraintSize({ minWidth: 16 })
            .height(16)
            .padding({ left: 4, right: 4 })
            .textAlign(TextAlign.Center)
            .borderRadius(8)
            .backgroundColor($r('app.color.color_error'))
            .offset({ x: 8, y: -4 })
        } else if (index === 3 && this.appState.pendingDraftCount > 0) {
          Circle({ width: 7, height: 7 })
            .fill($r('app.color.color_warning'))
            .offset({ x: 4, y: -2 })
        }
      }
      Text(label)
        .fontSize(10.5)
        .fontWeight(this.currentTab === index ? FontWeight.Bold : FontWeight.Medium)
        .fontColor(this.currentTab === index
          ? $r('app.color.accent_blue')
          : $r('app.color.color_text_tertiary'))
        .maxLines(1)
    }
    .justifyContent(FlexAlign.Center)
    .alignItems(HorizontalAlign.Center)
    .layoutWeight(1)
    .height(48)
    .borderRadius(24)
    .backgroundColor(this.currentTab === index
      ? $r('app.color.color_brand_container')
      : Color.Transparent)
    .clickEffect({ scale: 0.94, level: ClickEffectLevel.LIGHT })
    .onClick(() => {
      HapticUtil.soft()
      this.selectTab(index)
    })
  }

  @Builder
  private buildHdsTabContents() {
    TabContent() {
      BookTabView({
        controller: this.bookCtrl,
        onOpenEventDetail: (eventId: string) => {
          this.openEventDetail(eventId)
        },
        onOpenBookWall: () => {
          this.openBookWall()
        }
      })
    }
    .tabBar(this.buildDockTabItem(0, '事件簿', $r('sys.symbol.book_pages_fill')))

    TabContent() {
      NotesTabView({
        controller: this.notesCtrl,
        onOpenEventDetail: (eventId: string) => {
          this.openEventDetail(eventId)
        }
      })
    }
    .tabBar(this.buildDockTabItem(1, '笔记', $r('sys.symbol.doc_plaintext')))

    TabContent() {
      TodoTabView({
        controller: this.todoCtrl,
        onOpenEventDetail: (eventId: string) => {
          this.openEventDetail(eventId)
        }
      })
    }
    .tabBar(this.buildDockTabItem(2, '待办', $r('sys.symbol.checkmark_circle_fill')))

    TabContent() {
      MeTabView({
        controller: this.meCtrl,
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
    .tabBar(this.buildDockTabItem(3, '我的', $r('sys.symbol.person_fill')))
  }

  @Builder
  private buildFallbackTabContents() {
    TabContent() {
      BookTabView({
        controller: this.bookCtrl,
        onOpenEventDetail: (eventId: string) => {
          this.openEventDetail(eventId)
        },
        onOpenBookWall: () => {
          this.openBookWall()
        }
      })
    }

    TabContent() {
      NotesTabView({
        controller: this.notesCtrl,
        onOpenEventDetail: (eventId: string) => {
          this.openEventDetail(eventId)
        }
      })
    }

    TabContent() {
      TodoTabView({
        controller: this.todoCtrl,
        onOpenEventDetail: (eventId: string) => {
          this.openEventDetail(eventId)
        }
      })
    }

    TabContent() {
      MeTabView({
        controller: this.meCtrl,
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
  }

  @Builder
  private buildNavDestination(name: string, param: Object) {
    if (name === AppConstants.ROUTE_BOOK_WALL) {
      BookWallPage({
        onSelectBook: (bookId: string) => {
          void this.appState.selectActiveBook(bookId)
          this.selectTab(0)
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
      Stack({ alignContent: Alignment.Bottom }) {
        if (HdsMaterialCompat.isFloatingStyleSupported()) {
          // API 23+ Native Fullscreen HdsTabs with Unified Immersive Floating Bar + MiniBar "+"
          HdsTabs({ index: this.currentTab, controller: this.hdsTabsController }) {
            this.buildHdsTabContents()
          }
          .vertical(false)
          .barPosition(BarPosition.End)
          .barMode(BarMode.Fixed)
          .barOverlap(true)
          .scrollable(false)
          .barFloatingStyle({
            barBottomMargin: this.getBottomAvoid() + 12,
            barSideMargin: 16,
            systemMaterialEffect: HdsMaterialCompat.buildImmersiveSystemMaterialEffect(),
            miniBar: this.createAddMiniBar()
          })
          .onTabBarClick((idx: number): void => {
            HapticUtil.soft()
            if (this.fabMenuOpen) {
              this.fabMenuOpen = false
            }
            if (this.currentTab !== idx) {
              this.currentTab = idx
            }
          })
          .onChange((idx: number): void => {
            if (this.currentTab !== idx) {
              this.currentTab = idx
            }
            if (this.fabMenuOpen) {
              this.fabMenuOpen = false
            }
          })
          .width('100%')
          .height('100%')
          .backgroundColor($r('app.color.color_page_bg'))
        } else {
          // Fallback for API < 23
          Tabs({ index: this.currentTab, controller: this.fallbackTabsController }) {
            this.buildFallbackTabContents()
          }
          .barHeight(0)
          .scrollable(false)
          .onChange((idx: number): void => {
            this.currentTab = idx
            if (this.fabMenuOpen) {
              this.fabMenuOpen = false
            }
          })
          .width('100%')
          .height('100%')
          .backgroundColor($r('app.color.color_page_bg'))

          Row({ space: 10 }) {
            Row({ space: 2 }) {
              this.buildFallbackDockTabItem(0, '事件簿', $r('sys.symbol.book_pages_fill'))
              this.buildFallbackDockTabItem(1, '笔记', $r('sys.symbol.doc_plaintext'))
              this.buildFallbackDockTabItem(2, '待办', $r('sys.symbol.checkmark_circle_fill'))
              this.buildFallbackDockTabItem(3, '我的', $r('sys.symbol.person_fill'))
            }
            .layoutWeight(1)
            .height(FALLBACK_DOCK_BAR_HEIGHT)
            .padding({ left: 4, right: 4 })
            .borderRadius(FALLBACK_DOCK_BAR_HEIGHT / 2)
            .backgroundBlurStyle(BlurStyle.Regular)
            .backgroundColor($r('app.color.popup_menu_panel_glass_tint'))
            .border({ width: 1, color: $r('app.color.color_outline_strong') })
            .shadow({ radius: 14, color: $r('app.color.popup_menu_panel_shadow'), offsetX: 0, offsetY: 4 })
            .alignItems(VerticalAlign.Center)

            Stack({ alignContent: Alignment.Center }) {
              SymbolGlyph(this.fabMenuOpen ? $r('sys.symbol.xmark') : $r('sys.symbol.plus'))
                .fontSize(24)
                .fontColor([this.fabMenuOpen
                  ? $r('app.color.color_text_primary')
                  : $r('app.color.accent_blue')])
            }
            .width(FALLBACK_DOCK_BAR_HEIGHT)
            .height(FALLBACK_DOCK_BAR_HEIGHT)
            .borderRadius(FALLBACK_DOCK_BAR_HEIGHT / 2)
            .backgroundBlurStyle(BlurStyle.Regular)
            .backgroundColor($r('app.color.popup_menu_panel_glass_tint'))
            .border({ width: 1, color: $r('app.color.color_outline_strong') })
            .shadow({ radius: 14, color: $r('app.color.popup_menu_panel_shadow'), offsetX: 0, offsetY: 4 })
            .clickEffect({ scale: 0.94, level: ClickEffectLevel.LIGHT })
            .onClick(() => {
              this.toggleFabMenu()
            })
          }
          .width('100%')
          .constraintSize({ maxWidth: 460 })
          .padding({ left: 16, right: 16, bottom: this.getBottomAvoid() + 12 })
          .alignItems(VerticalAlign.Center)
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
      }
      .width('100%')
      .height('100%')
    }
    .hideBackButton(true)
    .hideTitleBar(false)
    .mode(NavigationMode.Stack)
    .titleMode(HdsNavigationTitleMode.MINI)
    .titleBar(HdsNavigationUtil.buildImmersiveTitleBarOptions(this.buildCurrentTabTitleBarOptions()))
    .bindToScrollable([this.getCurrentTabScroller()])
    .navDestination(this.buildNavDestination)
    .ignoreLayoutSafeArea([LayoutSafeAreaType.SYSTEM], [LayoutSafeAreaEdge.TOP, LayoutSafeAreaEdge.BOTTOM])
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.color_page_bg'))
  }

  @Builder
  private buildImageLightboxCover() {
    ImageLightboxOverlay({
      images: this.appState.lightboxImages,
      localPaths: this.appState.lightboxLocalPaths,
      initialIndex: this.appState.lightboxIndex,
      onClose: () => {
        this.appState.closeImageLightbox()
      }
    })
  }

  build() {
    Stack({ alignContent: Alignment.Top }) {
      if (this.appState.appStage === 'splash') {
        Stack({ alignContent: Alignment.Center }) {
          Image($r('app.media.startup_app_icon'))
            .width(192)
            .height(192)
            .objectFit(ImageFit.Contain)
        }
        .width('100%')
        .height('100%')
        .backgroundColor($r('app.color.startup_window_background'))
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

      // Fullscreen High-Res Image Lightbox (native full-screen modal cover so system edge-swipe back closes preview first)
      Row()
        .width(0)
        .height(0)
        .bindContentCover(this.appState.lightboxVisible, this.buildImageLightboxCover(), {
          modalTransition: ModalTransition.ALPHA,
          backgroundColor: '#000000',
          onWillDismiss: (dismissAction: DismissContentCoverAction): void => {
            this.appState.closeImageLightbox()
            dismissAction.dismiss()
          },
          onDisappear: (): void => {
            if (this.appState.lightboxVisible) {
              this.appState.closeImageLightbox()
            }
          }
        })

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
