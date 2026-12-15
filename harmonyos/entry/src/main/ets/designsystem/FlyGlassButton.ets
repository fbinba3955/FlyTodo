import { common } from '@kit.AbilityKit'
import { ThemePreferenceStore } from './ThemePreferenceStore'

export enum FlyGlassActionButtonType {
  Secondary = 0,
  Primary = 1,
  Danger = 2,
  Warning = 3,
  Success = 4,
  Emphasized = 5
}

@Component
export struct FlyGlassCloseButton {
  @Builder
  defaultButtonContent() {
    SymbolGlyph(this.icon)
      .fontSize(this.iconSize)
      .fontColor([this.getIconColor()])
  }

  @BuilderParam buttonContent: () => void = this.defaultButtonContent

  @Prop buttonWidth: Length = 36
  @Prop buttonHeight: Length = 36
  @Prop buttonRadius: Length = 18
  @Prop iconSize: number = 16
  @Prop icon: Resource = $r('sys.symbol.xmark')
  @Prop iconColor?: ResourceColor = undefined
  @Prop buttonBackgroundColor?: ResourceColor = undefined
  @Prop buttonBorderColor?: ResourceColor = undefined
  @Prop buttonBorderWidth: number = 1
  @Prop backdropBlurRadius: number = 0
  @Prop buttonType: FlyGlassActionButtonType = FlyGlassActionButtonType.Secondary
  @Prop emphasizedStyle: boolean = false
  @Prop clickScale: number = 0.94
  @Prop forceDarkMode: boolean = false
  clickAction: () => void = () => {}

  private isDarkMode(): boolean {
    if (this.forceDarkMode) {
      return true
    }
    const ctx = this.getUIContext().getHostContext() as common.Context
    return ThemePreferenceStore.getInstance().isDarkMode(ctx)
  }

  private getIconColor(): ResourceColor {
    if (this.iconColor !== undefined) {
      return this.iconColor
    }
    if (this.buttonType === FlyGlassActionButtonType.Emphasized) {
      return this.isDarkMode() ? '#F5F5F5' : '#202020'
    }
    if (this.buttonType !== FlyGlassActionButtonType.Secondary) {
      return '#FFFFFF'
    }
    if (this.forceDarkMode) {
      return '#F5F5F5'
    }
    return $r('app.color.color_icon_primary')
  }

  private getButtonBackgroundColor(): ResourceColor {
    if (this.buttonBackgroundColor !== undefined) {
      return this.buttonBackgroundColor
    }
    switch (this.buttonType) {
      case FlyGlassActionButtonType.Primary:
        return this.forceDarkMode ? 'rgba(255, 255, 255, 0.20)' : $r('app.color.color_brand')
      case FlyGlassActionButtonType.Emphasized:
        return this.isDarkMode() ? '#99696969' : '#C2FFFFFF'
      case FlyGlassActionButtonType.Danger:
        return this.isDarkMode() ? '#D32F2F' : '#C62828'
      case FlyGlassActionButtonType.Warning:
        return this.isDarkMode() ? '#BF6720' : '#A65316'
      case FlyGlassActionButtonType.Success:
        return this.isDarkMode() ? '#277B50' : '#216A45'
      default:
        break
    }
    if (this.emphasizedStyle) {
      return this.isDarkMode() ? 'rgba(24, 24, 24, 0.82)' : 'rgba(255, 255, 255, 0.92)'
    }
    return this.isDarkMode() ? '#66535353' : '#94FFFFFF'
  }

  private getButtonBorderColor(): ResourceColor {
    if (this.buttonBorderColor !== undefined) {
      return this.buttonBorderColor
    }
    if (this.buttonType === FlyGlassActionButtonType.Emphasized) {
      return this.isDarkMode() ? '#80FFFFFF' : '#40000000'
    }
    if (this.emphasizedStyle) {
      return this.isDarkMode() ? 'rgba(255, 255, 255, 0.34)' : 'rgba(18, 31, 44, 0.28)'
    }
    return this.isDarkMode() ? 'rgba(255, 255, 255, 0.34)' : 'rgba(0, 0, 0, 0.18)'
  }

