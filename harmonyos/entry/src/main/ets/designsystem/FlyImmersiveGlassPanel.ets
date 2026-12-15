import { common } from '@kit.AbilityKit'
import { ThemePreferenceStore } from './ThemePreferenceStore'

@Component
export struct FlyImmersiveGlassPanel {
  @Builder
  defaultPanelContent() {
  }

  @BuilderParam panelContent: () => void = this.defaultPanelContent
  @Prop panelWidth: Length = '88%'
  @Prop panelMaxWidth: Length = 420
  @Prop panelMaxHeight: Length = '84%'
  @Prop panelPadding: Length = 20
  @Prop panelRadius: Length = 28
  @Prop overlayColor?: ResourceColor = undefined
  @Prop panelBackgroundColor?: ResourceColor = undefined
  @Prop panelBorderColor?: ResourceColor = undefined
  @Prop panelShadowColor?: ResourceColor = undefined
  @Prop overlayBlur: number = 28
  @Prop panelBackdropBlur: number = 28
  @Prop panelShadowRadius: number = -1
  @Prop panelShadowOffsetY: number = -1
  @Prop panelAppearDuration: number = 220
  @Prop forceDarkMode: boolean = false
  onBackdropClick: () => void = () => {}

  @State private panelVisible: boolean = false

  aboutToAppear(): void {
    this.panelVisible = false
    setTimeout(() => {
      this.panelVisible = true
    }, 0)
  }

  private isDarkMode(): boolean {
    if (this.forceDarkMode) {
      return true
    }
    const ctx = this.getUIContext().getHostContext() as common.Context
    return ThemePreferenceStore.getInstance().isDarkMode(ctx)
  }

  private getOverlayColor(): ResourceColor {
    if (this.overlayColor !== undefined) {
      return this.overlayColor
    }
    return this.isDarkMode() ? 'rgba(0, 0, 0, 0.48)' : 'rgba(17, 24, 39, 0.36)'
  }

  private getPanelBackgroundColor(): ResourceColor {
    if (this.panelBackgroundColor !== undefined) {
      return this.panelBackgroundColor
    }
    return this.isDarkMode() ? 'rgba(26, 26, 26, 0.88)' : 'rgba(255, 255, 255, 0.86)'
  }

  private getPanelBorderColor(): ResourceColor {
    if (this.panelBorderColor !== undefined) {
      return this.panelBorderColor
    }
    return this.isDarkMode() ? 'rgba(255, 255, 255, 0.16)' : 'rgba(18, 31, 44, 0.12)'
  }

  private getPanelShadowColor(): ResourceColor {
    if (this.panelShadowColor !== undefined) {
      return this.panelShadowColor
    }
    return this.isDarkMode() ? 'rgba(0, 0, 0, 0.48)' : 'rgba(18, 31, 44, 0.12)'
  }

  private getPanelShadowRadius(): number {
    if (this.panelShadowRadius >= 0) {
      return this.panelShadowRadius
    }
    return this.isDarkMode() ? 32 : 20
  }

  private getPanelShadowOffsetY(): number {
    if (this.panelShadowOffsetY >= 0) {
      return this.panelShadowOffsetY
    }
    return this.isDarkMode() ? 16 : 8
  }

  build() {
    Stack({ alignContent: Alignment.Center }) {
      Row()
        .width('100%')
        .height('100%')
        .backgroundColor(this.getOverlayColor())
        .backdropBlur(this.overlayBlur)
        .onClick(() => {
          this.onBackdropClick()
        })

      Column() {
        this.panelContent()
      }
      .width(this.panelWidth)
      .constraintSize({ maxWidth: this.panelMaxWidth, maxHeight: this.panelMaxHeight })
      .padding(this.panelPadding)
      .backgroundBlurStyle(BlurStyle.Regular, {
        colorMode: this.forceDarkMode ? ThemeColorMode.DARK : ThemeColorMode.SYSTEM,
        adaptiveColor: AdaptiveColor.DEFAULT,
        scale: 1.0
      })
      .backdropBlur(this.panelBackdropBlur)
      .backgroundColor(this.getPanelBackgroundColor())
      .border({ width: 1, color: this.getPanelBorderColor(), radius: this.panelRadius })
      .borderRadius(this.panelRadius)
      .clip(true)
      .shadow({
        radius: this.getPanelShadowRadius(),
        color: this.getPanelShadowColor(),
        offsetX: 0,
        offsetY: this.getPanelShadowOffsetY()
      })
      .opacity(this.panelVisible ? 1 : 0)
      .scale({ x: this.panelVisible ? 1 : 0.96, y: this.panelVisible ? 1 : 0.96 })
      .translate({ x: 0, y: this.panelVisible ? 0 : 16 })
      .animation({ duration: this.panelAppearDuration, curve: Curve.EaseOut })
      .onClick(() => {
      })
    }
    .width('100%')
    .height('100%')
  }
}
