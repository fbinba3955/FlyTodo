import {
  HdsButtonMaterialLevel,
  HdsButtonMaterialType,
  HdsMiniBarButton
} from 'hds_button'

@Component
export struct FlyHdsButton {
  @Builder
  defaultButtonContent() {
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
    .justifyContent(FlexAlign.Center)
    .alignItems(VerticalAlign.Center)
  }

  @BuilderParam buttonContent: () => void = this.defaultButtonContent

  @Prop text: string | Resource = ''
  @Prop textColor: ResourceColor = $r('app.color.color_text_primary')
  @Prop textFontSize: number = 13
  @Prop textFontWeight: number = 500
  @Prop textMaxLines: number = 1
  @Prop resourceTextWidth: number = 48

  @Prop leadingSymbol: Resource | undefined = undefined
  @Prop leadingSymbolColor: ResourceColor = $r('app.color.color_icon_secondary')
  @Prop leadingSymbolSize: number = 14

  @Prop trailingSymbol: Resource | undefined = undefined
  @Prop trailingSymbolColor: ResourceColor = $r('app.color.color_icon_secondary')
  @Prop trailingSymbolSize: number = 14
  @Prop showChevron: boolean = false

  @Prop contentSpacing: number = 4
  @Prop horizontalPadding: number = 10
  @Prop verticalPadding: number = 6
  @Prop cornerRadius: number = 16

  @Prop buttonBackgroundColor: ResourceColor = $r('app.color.fly_button_bg')
  @Prop buttonBorderColor: ResourceColor = $r('app.color.fly_button_border')
  @Prop buttonShadowColor: ResourceColor = $r('app.color.fly_button_shadow')
  @Prop strokeWidth: number = 1
  @Prop shadowRadius: number = 4
  @Prop shadowOffsetY: number = 1

  @Prop buttonEnabled: boolean = true
  @Prop buttonMarginLeft: number = 0

  @Prop buttonWidth: number = 0
  @Prop buttonHeight: number = 0
  @Prop minButtonWidth: number = 0
  @Prop minButtonHeight: number = 0
  @Prop hdsContentPadding: number = 6
  @Prop hdsMaskColor: ResourceColor = Color.Transparent
  @Prop hdsBarBottomMargin: number = 0
  @Prop hdsMaterialType: number = HdsButtonMaterialType.IMMERSIVE
  @Prop hdsMaterialLevel: number = HdsButtonMaterialLevel.ADAPTIVE

  clickAction: () => void = () => {}

  private hasText(): boolean {
    return this.text !== ''
  }

  private hasLeadingSymbol(): boolean {
    return this.leadingSymbol !== undefined
  }

  private hasTrailingAction(): boolean {
    return this.trailingSymbol !== undefined || this.showChevron
  }

  private getVisibleItemCount(): number {
    let count = 0
    if (this.hasLeadingSymbol()) {
      count += 1
    }
    if (this.hasText()) {
      count += 1
    }
    if (this.hasTrailingAction()) {
      count += 1
    }
    return count
  }

  private getTextWidth(): number {
    if (!this.hasText()) {
      return 0
    }
    if (typeof this.text === 'string') {
      return Math.ceil(this.text.length * this.textFontSize * 1.08)
    }
    return this.resourceTextWidth
  }

  private getContentWidth(): number {
    let width = this.horizontalPadding * 2 + this.getTextWidth()
    if (this.hasLeadingSymbol()) {
      width += this.leadingSymbolSize
    }
    if (this.hasTrailingAction()) {
      width += this.trailingSymbolSize
    }
    const gapCount = Math.max(this.getVisibleItemCount() - 1, 0)
    return Math.ceil(width + gapCount * this.contentSpacing)
  }

  private getContentHeight(): number {
    let height = this.hasText() ? this.textFontSize : 0
    if (this.hasLeadingSymbol()) {
      height = Math.max(height, this.leadingSymbolSize)
    }
    if (this.hasTrailingAction()) {
      height = Math.max(height, this.trailingSymbolSize)
    }
    return height
  }

  private getBarWidth(): number {
    if (this.buttonWidth > 0) {
      return this.buttonWidth
    }
    return Math.max(this.getContentWidth(), this.minButtonWidth)
  }

  private getBarHeight(): number {
    if (this.buttonHeight > 0) {
      return this.buttonHeight
    }
    return Math.max(this.getContentHeight() + this.verticalPadding * 2, this.minButtonHeight)
  }

  @Builder
  private buildSymbol(symbol: Resource, color: ResourceColor, size: number) {
    SymbolGlyph(symbol)
      .fontSize(size)
      .fontColor([color])
  }

  @Builder
  private HdsButtonContent() {
    Stack({ alignContent: Alignment.Center }) {
      this.buttonContent()
    }
    .width('100%')
    .height('100%')
    .opacity(this.buttonEnabled ? 1 : 0.45)
  }

  build() {
    Row() {
      HdsMiniBarButton({
        barWidth: this.getBarWidth(),
        barHeight: this.getBarHeight(),
        contentPadding: this.hdsContentPadding,
        materialType: this.hdsMaterialType,
        materialLevel: this.hdsMaterialLevel,
        maskColor: this.hdsMaskColor,
        barBottomMargin: this.hdsBarBottomMargin,
        fallbackBackgroundColor: this.buttonBackgroundColor,
        fallbackBorderColor: this.buttonBorderColor,
        fallbackShadowColor: this.buttonShadowColor,
        fallbackStrokeWidth: this.strokeWidth,
        fallbackCornerRadius: this.cornerRadius,
        fallbackShadowRadius: this.shadowRadius,
        fallbackShadowOffsetY: this.shadowOffsetY,
        onButtonClick: () => {
          if (this.buttonEnabled && this.clickAction) {
            this.clickAction()
          }
        }
      }) {
        this.HdsButtonContent()
      }
    }
    .margin({ left: this.buttonMarginLeft })
  }
}
