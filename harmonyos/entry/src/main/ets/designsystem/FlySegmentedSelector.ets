import { CapsuleSegmentButtonV2, ColorMetrics, LengthMetrics, SegmentButtonV2Items } from '@kit.ArkUI'
import { Logger } from '../utils/Logger'

export class FlySegmentedSelectorParams {
  items: SegmentButtonV2Items = new SegmentButtonV2Items([])
  selectedIndex: number = 0
  width: Length = 164
  enabled: boolean = true
  onSelect: (index: number) => void = (_index: number): void => {}
}

@ComponentV2
export struct FlySegmentedSelector {
  @Require @Param params: FlySegmentedSelectorParams
  @Local private animatedSelectedIndex: number = 0

  aboutToAppear(): void {
    this.animatedSelectedIndex = this.params.selectedIndex
  }

  @Monitor('params')
  private syncSelectedIndex(): void {
    this.animateSelection(this.params.selectedIndex)
  }

  private animateSelection(index: number): void {
    if (this.animatedSelectedIndex === index) {
      return
    }
    this.getUIContext().animateTo({ duration: 220, curve: Curve.EaseInOut }, (): void => {
      this.animatedSelectedIndex = index
    })
  }

  private selectItem(index: number): void {
    if (index === this.animatedSelectedIndex) {
      return
    }
    Logger.debug('FlySegmentedSelector', `switch index ${this.animatedSelectedIndex} -> ${index}`)
    this.animateSelection(index)
    this.params.onSelect(index)
  }

  build() {
    CapsuleSegmentButtonV2({
      items: this.params.items,
      selectedIndex: this.animatedSelectedIndex,
      $selectedIndex: (index: number): void => this.selectItem(index),
      itemFontColor: ColorMetrics.resourceColor($r('app.color.media_store_segment_text')),
      itemSelectedFontColor: ColorMetrics.resourceColor($r('app.color.media_store_segment_selected_text')),
      itemFontSize: LengthMetrics.fp(13),
      itemSelectedFontSize: LengthMetrics.fp(13),
      itemFontWeight: FontWeight.Medium,
      itemSelectedFontWeight: FontWeight.Bold,
      buttonBackgroundColor: ColorMetrics.resourceColor($r('app.color.media_store_segment_bg')),
      itemSelectedBackgroundColor: ColorMetrics.resourceColor($r('app.color.media_store_segment_selected_bg')),
      itemPadding: {
        top: LengthMetrics.vp(6),
        bottom: LengthMetrics.vp(6),
        start: LengthMetrics.vp(10),
        end: LengthMetrics.vp(10)
      },
      buttonPadding: LengthMetrics.vp(2),
      buttonMinHeight: LengthMetrics.vp(0),
      itemMinHeight: LengthMetrics.vp(0),
      buttonBorderRadius: LengthMetrics.vp(18),
      itemBorderRadius: LengthMetrics.vp(16)
    })
      .width(this.params.width)
      .enabled(this.params.enabled)
  }
}
