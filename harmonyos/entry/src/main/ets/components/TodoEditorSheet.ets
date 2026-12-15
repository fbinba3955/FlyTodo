import { FlyGlassActionButton, FlyGlassActionButtonType } from '../designsystem/FlyGlassButton'
import { ThemePreferenceStore } from '../designsystem/ThemePreferenceStore'
import { TodoItem, TodoUpdateRequest } from '../model/ApiModels'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { HapticUtil } from '../utils/HapticUtil'

@Component
export struct TodoEditorSheet {
  @Prop editingTodo?: TodoItem = undefined
  @Prop defaultBookId: string = ''
  @Prop defaultEventId: string = ''
  onSaved: (todo: TodoItem) => void = () => {}
  onDeleted: (todoId: string) => void = () => {}
  onClose: () => void = () => {}

  @State private title: string = ''
  @State private description: string = ''
  @State private priority: string = 'medium'
  @State private dueAtIso: string = ''
  @State private remindAtIso: string = ''
  @State private autoRemind: boolean = true
  @State private remindLeadMin: number = 15
  @State private showCustomDate: boolean = false
  @State private selectedDate: Date = new Date()
  @State private saving: boolean = false
  @State private errorMsg: string = ''

  aboutToAppear(): void {
    this.remindLeadMin = ThemePreferenceStore.getInstance().getReminderLeadMinutes()
    if (this.editingTodo) {
      this.title = this.editingTodo.title
      this.description = this.editingTodo.description || ''
      this.priority = this.editingTodo.priority || 'medium'
      this.dueAtIso = this.editingTodo.due_at || ''
      this.remindAtIso = this.editingTodo.remind_at || ''
      this.autoRemind = this.remindAtIso.length > 0
      if (this.dueAtIso) {
        const ms = DateTimeUtil.parseIsoToMs(this.dueAtIso)
        if (ms > 0) {
          this.selectedDate = new Date(ms)
        }
      }
    }
  }

  private applyDueIso(iso: string): void {
    this.dueAtIso = iso
    if (iso && this.autoRemind) {
      this.remindAtIso = DateTimeUtil.subtractMinutesIso(iso, this.remindLeadMin)
    } else if (!iso) {
      this.remindAtIso = ''
    }
  }

  private async submit(): Promise<void> {
    const cleanedTitle = this.title.trim()
    if (!cleanedTitle) {
      this.errorMsg = '请输入待办标题'
      return
    }
    this.saving = true
    this.errorMsg = ''
    try {
      const api = FlyTodoApiClient.getInstance()
      let saved: TodoItem
      const finalRemind = this.dueAtIso && this.autoRemind
        ? (this.remindAtIso || DateTimeUtil.subtractMinutesIso(this.dueAtIso, this.remindLeadMin))
        : ''

      if (this.editingTodo) {
        const req: TodoUpdateRequest = {
          title: cleanedTitle,
          description: this.description.trim(),
          priority: this.priority
        }
        if (this.dueAtIso) {
          req.due_at = this.dueAtIso
        } else {
          req.clear_due_at = true
        }
        if (finalRemind) {
          req.remind_at = finalRemind
        } else {
          req.clear_remind_at = true
        }
        saved = await api.updateTodo(this.editingTodo.id, req)
      } else {
        saved = await api.createTodo({
          book_id: this.defaultBookId || undefined,
          event_id: this.defaultEventId || undefined,
          title: cleanedTitle,
          description: this.description.trim(),
          priority: this.priority,
          due_at: this.dueAtIso || null,
          remind_at: finalRemind || null
        })
      }
      HapticUtil.click()
      this.onSaved(saved)
    } catch (err) {
      this.errorMsg = (err as Error).message || '保存待办失败'
    } finally {
      this.saving = false
    }
  }

  private async removeTodo(): Promise<void> {
    if (!this.editingTodo) {
      return
    }
    this.saving = true
    try {
      await FlyTodoApiClient.getInstance().deleteTodo(this.editingTodo.id)
      HapticUtil.click()
      this.onDeleted(this.editingTodo.id)
    } catch (err) {
      this.errorMsg = (err as Error).message || '删除待办失败'
    } finally {
      this.saving = false
    }
  }