  build() {
    Button({ type: ButtonType.Normal }) {
      Row() {
        this.buttonContent()
      }
      .width('100%')
      .height('100%')
      .justifyContent(FlexAlign.Center)
      .alignItems(VerticalAlign.Center)
    }
    .width(this.buttonWidth)
    .height(this.buttonHeight)
    .padding(0)
    .backgroundColor(this.getButtonBackgroundColor())
    .border({ width: this.buttonBorderWidth, color: this.getButtonBorderColor(), radius: this.buttonRadius })
    .borderRadius(this.buttonRadius)
    .backdropBlur(this.backdropBlurRadius)
    .clip(true)
    .clickEffect({ scale: this.clickScale, level: ClickEffectLevel.LIGHT })
    .onClick(() => {
      this.clickAction()
    })
  }
}

@Component
export struct FlyGlassActionButton {
  @Builder
  defaultButtonContent() {
    Text(this.text)
      .fontSize(this.fontSizeValue)
      .fontWeight(this.getFontWeight())
      .fontColor(this.getTextColor())
      .maxLines(1)
      .textOverflow({ overflow: TextOverflow.Ellipsis })
  }

  @BuilderParam buttonContent: () => void = this.defaultButtonContent

  @Prop text: string | Resource = ''
  @Prop buttonType: FlyGlassActionButtonType = FlyGlassActionButtonType.Secondary
  @Prop heightValue: number = 42
  @Prop fontSizeValue: number = 14
  @Prop borderRadiusValue: number = 21
  @Prop adaptiveContent: boolean = false
  @Prop contentHorizontalPadding: number = 14
  @Prop contentVerticalPadding: number = 9
  @Prop secondaryTextColor?: ResourceColor = undefined
  @Prop primaryTextColor?: ResourceColor = undefined
  @Prop secondaryBackgroundColor?: ResourceColor = undefined
  @Prop primaryBackgroundColor?: ResourceColor = undefined
  @Prop secondaryBorderColor?: ResourceColor = undefined
  @Prop primaryBorderColor?: ResourceColor = undefined
  @Prop backdropBlurRadius: number = 0
  @Prop buttonEnabled: boolean = true
  @Prop clickScale: number = 0.97
  @Prop forceDarkMode: boolean = false
  clickAction: () => void = () => {}

  private isPrimary(): boolean {
    return this.buttonType === FlyGlassActionButtonType.Primary
  }

  private isDanger(): boolean {
    return this.buttonType === FlyGlassActionButtonType.Danger
  }

  private isStatusButton(): boolean {
    return this.isDanger() ||
      this.buttonType === FlyGlassActionButtonType.Warning ||
      this.buttonType === FlyGlassActionButtonType.Success
  }

  private isDarkMode(): boolean {
    if (this.forceDarkMode) {
      return true
    }
    const ctx = this.getUIContext().getHostContext() as common.Context
    return ThemePreferenceStore.getInstance().isDarkMode(ctx)
  }

  private getTextColor(): ResourceColor {
    if (this.buttonType === FlyGlassActionButtonType.Emphasized) {
      return this.primaryTextColor ?? (this.isDarkMode() ? '#F5F5F5' : '#202020')
    }
    if (this.isStatusButton()) {
      return '#FFFFFF'
    }
    if (this.isPrimary()) {
      if (this.primaryTextColor !== undefined) {
        return this.primaryTextColor
      }
      return this.forceDarkMode ? 'rgba(248, 250, 252, 0.96)' : $r('app.color.color_text_on_brand')
    }
    if (this.secondaryTextColor !== undefined) {
      return this.secondaryTextColor
    }
    return this.forceDarkMode ? '#F5F5F5' : $r('app.color.color_text_secondary')
  }

  private getFontWeight(): FontWeight | number {
    return this.isPrimary() || this.buttonType === FlyGlassActionButtonType.Emphasized
      ? FontWeight.Bold
      : FontWeight.Medium
  }

