import { common } from '@kit.AbilityKit'
import { preferences } from '@kit.ArkData'
import { util } from '@kit.ArkTS'
import { asset } from '@kit.AssetStoreKit'
import { Logger } from '../utils/Logger'

const FALLBACK_PREF_NAME: string = 'flytodo_token_vault'

export class AssetTokenStore {
  private static instance: AssetTokenStore | undefined = undefined
  private fallbackPref: preferences.Preferences | undefined = undefined
  private readonly encoder: util.TextEncoder = new util.TextEncoder()
  private readonly decoder: util.TextDecoder = util.TextDecoder.create('utf-8')
  private readonly base64: util.Base64Helper = new util.Base64Helper()

  static getInstance(): AssetTokenStore {
    if (!AssetTokenStore.instance) {
      AssetTokenStore.instance = new AssetTokenStore()
    }
    return AssetTokenStore.instance
  }

  init(context: common.Context): void {
    try {
      this.fallbackPref = preferences.getPreferencesSync(context, { name: FALLBACK_PREF_NAME })
    } catch (err) {
      Logger.warn('AssetTokenStore', `fallback pref init failed: ${JSON.stringify(err)}`)
    }
  }

  private stringToBytes(value: string): Uint8Array {
    return this.encoder.encodeInto(value)
  }

  private bytesToString(bytes: Uint8Array): string {
    return this.decoder.decodeToString(bytes)
  }

  private obfuscate(plain: string): string {
    const raw = this.stringToBytes(plain)
    const out = new Uint8Array(raw.length)
    for (let i = 0; i < raw.length; i++) {
      out[i] = raw[i] ^ ((0x5A + (i * 17)) & 0xFF)
    }
    return this.base64.encodeToStringSync(out)
  }

  private deobfuscate(cipher: string): string {
    try {
      const data = this.base64.decodeSync(cipher)
      const out = new Uint8Array(data.length)
      for (let i = 0; i < data.length; i++) {
        out[i] = data[i] ^ ((0x5A + (i * 17)) & 0xFF)
      }
      return this.bytesToString(out)
    } catch (_) {
      return ''
    }
  }

  async saveToken(aliasKey: string, token: string): Promise<void> {
    if (!aliasKey || !token) {
      return
    }
    let assetSaved = false
    try {
      const query: asset.AssetMap = new Map()
      query.set(asset.Tag.ALIAS, this.stringToBytes(aliasKey))
      const attrs: asset.AssetMap = new Map()
      attrs.set(asset.Tag.ALIAS, this.stringToBytes(aliasKey))
      attrs.set(asset.Tag.SECRET, this.stringToBytes(token))
      attrs.set(asset.Tag.ACCESSIBILITY, asset.Accessibility.DEVICE_FIRST_UNLOCKED)
      attrs.set(asset.Tag.CONFLICT_RESOLUTION, asset.ConflictResolution.OVERWRITE)
      await asset.add(attrs)
      assetSaved = true
    } catch (err) {
      Logger.warn('AssetTokenStore', `asset.add failed, using safe fallback: ${JSON.stringify(err)}`)
      try {
        const query: asset.AssetMap = new Map()
        query.set(asset.Tag.ALIAS, this.stringToBytes(aliasKey))
        const updateAttrs: asset.AssetMap = new Map()
        updateAttrs.set(asset.Tag.SECRET, this.stringToBytes(token))
        await asset.update(query, updateAttrs)
        assetSaved = true
      } catch (_) {
        assetSaved = false
      }
    }

    if (!assetSaved && this.fallbackPref) {
      try {
        this.fallbackPref.putSync(aliasKey, this.obfuscate(token))
        this.fallbackPref.flushSync()
      } catch (err) {
        Logger.error('AssetTokenStore', `fallback saveToken failed: ${JSON.stringify(err)}`)
      }
    } else if (assetSaved && this.fallbackPref) {
      try {
        this.fallbackPref.deleteSync(aliasKey)
        this.fallbackPref.flushSync()
      } catch (_) {
      }
    }
  }

  async loadToken(aliasKey: string): Promise<string> {
    if (!aliasKey) {
      return ''
    }
    try {
      const query: asset.AssetMap = new Map()
      query.set(asset.Tag.ALIAS, this.stringToBytes(aliasKey))
      query.set(asset.Tag.RETURN_TYPE, asset.ReturnType.ALL)
      const list = await asset.query(query)
      if (list && list.length > 0) {
        const secret = list[0].get(asset.Tag.SECRET) as Uint8Array | undefined
        if (secret && secret.length > 0) {
          return this.bytesToString(secret)
        }
      }
    } catch (err) {
      Logger.debug('AssetTokenStore', `asset.query miss or unavailable: ${JSON.stringify(err)}`)
    }

    if (this.fallbackPref) {
      try {
        const saved = this.fallbackPref.getSync(aliasKey, '') as string
        if (saved.length > 0) {
          return this.deobfuscate(saved)
        }
      } catch (_) {
      }
    }
    return ''
  }

  async removeToken(aliasKey: string): Promise<void> {
    if (!aliasKey) {
      return
    }
    try {
      const query: asset.AssetMap = new Map()
      query.set(asset.Tag.ALIAS, this.stringToBytes(aliasKey))
      await asset.remove(query)
    } catch (_) {
    }
    if (this.fallbackPref) {
      try {
        this.fallbackPref.deleteSync(aliasKey)
        this.fallbackPref.flushSync()
      } catch (_) {
      }
    }
  }
}