  @Builder
  private buildPriorityChip(val: string, label: string, dotColor: ResourceColor) {
    Row({ space: 6 }) {
      Circle({ width: 8, height: 8 }).fill(dotColor)
      Text(label)
        .fontSize(13)
        .fontWeight(this.priority === val ? FontWeight.Bold : FontWeight.Medium)
        .fontColor(this.priority === val ? $r('app.color.color_on_brand_container') : $r('app.color.color_text_secondary'))
    }
    .padding({ left: 12, right: 12, top: 8, bottom: 8 })
    .borderRadius(999)
    .backgroundColor(this.priority === val ? $r('app.color.color_brand_container') : $r('app.color.color_bg'))
    .border({
      width: 1,
      color: this.priority === val ? $r('app.color.color_brand') : $r('app.color.color_divider')
    })
    .onClick(() => {
      this.priority = val
    })
  }

  @Builder
  private buildQuickDateChip(label: string, onClickAction: () => void) {
    Text(label)
      .fontSize(12.5)
      .fontColor($r('app.color.color_text_primary'))
      .padding({ left: 10, right: 10, top: 6, bottom: 6 })
      .borderRadius(999)
      .backgroundColor($r('app.color.color_bg'))
      .border({ width: 1, color: $r('app.color.color_divider') })
      .onClick(() => {
        onClickAction()
      })
  }

