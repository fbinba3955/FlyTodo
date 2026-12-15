import { HdsButtonMaterialLevel, HdsButtonMaterialType, HdsMiniBarButton } from 'hds_button'
import { HapticUtil } from '../utils/HapticUtil'

@Component
export struct QuickCaptureMenuOverlay {
  @Prop bottomOffset: number = 96
  @Prop defaultIsNote: boolean = false
  onNewEvent: () => void = () => {}
  onPickOrShootPhotos: () => void = () => {}
  onRecordAudio: () => void = () => {}
  onDismiss: () => void = () => {}

  @State private revealed: boolean = false

  aboutToAppear(): void {
    setTimeout((): void => {
      this.getUIContext().animateTo({ duration: 220, curve: Curve.EaseOut }, (): void => {
        this.revealed = true
      })
    }, 10)
  }

  @Builder
  private buildSpeedDialRow(
    label: string,
    subLabel: string,
    symbol: Resource,
    tintColor: ResourceColor,
    action: () => void
  ) {
    Row({ space: 10 }) {
      Column({ space: 2 }) {
        Text(label)
          .fontSize(14)
          .fontWeight(600)
          .fontColor($r('app.color.color_text_primary'))
        Text(subLabel)
          .fontSize(11)
          .fontColor($r('app.color.color_text_tertiary'))
      }
      .alignItems(HorizontalAlign.End)
      .padding({ left: 14, right: 14, top: 8, bottom: 8 })
      .borderRadius(16)
      .backgroundBlurStyle(BlurStyle.COMPONENT_THICK)
      .backgroundColor($r('app.color.popup_menu_panel_glass_tint'))
      .border({ width: 1, color: $r('app.color.color_outline') })
      .shadow({ radius: 14, color: $r('app.color.popup_menu_panel_shadow'), offsetX: 0, offsetY: 4 })
      .clickEffect({ scale: 0.96, level: ClickEffectLevel.LIGHT })
      .onClick(() => {
        HapticUtil.click()
        action()
      })

      HdsMiniBarButton({
        barWidth: 48,
        barHeight: 48,
        contentPadding: 4,
        iconResource: symbol,
        iconSize: 22,
        iconColor: [tintColor],
        materialType: HdsButtonMaterialType.IMMERSIVE,
        materialLevel: HdsButtonMaterialLevel.ADAPTIVE,
        fallbackBackgroundColor: $r('app.color.color_bg'),
        fallbackBorderColor: $r('app.color.color_outline'),
        fallbackShadowColor: $r('app.color.popup_menu_panel_shadow'),
        fallbackShadowRadius: 12,
        fallbackShadowOffsetY: 4,
        onButtonClick: () => {
          HapticUtil.click()
          action()
        }
      })
    }
    .alignItems(VerticalAlign.Center)
  }

  build() {
    Stack({ alignContent: Alignment.BottomEnd }) {
      // Soft scrim backdrop
      Row()
        .width('100%')
        .height('100%')
        .backgroundColor($r('app.color.color_scrim'))
        .opacity(this.revealed ? 0.55 : 0)
        .onClick(() => {
          this.onDismiss()
        })

      Column({ space: 10 }) {
        this.buildSpeedDialRow(
          this.defaultIsNote ? '新建笔记' : '新建完整事件',
          this.defaultIsNote ? 'Markdown 长期笔记、图文与 AI 整理' : '支持 Markdown、图文与待办',
          $r('sys.symbol.square_and_pencil'),
          $r('app.color.color_brand'),
          this.onNewEvent
        )
        this.buildSpeedDialRow(
          '拍照 / 上传图片',
          '随手拍或一次多选最多 9 张',
          $r('sys.symbol.camera'),
          $r('app.color.color_success'),
          this.onPickOrShootPhotos
        )
        this.buildSpeedDialRow(
          '录制一段音频',
          '立即开始 M4A 语音快记',
          $r('sys.symbol.mic'),
          $r('app.color.color_warning'),
          this.onRecordAudio
        )
      }
      .alignItems(HorizontalAlign.End)
      .margin({ right: 16, bottom: this.bottomOffset })
      .opacity(this.revealed ? 1 : 0)
      .translate({ x: 0, y: this.revealed ? 0 : 20 })
    }
    .width('100%')
    .height('100%')
  }
}
