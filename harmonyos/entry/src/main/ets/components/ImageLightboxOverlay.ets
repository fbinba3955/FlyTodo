import { FlyGlassCloseButton } from '../designsystem/FlyGlassButton'
import { EventImageItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { MediaUrlHelper } from '../network/MediaUrlHelper'

@Component
export struct ImageLightboxOverlay {
  @Prop images: EventImageItem[] = []
  @Prop localPaths: string[] = []
  @Prop initialIndex: number = 0
  onClose: () => void = () => {}

  @StorageLink(AppConstants.TOP_AVOID_HEIGHT) topAvoidHeight: number = 0
  @StorageLink(AppConstants.BOTTOM_AVOID_HEIGHT) bottomAvoidHeight: number = 0

  @State private currentIndex: number = 0
  @State private scaleVal: number = 1
  @State private baseScale: number = 1
  @State private offsetX: number = 0
  @State private offsetY: number = 0

  aboutToAppear(): void {
    this.currentIndex = this.initialIndex
  }

  private getTotalCount(): number {
    return this.images.length > 0 ? this.images.length : this.localPaths.length
  }

  private resetTransform(): void {
    this.scaleVal = 1
    this.baseScale = 1
    this.offsetX = 0
    this.offsetY = 0
  }

  private getCurrentFilename(): string {
    if (this.images.length > this.currentIndex && this.currentIndex >= 0) {
      return this.images[this.currentIndex].original_filename || ''
    }
    return ''
  }

  build() {
    Stack({ alignContent: Alignment.Top }) {
      // Fullscreen black backdrop
      Row()
        .width('100%')
        .height('100%')
        .backgroundColor('#000000')

      Swiper() {
        if (this.images.length > 0) {
          ForEach(this.images, (img: EventImageItem) => {
            Stack({ alignContent: Alignment.Center }) {
              Image(MediaUrlHelper.resolveDisplayUrl(img.original_url))
                .width('100%')
                .height('100%')
                .objectFit(ImageFit.Contain)
                .scale({ x: this.scaleVal, y: this.scaleVal })
                .translate({ x: this.offsetX, y: this.offsetY })
                .gesture(
                  GestureGroup(GestureMode.Parallel,
                    PinchGesture({ fingers: 2 })
                      .onActionStart(() => {
                        this.baseScale = this.scaleVal
                      })
                      .onActionUpdate((event: GestureEvent) => {
                        this.scaleVal = Math.max(1, Math.min(4, this.baseScale * event.scale))
                      })
                      .onActionEnd(() => {
                        if (this.scaleVal < 1.05) {
                          this.resetTransform()
                        }
                      }),
                    TapGesture({ count: 2 })
                      .onAction(() => {
                        this.getUIContext().animateTo({ duration: 200 }, () => {
                          if (this.scaleVal > 1.2) {
                            this.resetTransform()
                          } else {
                            this.scaleVal = 2.2
                          }
                        })
                      })
                  )
                )
            }
            .width('100%')
            .height('100%')
          }, (img: EventImageItem) => img.id)
        } else {
          ForEach(this.localPaths, (path: string, idx: number) => {
            Stack({ alignContent: Alignment.Center }) {
              Image(path.startsWith('file://') ? path : `file://${path}`)
                .width('100%')
                .height('100%')
                .objectFit(ImageFit.Contain)
                .scale({ x: this.scaleVal, y: this.scaleVal })
                .gesture(
                  PinchGesture({ fingers: 2 })
                    .onActionStart(() => {
                      this.baseScale = this.scaleVal
                    })
                    .onActionUpdate((event: GestureEvent) => {
                      this.scaleVal = Math.max(1, Math.min(4, this.baseScale * event.scale))
                    })
                )
            }
            .width('100%')
            .height('100%')
          }, (path: string, idx: number) => `${path}_${idx}`)
        }
      }
      .index(this.currentIndex)
      .indicator(false)
      .loop(false)
      .width('100%')
      .height('100%')
      .onChange((idx: number): void => {
        this.currentIndex = idx
        this.resetTransform()
      })

      // Top bar with counter & close button
      Row() {
        Text(`${this.currentIndex + 1} / ${Math.max(1, this.getTotalCount())}`)
          .fontSize(15)
          .fontWeight(FontWeight.Medium)
          .fontColor('#FFFFFF')
          .padding({ left: 12, right: 12, top: 6, bottom: 6 })
          .borderRadius(999)
          .backgroundColor('rgba(255,255,255,0.16)')

        Blank()

        FlyGlassCloseButton({
          icon: $r('sys.symbol.xmark'),
          forceDarkMode: true,
          buttonWidth: 40,
          buttonHeight: 40,
          buttonRadius: 20,
          clickAction: () => {
            this.onClose()
          }
        })
      }
      .width('100%')
      .padding({
        top: this.topAvoidHeight + 12,
        left: 16,
        right: 16
      })

      if (this.getCurrentFilename().length > 0) {
        Text(this.getCurrentFilename())
          .fontSize(12.5)
          .fontColor('rgba(255,255,255,0.78)')
          .maxLines(1)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
          .position({ x: 16, y: '92%' })
          .width('90%')
      }
    }
    .width('100%')
    .height('100%')
  }
}
