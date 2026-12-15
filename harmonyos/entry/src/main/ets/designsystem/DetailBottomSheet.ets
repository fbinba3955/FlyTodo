import { common } from '@kit.AbilityKit'
import { ComponentContent, UIContext, uiMaterial, window } from '@kit.ArkUI'
import deviceInfo from '@ohos.deviceInfo'

const DETAIL_SHEET_MAX_HEIGHT: string = '66.66%'
const DETAIL_SHEET_HEADER_HEIGHT: number = 72

@ObservedV2
export class DetailBottomSheetLayout {
  @Trace maxContentHeight: number = 320
  @Trace height: string = DETAIL_SHEET_MAX_HEIGHT
  material?: uiMaterial.ImmersiveMaterial
  onHeightChange?: () => void
  private appWindow?: window.Window
  private windowSizeChange?: (size: window.Size) => void
  private maxSheetHeight: number = 0
  private contentHeight: number = 0
  private readonly headerHeight: number

  constructor(headerHeight: number = DETAIL_SHEET_HEADER_HEIGHT) {
    this.headerHeight = headerHeight
  }

  start(uiContext: UIContext): void {
    this.material = this.getMaterial()
    try {
      const context = uiContext.getHostContext() as common.UIAbilityContext
      const appWindow = context.windowStage.getMainWindowSync()
      const onResize = (size: window.Size): void => this.updateWindowHeight(uiContext.px2vp(size.height))
      this.updateWindowHeight(uiContext.px2vp(appWindow.getWindowProperties().windowRect.height))
      appWindow.on('windowSizeChange', onResize)
      this.appWindow = appWindow
      this.windowSizeChange = onResize
    } catch (_) {
    }
  }

  stop(): void {
    const callback = this.windowSizeChange
    this.windowSizeChange = undefined
    this.onHeightChange = undefined
    if (callback === undefined) {
      return
    }
    try {
      this.appWindow?.off('windowSizeChange', callback)
    } catch (_) {
    }
    this.appWindow = undefined
  }

  onContentHeightChange(height: number): void {
    const measuredHeight = Math.ceil(height)
    if (!Number.isFinite(measuredHeight) || measuredHeight <= 0 || measuredHeight === this.contentHeight) {
      return
    }
    this.contentHeight = measuredHeight
    this.updateHeight()
  }

  private updateWindowHeight(heightVp: number): void {
    if (!Number.isFinite(heightVp) || heightVp <= 0) {
      return
    }
    this.maxSheetHeight = Math.max(1, Math.floor(heightVp * 2 / 3))
    this.maxContentHeight = Math.max(1, this.maxSheetHeight - this.headerHeight)
    this.updateHeight()
  }

  private updateHeight(): void {
    const height = this.maxSheetHeight > 0 && this.contentHeight > 0
      ? `${Math.min(this.maxSheetHeight, this.contentHeight + this.headerHeight)}vp`
      : DETAIL_SHEET_MAX_HEIGHT
    if (height === this.height) {
      return
    }
    this.height = height
    this.onHeightChange?.()
  }

  private getMaterial(): uiMaterial.ImmersiveMaterial | undefined {
    try {
      if (deviceInfo.sdkApiVersion >= 26 && uiMaterial.isImmersiveMaterialSupported() &&
        uiMaterial.getMaterialInfo().state !== uiMaterial.MaterialState.DISABLE) {
        return new uiMaterial.ImmersiveMaterial()
      }
    } catch (_) {
    }
    return undefined
  }
}

export class DetailBottomSheetController {
  private dismiss?: (action?: () => void) => void
  private pendingAction?: () => void

  open<T extends Object>(
    uiContext: UIContext,
    builder: WrappedBuilder<[T]>,
    params: T,
    title: SheetTitleOptions,
    layout: DetailBottomSheetLayout
  ): void {
    if (this.dismiss !== undefined) {
      return
    }
    let content: ComponentContent<T>
    try {
      content = new ComponentContent(uiContext, builder, params)
    } catch (_) {
      return
    }
    let opened = false
    let closeRequested = false
    let disappearing = false
    let released = false
    layout.start(uiContext)
    let appliedHeight = layout.height

    const syncSheetHeight = (): void => {
      if (!opened || closeRequested || disappearing || released) {
        return
      }
      const height = layout.height
      if (height === appliedHeight) {
        return
      }
      appliedHeight = height
      void uiContext.updateBindSheet(content, { height: height }, true).catch((): void => {})
    }
    layout.onHeightChange = syncSheetHeight

    const release = (runAction: boolean): void => {
      if (released) {
        return
      }
      released = true
      layout.stop()
      if (!content.isDisposed()) {
        content.dispose()
      }
      const action = this.pendingAction
      this.pendingAction = undefined
      this.dismiss = undefined
      if (runAction) {
        action?.()
      }
    }
    const closeOpened = async (): Promise<void> => {
      try {
        await uiContext.closeBindSheet(content)
      } catch (_) {
        release(false)
      }
    }
    this.dismiss = (action?: () => void): void => {
      if (closeRequested || disappearing) {
        return
      }
      closeRequested = true
      this.pendingAction = action
      if (opened) {
        void closeOpened()
      }
    }

    const options: SheetOptions = {
      height: appliedHeight,
      preferType: SheetType.BOTTOM,
      title: title,
      systemMaterial: layout.material,
      onWillDisappear: (): void => {
        disappearing = true
      },
      onDisappear: (): void => release(true)
    }
    try {
      void uiContext.openBindSheet(content, options).then((): void => {
        opened = true
        if (closeRequested && !disappearing && !released) {
          void closeOpened()
        } else {
          syncSheetHeight()
        }
      }).catch((): void => release(false))
    } catch (_) {
      release(false)
    }
  }

  select(action: () => void): void {
    this.dismiss?.(action)
  }

  close(): void {
    this.pendingAction = undefined
    this.dismiss?.()
  }
}
