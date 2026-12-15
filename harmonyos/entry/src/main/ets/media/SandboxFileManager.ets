import { common } from '@kit.AbilityKit'
import { fileIo } from '@kit.CoreFileKit'
import { DraftAttachment } from '../model/LocalModels'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { Logger } from '../utils/Logger'

export class SandboxFileManager {
  private static filesDir: string = ''
  private static cacheDir: string = ''

  static init(context: common.Context): void {
    SandboxFileManager.filesDir = context.filesDir
    SandboxFileManager.cacheDir = context.cacheDir
    SandboxFileManager.ensureDir(`${SandboxFileManager.filesDir}/drafts`)
    SandboxFileManager.ensureDir(`${SandboxFileManager.cacheDir}/media_cache`)
  }

  static ensureDir(path: string): void {
    try {
      if (!fileIo.accessSync(path)) {
        fileIo.mkdirSync(path, true)
      }
    } catch (err) {
      Logger.warn('SandboxFile', `ensureDir failed (${path}): ${JSON.stringify(err)}`)
    }
  }

  static getDraftDir(draftId: string): string {
    const dir = `${SandboxFileManager.filesDir}/drafts/${draftId}`
    SandboxFileManager.ensureDir(dir)
    return dir
  }

  static guessMimeFromName(fileName: string, fallbackType: string): string {
    const lower = fileName.toLowerCase()
    if (lower.endsWith('.png')) {
      return 'image/png'
    }
    if (lower.endsWith('.webp')) {
      return 'image/webp'
    }
    if (lower.endsWith('.gif')) {
      return 'image/gif'
    }
    if (lower.endsWith('.jpg') || lower.endsWith('.jpeg')) {
      return 'image/jpeg'
    }
    if (lower.endsWith('.m4a')) {
      return 'audio/mp4'
    }
    if (lower.endsWith('.mp3')) {
      return 'audio/mpeg'
    }
    if (lower.endsWith('.wav')) {
      return 'audio/wav'
    }
    if (lower.endsWith('.aac')) {
      return 'audio/aac'
    }
    if (lower.endsWith('.ogg')) {
      return 'audio/ogg'
    }
    if (lower.endsWith('.opus')) {
      return 'audio/opus'
    }
    if (lower.endsWith('.flac')) {
      return 'audio/flac'
    }
    if (lower.endsWith('.amr')) {
      return 'audio/amr'
    }
    return fallbackType === 'audio' ? 'audio/mp4' : 'image/jpeg'
  }

  static extractFileName(uriOrPath: string, defaultExt: string): string {
    const clean = uriOrPath.split('?')[0]
    const slashIdx = clean.lastIndexOf('/')
    let name = slashIdx >= 0 ? clean.substring(slashIdx + 1) : clean
    try {
      name = decodeURIComponent(name)
    } catch (_) {
    }
    if (!name || name.trim().length === 0) {
      return `media_${Date.now()}.${defaultExt}`
    }
    if (name.indexOf('.') < 0) {
      return `${name}.${defaultExt}`
    }
    return name
  }

