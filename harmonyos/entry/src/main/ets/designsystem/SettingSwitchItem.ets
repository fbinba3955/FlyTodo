export class SettingSwitchItemParams {
  title: string | Resource = ''
  subtitle: string = ''
  isOn: boolean = false
  verticalPadding: number = 14
  minimumHeight: number = 52
  onChange: (value: boolean) => void = (_value: boolean) => {}
}

@Component
export struct SettingSwitchItem {
  @Prop params: SettingSwitchItemParams = new SettingSwitchItemParams()

  @Builder
  private switchControl() {
    Toggle({ type: ToggleType.Switch, isOn: this.params.isOn })
      .selectedColor($r('app.color.color_brand'))
      .clickEffect({ scale: 0.95, level: ClickEffectLevel.LIGHT })
      .onChange((value: boolean): void => {
        this.params.onChange(value)
      })
  }

  build() {
    ListItem() {
      Row({ space: 12 }) {
        Column({ space: 4 }) {
          Text(this.params.title)
            .fontSize(15)
            .fontWeight(FontWeight.Medium)
            .fontColor($r('app.color.color_text_primary'))
            .width('100%')
            .maxLines(1)
            .textAlign(TextAlign.Start)

          if (this.params.subtitle.length > 0) {
            Text(this.params.subtitle)
              .fontSize(12)
              .fontColor($r('app.color.color_text_secondary'))
              .width('100%')
              .maxLines(3)
              .textOverflow({ overflow: TextOverflow.Ellipsis })
              .textAlign(TextAlign.Start)
          }
        }
        .layoutWeight(1)
        .alignItems(HorizontalAlign.Start)

        this.switchControl()
      }
      .width('100%')
      .alignItems(VerticalAlign.Center)
      .constraintSize({ minHeight: this.params.minimumHeight })
      .padding({
        top: this.params.verticalPadding,
        bottom: this.params.verticalPadding,
        left: 16,
        right: 16
      })
    }
  }
}
