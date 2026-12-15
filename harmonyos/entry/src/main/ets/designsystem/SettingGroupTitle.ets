export class SettingGroupTitleParams {
  title: string | Resource = ''
  subtitle: string | Resource = ''
  topPadding: number = 16
  bottomPadding: number = 8
}

@Component
export struct SettingGroupTitle {
  @Prop params: SettingGroupTitleParams = new SettingGroupTitleParams()

  build() {
    ListItem() {
      Column({ space: 4 }) {
        Text(this.params.title)
          .fontSize(15)
          .fontWeight(FontWeight.Bold)
          .fontColor($r('app.color.color_text_primary'))
          .textAlign(TextAlign.Start)
          .width('100%')
        if (this.params.subtitle) {
          Text(this.params.subtitle)
            .fontSize(12)
            .fontColor($r('app.color.color_text_secondary'))
            .width('100%')
            .maxLines(2)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
            .textAlign(TextAlign.Start)
        }
      }
      .layoutWeight(1)
      .alignItems(HorizontalAlign.Start)
      .padding({
        top: this.params.topPadding,
        bottom: this.params.bottomPadding,
        left: 4,
        right: 4
      })
    }
  }
}
