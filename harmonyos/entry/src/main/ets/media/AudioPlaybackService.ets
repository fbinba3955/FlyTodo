import { audio } from '@kit.AudioKit'
import { fileIo } from '@kit.CoreFileKit'
import { media } from '@kit.MediaKit'
import { MediaUrlHelper } from '../network/MediaUrlHelper'
import { Logger } from '../utils/Logger'

@ObservedV2
export class AudioPlaybackState {
  @Trace activeAudioId: string = ''
  @Trace isPlaying: boolean = false
  @Trace isBuffering: boolean = false
  @Trace positionMs: number = 0
  @Trace durationMs: number = 0
  @Trace error: string = ''
}

export class AudioPlaybackService {
  private static instance: AudioPlaybackService | undefined = undefined
  readonly state: AudioPlaybackState = new AudioPlaybackState()
  private player: media.AVPlayer | undefined = undefined
  private openedFd: fileIo.File | undefined = undefined
  private pendingStart: boolean = false

  static getInstance(): AudioPlaybackService {
    if (!AudioPlaybackService.instance) {
      AudioPlaybackService.instance = new AudioPlaybackService()
    }
    return AudioPlaybackService.instance
  }

  private async ensurePlayer(): Promise<media.AVPlayer> {
    if (this.player) {
      return this.player
    }
    const p = await media.createAVPlayer()
    p.on('stateChange', (state: string): void => {
      if (state === 'initialized') {
        p.prepare().catch((err: Object): void => {
          Logger.warn('AudioPlayer', `prepare failed: ${JSON.stringify(err)}`)
        })
      } else if (state === 'prepared') {
        this.state.isBuffering = false
        this.state.durationMs = p.duration > 0 ? p.duration : this.state.durationMs
        if (this.pendingStart) {
          this.pendingStart = false
          p.play().catch((): void => {})
        }
      } else if (state === 'playing') {
        this.state.isPlaying = true
        this.state.isBuffering = false
      } else if (state === 'paused') {
        this.state.isPlaying = false
      } else if (state === 'completed' || state === 'stopped') {
        this.state.isPlaying = false
        this.state.positionMs = 0
      } else if (state === 'error') {
        this.state.isPlaying = false
        this.state.isBuffering = false
      }
    })
    p.on('timeUpdate', (timeMs: number): void => {
      this.state.positionMs = timeMs
    })
    p.on('durationUpdate', (durMs: number): void => {
      if (durMs > 0) {
        this.state.durationMs = durMs
      }
    })
    p.on('error', (err: Object): void => {
      Logger.warn('AudioPlayer', `AVPlayer error: ${JSON.stringify(err)}`)
      this.state.isPlaying = false
      this.state.isBuffering = false
      this.state.error = '音频播放失败'
    })
    p.on('audioInterrupt', (info: audio.InterruptEvent): void => {
      if (info.forceType === audio.InterruptForceType.INTERRUPT_FORCE) {
        if (info.hintType === audio.InterruptHint.INTERRUPT_HINT_PAUSE ||
          info.hintType === audio.InterruptHint.INTERRUPT_HINT_STOP) {
          this.pause()
        }
      }
    })
    this.player = p
    return p
  }

  private closeOpenedFd(): void {
    if (this.openedFd) {
      try {
        fileIo.closeSync(this.openedFd)
      } catch (_) {
      }
      this.openedFd = undefined
    }
  }

  async togglePlay(
    audioId: string,
    sourceUrlOrPath: string,
    isLocalFile: boolean,
    profileId: string
  ): Promise<void> {
    if (this.state.activeAudioId === audioId && this.player) {
      if (this.state.isPlaying) {
        this.pause()
        return
      }
      if (this.player.state === 'paused' || this.player.state === 'prepared' || this.player.state === 'completed') {
        try {
          await this.player.play()
          return
        } catch (_) {
        }
      }
    }

    await this.stop()
    this.state.activeAudioId = audioId
    this.state.isBuffering = true
    this.state.positionMs = 0
    this.state.durationMs = 0
    this.state.error = ''
    this.pendingStart = true

    try {
      const p = await this.ensurePlayer()
      await p.reset()
      this.closeOpenedFd()

      let localPath = isLocalFile ? sourceUrlOrPath : ''
      if (!isLocalFile) {
        const cached = await MediaUrlHelper.downloadToLocalCache(profileId, sourceUrlOrPath, 'm4a')
        if (cached) {
          localPath = cached
        }
      }

      if (localPath) {
        const file = fileIo.openSync(localPath, fileIo.OpenMode.READ_ONLY)
        this.openedFd = file
        const stat = fileIo.statSync(localPath)
        p.fdSrc = { fd: file.fd, offset: 0, length: stat.size }
      } else {
        p.url = MediaUrlHelper.resolveDisplayUrl(sourceUrlOrPath)
      }
    } catch (err) {
      Logger.error('AudioPlayer', `togglePlay failed: ${JSON.stringify(err)}`)
      this.state.isBuffering = false
      this.state.isPlaying = false
      this.state.error = '无法加载音频'
    }
  }

  pause(): void {
    if (!this.player) {
      return
    }
    try {
      if (this.player.state === 'playing') {
        void this.player.pause()
      }
    } catch (_) {
    }
    this.state.isPlaying = false
  }

  async stop(): Promise<void> {
    this.pendingStart = false
    if (this.player) {
      try {
        if (this.player.state === 'playing' || this.player.state === 'paused' ||
          this.player.state === 'prepared' || this.player.state === 'completed') {
          await this.player.stop()
        }
        await this.player.reset()
      } catch (_) {
      }
    }
    this.closeOpenedFd()
    this.state.activeAudioId = ''
    this.state.isPlaying = false
    this.state.isBuffering = false
    this.state.positionMs = 0
    this.state.durationMs = 0
    this.state.error = ''
  }

  seekTo(ms: number): void {
    if (!this.player) {
      return
    }
    try {
      if (this.player.state === 'playing' || this.player.state === 'paused' || this.player.state === 'prepared') {
        this.player.seek(Math.max(0, ms))
      }
    } catch (_) {
    }
  }
}