  build() {
    Scroll() {
      Column({ space: 14 }) {
        Row() {
          Text(this.editingTodo ? '编辑待办' : '新建待办')
            .fontSize(18)
            .fontWeight(FontWeight.Bold)
            .fontColor($r('app.color.color_text_primary'))
            .layoutWeight(1)
          Button({ type: ButtonType.Circle }) {
            SymbolGlyph($r('sys.symbol.xmark'))
              .fontSize(16)
              .fontColor([$r('app.color.color_text_secondary')])
          }
          .width(36)
          .height(36)
          .backgroundColor($r('app.color.bg_subtle'))
          .onClick(() => {
            this.onClose()
          })
        }
        .width('100%')

        TextInput({ placeholder: '待办标题', text: this.title })
          .height(44)
          .borderRadius(12)
          .backgroundColor($r('app.color.color_bg'))
          .fontColor($r('app.color.color_text_primary'))
          .placeholderColor($r('app.color.color_text_tertiary'))
          .maxLength(255)
          .onChange((v: string): void => {
            this.title = v
          })

        TextArea({ placeholder: '补充描述（可选）', text: this.description })
          .height(76)
          .borderRadius(12)
          .backgroundColor($r('app.color.color_bg'))
          .fontColor($r('app.color.color_text_primary'))
          .placeholderColor($r('app.color.color_text_tertiary'))
          .onChange((v: string): void => {
            this.description = v
          })

        // Priority
        Column({ space: 8 }) {
          Text('优先级')
            .fontSize(13)
            .fontWeight(FontWeight.Medium)
            .fontColor($r('app.color.color_text_secondary'))
            .width('100%')
          Row({ space: 8 }) {
            this.buildPriorityChip('high', '高', $r('app.color.color_error'))
            this.buildPriorityChip('medium', '中', $r('app.color.color_warning'))
            this.buildPriorityChip('low', '低', $r('app.color.color_text_tertiary'))
          }
          .width('100%')
        }
        .width('100%')

        // Due & Remind time
        Column({ space: 10 }) {
          Row() {
            Text('截止与提醒时间')
              .fontSize(13)
              .fontWeight(FontWeight.Medium)
              .fontColor($r('app.color.color_text_secondary'))
              .layoutWeight(1)
            if (this.dueAtIso) {
              Text('清除时间')
                .fontSize(12.5)
                .fontColor($r('app.color.color_error'))
                .onClick(() => {
                  this.applyDueIso('')
                  this.showCustomDate = false
                })
            }
          }
          .width('100%')

          Row({ space: 8 }) {
            this.buildQuickDateChip('今天 18:00', (): void => {
              this.applyDueIso(DateTimeUtil.todayAt(18, 0))
            })
            this.buildQuickDateChip('明天 09:00', (): void => {
              this.applyDueIso(DateTimeUtil.tomorrowAt(9, 0))
            })
            this.buildQuickDateChip('自定义', (): void => {
              this.showCustomDate = !this.showCustomDate
            })
          }
          .width('100%')

          if (this.dueAtIso) {
            Text(`截止：${DateTimeUtil.formatDueLabel(this.dueAtIso)}`)
              .fontSize(13)
              .fontWeight(FontWeight.Medium)
              .fontColor($r('app.color.color_brand'))
              .width('100%')
          }

          if (this.showCustomDate) {
            DatePicker({
              start: new Date(2024, 0, 1),
              end: new Date(2035, 11, 31),
              selected: this.selectedDate
            })
              .height(140)
              .onDateChange((d: Date): void => {
                const merged = new Date(
                  d.getFullYear(),
                  d.getMonth(),
                  d.getDate(),
                  this.selectedDate.getHours(),
                  this.selectedDate.getMinutes()
                )
                this.selectedDate = merged
                this.applyDueIso(merged.toISOString())
              })

            TimePicker({ selected: this.selectedDate })
              .useMilitaryTime(true)
              .height(120)
              .onChange((val: TimePickerResult): void => {
                const merged = new Date(
                  this.selectedDate.getFullYear(),
                  this.selectedDate.getMonth(),
                  this.selectedDate.getDate(),
                  val.hour,
                  val.minute
                )
                this.selectedDate = merged
                this.applyDueIso(merged.toISOString())
              })
          }

          if (this.dueAtIso) {
            Row() {
              Column({ space: 2 }) {
                Text('开启系统到期提醒')
                  .fontSize(14)
                  .fontWeight(FontWeight.Medium)
                  .fontColor($r('app.color.color_text_primary'))
                Text(this.autoRemind
                  ? `提前 ${this.remindLeadMin} 分钟推送鸿蒙代理提醒`
                  : '仅记录截止时间，不弹提醒')
                  .fontSize(12)
                  .fontColor($r('app.color.color_text_tertiary'))
              }
              .alignItems(HorizontalAlign.Start)
              .layoutWeight(1)

              Toggle({ type: ToggleType.Switch, isOn: this.autoRemind })
                .selectedColor($r('app.color.color_brand'))
                .onChange((on: boolean): void => {
                  this.autoRemind = on
                  this.applyDueIso(this.dueAtIso)
                })
            }
            .width('100%')
            .padding({ top: 4 })
          }
        }
        .width('100%')
        .padding(12)
        .borderRadius(14)
        .backgroundColor($r('app.color.bg_subtle'))

        if (this.errorMsg.length > 0) {
          Text(this.errorMsg)
            .fontSize(12.5)
            .fontColor($r('app.color.color_error'))
            .width('100%')
        }

        FlyGlassActionButton({
          text: this.saving ? '保存中…' : '保存待办',
          buttonType: FlyGlassActionButtonType.Primary,
          buttonEnabled: !this.saving && this.title.trim().length > 0,
          clickAction: () => {
            void this.submit()
          }
        })

        if (this.editingTodo) {
          Button('删除待办')
            .width('100%')
            .height(42)
            .fontSize(14)
            .fontColor($r('app.color.color_error'))
            .backgroundColor($r('app.color.color_error_container'))
            .borderRadius(14)
            .onClick(() => {
              void this.removeTodo()
            })
        }
      }
      .width('100%')
      .padding({ left: 16, right: 16, top: 14, bottom: 28 })
    }
    .width('100%')
    .height('100%')
    .align(Alignment.TopStart)
    .scrollBar(BarState.Off)
    .backgroundColor($r('app.color.color_page_bg'))
  }
}