  private getBackgroundColor(): ResourceColor {
    if (this.buttonType === FlyGlassActionButtonType.Emphasized) {
      return this.primaryBackgroundColor ?? (this.isDarkMode() ? '#99696969' : '#C2FFFFFF')
    }
    if (this.isDanger()) {
      return this.isDarkMode() ? '#D32F2F' : '#C62828'
    }
    if (this.buttonType === FlyGlassActionButtonType.Warning) {
      return this.isDarkMode() ? '#BF6720' : '#A65316'
    }
    if (this.buttonType === FlyGlassActionButtonType.Success) {
      return this.isDarkMode() ? '#277B50' : '#216A45'
    }
    if (this.isPrimary()) {
      if (this.primaryBackgroundColor !== undefined) {
        return this.primaryBackgroundColor
      }
      return this.forceDarkMode ? 'rgba(255, 255, 255, 0.20)' : $r('app.color.color_brand')
    }
    if (this.secondaryBackgroundColor !== undefined) {
      return this.secondaryBackgroundColor
    }
    return this.isDarkMode() ? '#66535353' : '#94FFFFFF'
  }

  private getBorderColor(): ResourceColor {
    if (this.buttonType === FlyGlassActionButtonType.Emphasized) {
      return this.primaryBorderColor ?? (this.isDarkMode() ? '#80FFFFFF' : '#40000000')
    }
    if (this.isStatusButton()) {
      return this.isDarkMode() ? 'rgba(255, 255, 255, 0.26)' : 'rgba(0, 0, 0, 0.12)'
    }
    if (this.isPrimary()) {
      if (this.primaryBorderColor !== undefined) {
        return this.primaryBorderColor
      }
      if (this.forceDarkMode) {
        return 'rgba(255, 255, 255, 0.28)'
      }
      return this.isDarkMode() ? 'rgba(255, 255, 255, 0.26)' : 'rgba(18, 31, 44, 0.12)'
    }
    if (this.secondaryBorderColor !== undefined) {
      return this.secondaryBorderColor
    }
    return this.isDarkMode() ? 'rgba(255, 255, 255, 0.34)' : 'rgba(0, 0, 0, 0.18)'
  }

  private handleClick(): void {
    if (this.buttonEnabled) {
      this.clickAction()
    }
  }

  build() {
    if (this.adaptiveContent) {
      Button({ type: ButtonType.Normal }) {
        Row() {
          this.buttonContent()
        }
        .justifyContent(FlexAlign.Center)
        .alignItems(VerticalAlign.Center)
      }
      .padding({
        left: this.contentHorizontalPadding,
        right: this.contentHorizontalPadding,
        top: this.contentVerticalPadding,
        bottom: this.contentVerticalPadding
      })
      .buttonStyle(ButtonStyleMode.NORMAL)
      .backgroundColor(this.getBackgroundColor())
      .border({ width: 1, color: this.getBorderColor(), radius: this.borderRadiusValue })
      .borderRadius(this.borderRadiusValue)
      .backdropBlur(this.backdropBlurRadius)
      .clip(true)
      .opacity(this.buttonEnabled ? 1 : 0.45)
      .clickEffect({ scale: this.clickScale, level: ClickEffectLevel.LIGHT })
      .onClick((): void => this.handleClick())
    } else {
      Button({ type: ButtonType.Normal }) {
        Row() {
          this.buttonContent()
        }
        .width('100%')
        .height('100%')
        .justifyContent(FlexAlign.Center)
        .alignItems(VerticalAlign.Center)
      }
      .width('100%')
      .height(this.heightValue)
      .padding(0)
      .buttonStyle(ButtonStyleMode.NORMAL)
      .backgroundColor(this.getBackgroundColor())
      .border({ width: 1, color: this.getBorderColor(), radius: this.borderRadiusValue })
      .borderRadius(this.borderRadiusValue)
      .backdropBlur(this.backdropBlurRadius)
      .clip(true)
      .opacity(this.buttonEnabled ? 1 : 0.45)
      .clickEffect({ scale: this.clickScale, level: ClickEffectLevel.LIGHT })
      .onClick((): void => this.handleClick())
    }
  }
}
