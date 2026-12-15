import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { FlyImmersiveGlassPanel } from '../designsystem/FlyImmersiveGlassPanel'

@Component
export struct DeleteEventConfirmPanel {
  @Prop eventTitle: string = ''
  @Prop todoCount: number = 0
  onCancel: () => void = () => {}
  onConfirm: (deleteTodos: boolean) => void = () => {}

  @State private deleteTodos: boolean = true

  @Builder
  private buildDialogContent() {
    Column({ space: 14 }) {
      Row({ space: 10 }) {
        SymbolGlyph($r('sys.symbol.trash'))
          .fontSize(20)
          .fontColor([$r('app.color.color_error')])
        Text('删除事件')
          .fontSize(18)
          .fontWeight(FontWeight.Bold)
          .fontColor($r('app.color.color_text_primary'))
      }
      .width('100%')

      Text(`确定要删除「${this.eventTitle || '该事件'}」吗？删除后原图、音频及标签关联将同步清理且无法恢复。`)
        .fontSize(14)
        .lineHeight(21)
        .fontColor($r('app.color.color_text_secondary'))
        .width('100%')

      if (this.todoCount > 0) {
        Row({ space: 10 }) {
          Checkbox({ name: 'deleteTodos' })
            .select(this.deleteTodos)
            .selectedColor($r('app.color.color_error'))
            .onChange((val: boolean): void => {
              this.deleteTodos = val
            })
          Text(`同时删除关联的 ${this.todoCount} 条待办`)
            .fontSize(14)
            .fontColor($r('app.color.color_text_primary'))
            .layoutWeight(1)
        }
        .width('100%')
        .padding({ left: 12, right: 12, top: 10, bottom: 10 })
        .borderRadius(12)
        .backgroundColor($r('app.color.bg_subtle'))
        .onClick(() => {
          this.deleteTodos = !this.deleteTodos
        })
      }

      Row({ space: 10 }) {
        Column() {
          FlyGlassActionButton({
            text: '取消',
            buttonType: FlyGlassActionButtonType.Secondary,
            clickAction: () => {
              this.onCancel()
            }
          })
        }
        .layoutWeight(1)

        Column() {
          FlyGlassActionButton({
            text: '确认删除',
            buttonType: FlyGlassActionButtonType.Danger,
            clickAction: () => {
              this.onConfirm(this.todoCount > 0 ? this.deleteTodos : false)
            }
          })
        }
        .layoutWeight(1)
      }
      .width('100%')
      .margin({ top: 4 })
    }
    .width('100%')
  }

  build() {
    FlyImmersiveGlassPanel({
      onBackdropClick: () => {
        this.onCancel()
      },
      panelContent: () => {
        this.buildDialogContent()
      }
    })
  }
}
