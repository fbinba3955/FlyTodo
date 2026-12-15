/**
 * 复用自 Flymby 鸿蒙版的光感胶囊容器（LuminousChip）：
 * 浅色亮面浮起、深色微亮描边 + 柔和阴影，与页面底拉开层次。
 */
@Component
export struct LuminousChip {
  @Builder
  defaultLuminousContent() {
  }

  @BuilderParam luminousContent: () => void = this.defaultLuminousContent

  @Prop horizontalPadding: number = 12
  @Prop verticalPadding: number = 6
  @Prop cornerRadius: number = 999
  @Prop luminousStrokeWidth: number = 1
  @Prop shadowRadius: number = 8
  @Prop shadowOffsetY: number = 2
  @Prop luminousSurfaceColor: ResourceColor = $r('app.color.luminous_chip_bg')
  @Prop luminousBorderColor: ResourceColor = $r('app.color.luminous_chip_border')
  @Prop luminousShadowColor: ResourceColor = $r('app.color.luminous_chip_shadow')
  @Prop chipHeight: number = 0

  @Prop chipMarginLeft: number = 0
  @Prop chipUseClickEffect: boolean = true
  @Prop chipClickEffectScale: number = 0.96
  @Prop chipClickEffectLevel: ClickEffectLevel = ClickEffectLevel.LIGHT

  build() {
    Row() {
      this.luminousContent()
    }
    .height(this.chipHeight > 0 ? this.chipHeight : undefined)
    .padding({
      left: this.horizontalPadding,
      right: this.horizontalPadding,
      top: this.chipHeight > 0 ? 0 : this.verticalPadding,
      bottom: this.chipHeight > 0 ? 0 : this.verticalPadding
    })
    .alignItems(VerticalAlign.Center)
    .justifyContent(FlexAlign.Center)
    .backgroundColor(this.luminousSurfaceColor)
    .border({
      width: this.luminousStrokeWidth,
      color: this.luminousBorderColor
    })
    .borderRadius(this.cornerRadius)
    .shadow({
      radius: this.shadowRadius,
      color: this.luminousShadowColor,
      offsetX: 0,
      offsetY: this.shadowOffsetY
    })
    .margin({ left: this.chipMarginLeft })
    .clickEffect(this.chipUseClickEffect ? {
      scale: this.chipClickEffectScale,
      level: this.chipClickEffectLevel
    } : null)
  }
}
