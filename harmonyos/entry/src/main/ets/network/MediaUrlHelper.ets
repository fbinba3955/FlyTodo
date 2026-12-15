import { common } from '@kit.AbilityKit'
import { fileIo } from '@kit.CoreFileKit'
import { rcp } from '@kit.RemoteCommunicationKit'
import { Logger } from '../utils/Logger'
import { ServerUrlNormalizer } from '../utils/ServerUrlNormalizer'
import { FlyTodoApiClient } from './FlyTodoApiClient'

/**
 * Protected media URL resolver & local disk cache helper:
 * 1. Normalizes cache keys by stripping ?exp=...&sig=... -> {profileId}:{kind}:{targetId}:{variant}
 * 2. Pre-checks exp parameter (<120s left -> switches to Bearer / ?token= fallback)
 * 3. On 401/403 during download, strips exp/sig and retries once with Authorization: Bearer
 */
export class MediaUrlHelper {
  private static cacheRoot: string = ''
  private static downloadSession: rcp.Session | undefined = undefined

  static init(context: common.Context): void {
    MediaUrlHelper.cacheRoot = `${context.cacheDir}/media_cache`
    try {
      if (!fileIo.accessSync(MediaUrlHelper.cacheRoot)) {
        fileIo.mkdirSync(MediaUrlHelper.cacheRoot, true)
      }
    } catch (_) {
    }
  }

  static resolveDisplayUrl(rawPathOrUrl?: string | null): string {
    if (!rawPathOrUrl || rawPathOrUrl.trim().length === 0) {
      return ''
    }
    const client = FlyTodoApiClient.getInstance()
    const full = ServerUrlNormalizer.resolveFullUrl(client.getBaseUrl(), rawPathOrUrl)
    const expSec = MediaUrlHelper.extractExpParam(full)
    const nowSec = Math.floor(Date.now() / 1000)
    if (expSec > 0 && expSec - nowSec < 120 && client.getToken().length > 0) {
      const stripped = MediaUrlHelper.stripQuery(full)
      return `${stripped}?token=${encodeURIComponent(client.getToken())}`
    }
    return full
  }

  static resolveBookCoverUrl(
    coverThumbUrl?: string | null,
    coverUrl?: string | null,
    updatedAt?: string | null
  ): string {
    const raw = (coverThumbUrl && coverThumbUrl.trim().length > 0) ? coverThumbUrl : coverUrl
    const resolved = MediaUrlHelper.resolveDisplayUrl(raw)
    if (!resolved) {
      return ''
    }
    const ver = (updatedAt || '').trim()
    if (!ver) {
      return resolved
    }
    const sep = resolved.indexOf('?') >= 0 ? '&' : '?'
    return `${resolved}${sep}v=${encodeURIComponent(ver)}`
  }

  static stripQuery(url: string): string {
    const qIdx = url.indexOf('?')
    return qIdx >= 0 ? url.substring(0, qIdx) : url
  }

  static extractExpParam(url: string): number {
    const qIdx = url.indexOf('?')
    if (qIdx < 0) {
      return 0
    }
    const qs = url.substring(qIdx + 1)
    const parts = qs.split('&')
    for (let i = 0; i < parts.length; i++) {
      const kv = parts[i].split('=')
      if (kv.length === 2 && kv[0] === 'exp') {
        const val = Number(kv[1])
        return Number.isFinite(val) ? val : 0
      }
    }
    return 0
  }

  static buildNormalizedCacheKey(profileId: string, rawPathOrUrl: string): string {
    const stripped = MediaUrlHelper.stripQuery(rawPathOrUrl)
    const marker = '/api/v1/images/'
    const idx = stripped.indexOf(marker)
    const tail = idx >= 0 ? stripped.substring(idx + marker.length) : stripped
    const safeTail = tail.replace(/[^a-zA-Z0-9._-]/g, '_')
    return `${profileId || 'default'}_${safeTail}`
  }

  static async downloadToLocalCache(
    profileId: string,
    rawPathOrUrl: string,
    ext: string = 'bin'
  ): Promise<string> {
    if (!MediaUrlHelper.cacheRoot) {
      return ''
    }
    const key = MediaUrlHelper.buildNormalizedCacheKey(profileId, rawPathOrUrl)
    const targetPath = `${MediaUrlHelper.cacheRoot}/${key}.${ext}`
    try {
      if (fileIo.accessSync(targetPath)) {
        const st = fileIo.statSync(targetPath)
        if (st.size > 0) {
          return targetPath
        }
      }
    } catch (_) {
    }

    const client = FlyTodoApiClient.getInstance()
    const full = ServerUrlNormalizer.resolveFullUrl(client.getBaseUrl(), rawPathOrUrl)
    const expSec = MediaUrlHelper.extractExpParam(full)
    const nowSec = Math.floor(Date.now() / 1000)
    const useBearerFirst = expSec > 0 && expSec - nowSec < 120

    if (!MediaUrlHelper.downloadSession) {
      MediaUrlHelper.downloadSession = rcp.createSession({
        requestConfiguration: {
          transfer: { timeout: { connectMs: 15000, transferMs: 60000 } }
        }
      })
    }

    const attempt = async (url: string, withBearer: boolean): Promise<number> => {
      const headers: rcp.RequestHeaders = {}
      if (withBearer && client.getToken().length > 0) {
        headers['Authorization'] = `Bearer ${client.getToken()}`
      }
      const req = new rcp.Request(url, 'GET', headers)
      const resp = await MediaUrlHelper.downloadSession!.fetch(req)
      if (resp.statusCode >= 200 && resp.statusCode < 300 && resp.body) {
        const fd = fileIo.openSync(targetPath, fileIo.OpenMode.CREATE | fileIo.OpenMode.TRUNC | fileIo.OpenMode.WRITE_ONLY)
        try {
          fileIo.writeSync(fd.fd, resp.body)
        } finally {
          fileIo.closeSync(fd)
        }
      }
      return resp.statusCode
    }

    try {
      if (useBearerFirst) {
        const code = await attempt(MediaUrlHelper.stripQuery(full), true)
        return code >= 200 && code < 300 ? targetPath : ''
      }
      const firstCode = await attempt(full, false)
      if (firstCode >= 200 && firstCode < 300) {
        return targetPath
      }
      if (firstCode === 401 || firstCode === 403) {
        const retryCode = await attempt(MediaUrlHelper.stripQuery(full), true)
        return retryCode >= 200 && retryCode < 300 ? targetPath : ''
      }
    } catch (err) {
      Logger.warn('MediaUrlHelper', `downloadToLocalCache failed: ${JSON.stringify(err)}`)
    }
    return ''
  }
}