  /**
   * Copies an external URI (photo picker, camera picker, system share, document picker)
   * immediately into private app sandbox files/drafts/{draftId}/.
   */
  static copyUriToDraftSandbox(
    uri: string,
    draftId: string,
    mediaType: string,
    sortOrder: number,
    explicitName?: string
  ): DraftAttachment | undefined {
    const dir = SandboxFileManager.getDraftDir(draftId)
    const defaultExt = mediaType === 'audio' ? 'm4a' : 'jpg'
    const originalName = explicitName && explicitName.trim().length > 0
      ? explicitName.trim()
      : SandboxFileManager.extractFileName(uri, defaultExt)
    const safeName = originalName.replace(/[^a-zA-Z0-9._\u4e00-\u9fa5-]/g, '_')
    const attId = DateTimeUtil.generateUuid()
    const targetPath = `${dir}/${attId}_${safeName}`

    let srcFile: fileIo.File | undefined = undefined
    try {
      srcFile = fileIo.openSync(uri, fileIo.OpenMode.READ_ONLY)
      fileIo.copyFileSync(srcFile.fd, targetPath)
      const stat = fileIo.statSync(targetPath)
      return {
        id: attId,
        type: mediaType,
        sandboxPath: targetPath,
        fileName: originalName,
        mimeType: SandboxFileManager.guessMimeFromName(originalName, mediaType),
        fileSize: stat.size,
        durationSeconds: 0,
        sortOrder: sortOrder
      }
    } catch (err) {
      Logger.error('SandboxFile', `copyUriToDraftSandbox failed (${uri}): ${JSON.stringify(err)}`)
      return undefined
    } finally {
      if (srcFile) {
        try {
          fileIo.closeSync(srcFile)
        } catch (_) {
        }
      }
    }
  }

  static createAudioRecordingPath(draftId: string): string {
    const dir = SandboxFileManager.getDraftDir(draftId)
    const stamp = Date.now()
    return `${dir}/rec_${stamp}.m4a`
  }

  static deleteFileQuietly(path: string): void {
    try {
      if (path && fileIo.accessSync(path)) {
        fileIo.unlinkSync(path)
      }
    } catch (_) {
    }
  }

  static cleanupDraftDir(draftId: string): void {
    if (!draftId || !SandboxFileManager.filesDir) {
      return
    }
    const dir = `${SandboxFileManager.filesDir}/drafts/${draftId}`
    try {
      if (fileIo.accessSync(dir)) {
        fileIo.rmdirSync(dir)
      }
    } catch (err) {
      Logger.warn('SandboxFile', `cleanupDraftDir failed (${dir}): ${JSON.stringify(err)}`)
    }
  }

  static sweepOrphanDraftDirs(activeDraftIds: Set<string>): void {
    if (!SandboxFileManager.filesDir) {
      return
    }
    const draftsRoot = `${SandboxFileManager.filesDir}/drafts`
    try {
      if (!fileIo.accessSync(draftsRoot)) {
        return
      }
      const names = fileIo.listFileSync(draftsRoot)
      const cutoffSec = Math.floor(Date.now() / 1000) - 24 * 3600
      for (let i = 0; i < names.length; i++) {
        const name = names[i]
        if (activeDraftIds.has(name)) {
          continue
        }
        const full = `${draftsRoot}/${name}`
        try {
          const stat = fileIo.statSync(full)
          if (stat.mtime < cutoffSec) {
            fileIo.rmdirSync(full)
          }
        } catch (_) {
        }
      }
    } catch (err) {
      Logger.warn('SandboxFile', `sweepOrphanDraftDirs failed: ${JSON.stringify(err)}`)
    }
  }

  static getMediaCacheBytes(): number {
    if (!SandboxFileManager.cacheDir) {
      return 0
    }
    const root = `${SandboxFileManager.cacheDir}/media_cache`
    let total = 0
    try {
      if (!fileIo.accessSync(root)) {
        return 0
      }
      const entries = fileIo.listFileSync(root)
      for (let i = 0; i < entries.length; i++) {
        try {
          const st = fileIo.statSync(`${root}/${entries[i]}`)
          total += st.size
        } catch (_) {
        }
      }
    } catch (_) {
    }
    return total
  }

  static clearMediaCacheOnly(): void {
    if (!SandboxFileManager.cacheDir) {
      return
    }
    const root = `${SandboxFileManager.cacheDir}/media_cache`
    try {
      if (fileIo.accessSync(root)) {
        fileIo.rmdirSync(root)
      }
      fileIo.mkdirSync(root, true)
    } catch (err) {
      Logger.warn('SandboxFile', `clearMediaCacheOnly failed: ${JSON.stringify(err)}`)
    }
  }
}
