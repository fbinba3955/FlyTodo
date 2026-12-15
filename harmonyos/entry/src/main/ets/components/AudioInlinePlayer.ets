import { AudioPlaybackService, AudioPlaybackState } from '../media/AudioPlaybackService'
import { DateTimeUtil } from '../utils/DateTimeUtil'

@ComponentV2
export struct AudioInlinePlayer {
  @Require @Param audioId: string
  @Require @Param title: string
  @Require @Param sourceUrlOrPath: string
  @Param durationSeconds: number = 0
  @Param isLocalFile: boolean = false
  @Param profileId: string = ''
  @Param showDelete: boolean = false
  @Param onDelete: () => void = () => {}

  private readonly playbackState: AudioPlaybackState = AudioPlaybackService.getInstance().state

  private isActive(): boolean {
    return this.playbackState.activeAudioId === this.audioId
  }

  private isPlayingNow(): boolean {
    return this.isActive() && this.playbackState.isPlaying
  }

  private isBufferingNow(): boolean {
    return this.isActive() && this.playbackState.isBuffering
  }

  private getProgressRatio(): number {
    if (!this.isActive() || this.playbackState.durationMs <= 0) {
      return 0
    }
    return Math.min(1, Math.max(0, this.playbackState.positionMs / this.playbackState.durationMs))
  }

  private getTimeLabel(): string {
    if (this.isActive() && this.playbackState.durationMs > 0) {
      return `${DateTimeUtil.formatDuration(this.playbackState.positionMs / 1000)} / ${DateTimeUtil.formatDuration(this.playbackState.durationMs / 1000)}`
    }
    if (this.durationSeconds > 0) {
      return DateTimeUtil.formatDuration(this.durationSeconds)
    }
    return '语音'
  }

  build() {
    Row({ space: 10 }) {
      Button({ type: ButtonType.Circle }) {
        if (this.isBufferingNow()) {
          LoadingProgress()
            .width(16)
            .height(16)
            .color($r('app.color.color_text_on_brand'))
        } else {
          SymbolGlyph(this.isPlayingNow() ? $r('sys.symbol.pause_fill') : $r('sys.symbol.play_fill'))
            .fontSize(14)
            .fontColor([$r('app.color.color_text_on_brand')])
        }
      }
      .width(32)
      .height(32)
      .backgroundColor($r('app.color.color_brand'))
      .onClick(() => {
        void AudioPlaybackService.getInstance().togglePlay(
          this.audioId,
          this.sourceUrlOrPath,
          this.isLocalFile,
          this.profileId
        )
      })

      Column({ space: 4 }) {
        Row() {
          Text(this.title || '语音附件')
            .fontSize(13)
            .fontWeight(FontWeight.Medium)
            .fontColor($r('app.color.color_text_primary'))
            .maxLines(1)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
            .layoutWeight(1)
          Text(this.getTimeLabel())
            .fontSize(11)
            .fontColor($r('app.color.color_text_tertiary'))
            .margin({ left: 8 })
        }
        .width('100%')

        Stack({ alignContent: Alignment.Start }) {
          Row()
            .width('100%')
            .height(4)
            .borderRadius(2)
            .backgroundColor($r('app.color.color_divider'))
          Row()
            .width(`${Math.round(this.getProgressRatio() * 100)}%`)
            .height(4)
            .borderRadius(2)
            .backgroundColor($r('app.color.color_brand'))
        }
        .width('100%')
        .height(4)
      }
      .layoutWeight(1)

      if (this.showDelete) {
        Button({ type: ButtonType.Circle }) {
          SymbolGlyph($r('sys.symbol.trash'))
            .fontSize(15)
            .fontColor([$r('app.color.color_error')])
        }
        .width(34)
        .height(34)
        .backgroundColor(Color.Transparent)
        .onClick(() => {
          this.onDelete()
        })
      }
    }
    .width('100%')
    .padding({ left: 10, right: 12, top: 8, bottom: 8 })
    .backgroundColor($r('app.color.bg_subtle'))
    .borderRadius(12)
    .border({ width: 1, color: $r('app.color.color_divider') })
  }
}
