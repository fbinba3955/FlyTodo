import { abilityAccessCtrl, common, Permissions } from '@kit.AbilityKit'
import { fileIo } from '@kit.CoreFileKit'
import { media } from '@kit.MediaKit'
import { DraftAttachment } from '../model/LocalModels'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { Logger } from '../utils/Logger'
import { SandboxFileManager } from './SandboxFileManager'

export interface RecorderProgressCallback {
  onTick: (durationSeconds: number, amplitude: number) => void
}

export class M4aAudioRecorder {
  private recorder: media.AVRecorder | undefined = undefined
  private outputFile: fileIo.File | undefined = undefined
  private outputPath: string = ''
  private startedAtMs: number = 0
  private tickTimer: number = -1
  private recording: boolean = false

  isRecording(): boolean {
    return this.recording
  }

  async ensureMicPermission(context: common.UIAbilityContext): Promise<boolean> {
    try {
      const atManager = abilityAccessCtrl.createAtManager()
      const perms: Permissions[] = ['ohos.permission.MICROPHONE']
      const result = await atManager.requestPermissionsFromUser(context, perms)
      if (result.authResults && result.authResults.length > 0) {
        return result.authResults[0] === 0
      }
    } catch (err) {
      Logger.warn('M4aRecorder', `request mic permission failed: ${JSON.stringify(err)}`)
    }
    return false
  }

  async start(draftId: string, callbacks: RecorderProgressCallback): Promise<boolean> {
    if (this.recording) {
      return true
    }
    try {
      this.outputPath = SandboxFileManager.createAudioRecordingPath(draftId)
      this.outputFile = fileIo.openSync(
        this.outputPath,
        fileIo.OpenMode.READ_WRITE | fileIo.OpenMode.CREATE | fileIo.OpenMode.TRUNC
      )
      const avRecorder = await media.createAVRecorder()
      this.recorder = avRecorder

      const profile: media.AVRecorderProfile = {
        audioBitrate: 64000,
        audioChannels: 1,
        audioCodec: media.CodecMimeType.AUDIO_AAC,
        audioSampleRate: 44100,
        fileFormat: media.ContainerFormatType.CFT_MPEG_4A
      }
      const config: media.AVRecorderConfig = {
        audioSourceType: media.AudioSourceType.AUDIO_SOURCE_TYPE_MIC,
        profile: profile,
        url: `fd://${this.outputFile.fd}`
      }
      await avRecorder.prepare(config)
      await avRecorder.start()
      this.recording = true
      this.startedAtMs = Date.now()

      this.tickTimer = setInterval((): void => {
        if (!this.recording || !this.recorder) {
          return
        }
        const elapsed = Math.floor((Date.now() - this.startedAtMs) / 1000)
        this.recorder.getAudioCapturerMaxAmplitude().then((amp: number): void => {
          const normalized = Math.min(1, Math.max(0.08, amp / 20000))
          callbacks.onTick(elapsed, normalized)
        }).catch((): void => {
          callbacks.onTick(elapsed, 0.25)
        })
      }, 250)
      return true
    } catch (err) {
      Logger.error('M4aRecorder', `start failed: ${JSON.stringify(err)}`)
      await this.cancel()
      return false
    }
  }

  async stop(sortOrder: number): Promise<DraftAttachment | undefined> {
    if (!this.recording) {
      return undefined
    }
    const durationSec = Math.max(1, Math.round((Date.now() - this.startedAtMs) / 1000))
    this.clearTimer()
    this.recording = false

    try {
      if (this.recorder) {
        await this.recorder.stop()
        await this.recorder.release()
      }
    } catch (err) {
      Logger.warn('M4aRecorder', `stop error: ${JSON.stringify(err)}`)
    } finally {
      this.recorder = undefined
      if (this.outputFile) {
        try {
          fileIo.closeSync(this.outputFile)
        } catch (_) {
        }
        this.outputFile = undefined
      }
    }

    try {
      const stat = fileIo.statSync(this.outputPath)
      if (stat.size <= 0) {
        return undefined
      }
      const d = new Date()
      const stamp = `${DateTimeUtil.pad2(d.getMonth() + 1)}${DateTimeUtil.pad2(d.getDate())}_${DateTimeUtil.pad2(d.getHours())}${DateTimeUtil.pad2(d.getMinutes())}${DateTimeUtil.pad2(d.getSeconds())}`
      return {
        id: DateTimeUtil.generateUuid(),
        type: 'audio',
        sandboxPath: this.outputPath,
        fileName: `录音_${stamp}.m4a`,
        mimeType: 'audio/mp4',
        fileSize: stat.size,
        durationSeconds: durationSec,
        sortOrder: sortOrder
      }
    } catch (err) {
      Logger.error('M4aRecorder', `stat recorded file failed: ${JSON.stringify(err)}`)
      return undefined
    }
  }

  async cancel(): Promise<void> {
    this.clearTimer()
    this.recording = false
    try {
      if (this.recorder) {
        await this.recorder.stop().catch((): void => {})
        await this.recorder.release().catch((): void => {})
      }
    } catch (_) {
    }
    this.recorder = undefined
    if (this.outputFile) {
      try {
        fileIo.closeSync(this.outputFile)
      } catch (_) {
      }
      this.outputFile = undefined
    }
    if (this.outputPath) {
      SandboxFileManager.deleteFileQuietly(this.outputPath)
      this.outputPath = ''
    }
  }

  private clearTimer(): void {
    if (this.tickTimer >= 0) {
      clearInterval(this.tickTimer)
      this.tickTimer = -1
    }
  }
}
