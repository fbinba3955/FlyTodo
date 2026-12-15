import { LuminousChip } from './LuminousChip'

/**
 * 复用自 Flymby 鸿蒙版的通用光感胶囊按钮（FlyButton）。
 */
@Component
export struct FlyButton {
  @Prop text: string | Resource = ''
  @Prop textColor: ResourceColor = $r('app.color.color_text_primary')
  @Prop textFontSize: number = 12.5
  @Prop textFontWeight: FontWeight | number = FontWeight.Medium
  @Prop textMaxLines: number = 1

  @Prop leadingSymbol: Resource | undefined = undefined
  @Prop leadingSymbolColor: ResourceColor = $r('app.color.color_icon_secondary')
  @Prop leadingSymbolSize: number = 13

  @Prop trailingSymbol: Resource | undefined = undefined
  @Prop trailingSymbolColor: ResourceColor = $r('app.color.color_icon_secondary')
  @Prop trailingSymbolSize: number = 12
  @Prop showChevron: boolean = false

  @Prop contentSpacing: number = 4
  @Prop horizontalPadding: number = 12
  @Prop verticalPadding: number = 6
  @Prop buttonHeight: number = 32
  @Prop cornerRadius: number = 999

  @Prop buttonBackgroundColor: ResourceColor = $r('app.color.fly_button_bg')
  @Prop buttonBorderColor: ResourceColor = $r('app.color.fly_button_border')
  @Prop buttonShadowColor: ResourceColor = $r('app.color.fly_button_shadow')
  @Prop strokeWidth: number = 1
  @Prop shadowRadius: number = 4
  @Prop shadowOffsetY: number = 1

  @Prop buttonEnabled: boolean = true
  @Prop clickScale: number = 0.96
  @Prop buttonMarginLeft: number = 0

  clickAction: () => void = () => {}

  @Builder
  private buildSymbol(symbol: Resource, color: ResourceColor, size: number) {
    SymbolGlyph(symbol)
      .fontSize(size)
      .fontColor([color])
  }

  @Builder
  private ButtonContent() {
    Row({ space: this.contentSpacing }) {
      if (this.leadingSymbol) {
        this.buildSymbol(this.leadingSymbol, this.leadingSymbolColor, this.leadingSymbolSize)
      }
      if (this.text !== '') {
        Text(this.text)
          .fontSize(this.textFontSize)
          .fontWeight(this.textFontWeight)
          .fontColor(this.textColor)
          .maxLines(this.textMaxLines)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
      }
      if (this.trailingSymbol) {
        this.buildSymbol(this.trailingSymbol, this.trailingSymbolColor, this.trailingSymbolSize)
      } else if (this.showChevron) {
        this.buildSymbol($r('sys.symbol.chevron_right'), this.trailingSymbolColor, this.trailingSymbolSize)
      }
    }
    .alignItems(VerticalAlign.Center)
    .opacity(this.buttonEnabled ? 1 : 0.45)
  }

  build() {
    Row() {
      LuminousChip({
        chipUseClickEffect: this.buttonEnabled,
        chipClickEffectScale: this.clickScale,
        horizontalPadding: this.horizontalPadding,
        verticalPadding: this.verticalPadding,
        chipHeight: this.buttonHeight,
        cornerRadius: this.cornerRadius,
        luminousStrokeWidth: this.strokeWidth,
        shadowRadius: this.shadowRadius,
        shadowOffsetY: this.shadowOffsetY,
        luminousSurfaceColor: this.buttonBackgroundColor,
        luminousBorderColor: this.buttonBorderColor,
        luminousShadowColor: this.buttonShadowColor,
        chipMarginLeft: this.buttonMarginLeft
      }) {
        this.ButtonContent()
      }
    }
    .onClick(() => {
      if (this.buttonEnabled && this.clickAction) {
        this.clickAction()
      }
    })
  }
}
