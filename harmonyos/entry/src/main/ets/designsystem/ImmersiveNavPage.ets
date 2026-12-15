import {
  HdsNavDestination,
  HdsNavigationMenuItemOptions,
  HdsNavigationMenuContentOptions,
  HdsNavigationTitle,
  TitleBarContentOptions,
  BottomBuilderParams,
  DynamicHideParams,
  HdsNavDestinationTitleMode
} from '@kit.UIDesignKit'
import { common } from '@kit.AbilityKit'
import { window } from '@kit.ArkUI'
import { HdsNavigationUtil } from './HdsNavigationUtil'

@Component
export struct ImmersiveNavPage {
  @Prop title: ResourceStr = ''
  @Prop useLightTitleBarIcons: boolean = false
  @Prop hideTitleBar: boolean = false
  @Prop hideBackButton: boolean = false
  menuItems: Array<HdsNavigationMenuItemOptions> = []
  @Prop menuMaxCount: number = 3
  menuItemsBuilder?: (refreshKey: string) => Array<HdsNavigationMenuItemOptions>
  titleStackBuilder?: () => void
  @Prop menuRefreshKey: string = ''
  @Prop dynamicHideParams: DynamicHideParams = {
    hideBottomBuilder: false
  }
  @Prop titleMode: HdsNavDestinationTitleMode = HdsNavDestinationTitleMode.MINI
  scroller: Scroller = new Scroller()
  scrollers: Scroller[] = []
  navOnWillAppear: () => void = () => {}
  navOnAppear: () => void = () => {}
  navOnShown: () => void = () => {}
  navOnReady: (context: NavDestinationContext) => void = (_context: NavDestinationContext): void => {}
  navOnWillHide: () => void = () => {}
  navOnActive: () => void = () => {}
  navOnInactive: () => void = () => {}
  navOnDisAppear: () => void = () => {}
  navOnBackPressed: () => boolean = () => false
  @BuilderParam content: () => void = this.defaultContent
  bottomBuilder?: BottomBuilderParams
  bottomBuilderFactory?: (refreshKey: string) => BottomBuilderParams | undefined
  @Prop bottomRefreshKey: string = ''
  mWindow: window.Window | undefined = undefined

  @Builder
  defaultContent() {
  }

  private createTitleBarContent(): TitleBarContentOptions {
    const titleOptions: HdsNavigationTitle = {
      mainTitle: this.titleStackBuilder === undefined ? this.title : ''
    }
    const titleBarContent: TitleBarContentOptions = {
      title: titleOptions
    }
    if (this.titleStackBuilder !== undefined) {
      titleBarContent.stackBuilder = () => {
        this.titleStackBuilder?.()
      }
    }
    const items = this.menuItemsBuilder !== undefined ? this.menuItemsBuilder(this.menuRefreshKey) : this.menuItems
    const menuContent: HdsNavigationMenuContentOptions = {
      value: items,
      maxCount: this.menuMaxCount
    }
    titleBarContent.menu = menuContent
    const activeBottom: BottomBuilderParams | undefined = this.bottomBuilderFactory !== undefined
      ? this.bottomBuilderFactory(this.bottomRefreshKey)
      : this.bottomBuilder
    if (!this.hideTitleBar && activeBottom !== undefined) {
      titleBarContent.bottomBuilder = activeBottom
    }
    return titleBarContent
  }

  build() {
    HdsNavDestination() {
      this.content()
    }
    .titleBar(HdsNavigationUtil.buildNavDestTitleBarOptions(this.createTitleBarContent(), this.useLightTitleBarIcons))
    .titleMode(this.titleMode)
    .hideTitleBar(this.hideTitleBar, false)
    .hideBackButton(this.hideBackButton)
    .bindToScrollable(this.scrollers.length > 0 ? this.scrollers : [this.scroller])
    .ignoreLayoutSafeArea([LayoutSafeAreaType.SYSTEM], [LayoutSafeAreaEdge.TOP, LayoutSafeAreaEdge.BOTTOM])
    .dynamicHideTitleBar(this.dynamicHideParams)
    .onReady((context: NavDestinationContext): void => this.navOnReady(context))
    .onWillAppear(() => {
      try {
        const context = this.getUIContext().getHostContext() as common.UIAbilityContext
        this.mWindow = context.windowStage.getMainWindowSync()
      } catch (_) {
      }
      this.navOnWillAppear()
    })
    .onAppear(() => {
      this.navOnAppear()
    })
    .onShown(() => {
      try {
        this.mWindow?.setWindowLayoutFullScreen(true)
        this.mWindow?.setSpecificSystemBarEnabled('navigationIndicator', true)
        this.mWindow?.setSpecificSystemBarEnabled('status', true)
      } catch (_) {
      }
      this.navOnShown()
    })
    .onWillHide(() => this.navOnWillHide())
    .onActive(() => this.navOnActive())
    .onInactive(() => this.navOnInactive())
    .onDisAppear(() => this.navOnDisAppear())
    .onBackPressed(() => this.navOnBackPressed())
  }
}
