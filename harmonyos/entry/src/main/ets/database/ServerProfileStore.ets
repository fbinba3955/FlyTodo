import { common } from '@kit.AbilityKit'
import { preferences } from '@kit.ArkData'
import { SystemInfoResponse, UserProfile } from '../model/ApiModels'
import { ServerProfile } from '../model/LocalModels'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { Logger } from '../utils/Logger'
import { AssetTokenStore } from './AssetTokenStore'

const PROFILES_PREF_NAME: string = 'flytodo_server_profiles'
const PROFILES_LIST_KEY: string = 'profiles_json_v1'

export class ServerProfileStore {
  private static instance: ServerProfileStore | undefined = undefined
  private pref: preferences.Preferences | undefined = undefined
  private profiles: ServerProfile[] = []

  static getInstance(): ServerProfileStore {
    if (!ServerProfileStore.instance) {
      ServerProfileStore.instance = new ServerProfileStore()
    }
    return ServerProfileStore.instance
  }

  init(context: common.Context): void {
    try {
      this.pref = preferences.getPreferencesSync(context, { name: PROFILES_PREF_NAME })
      const raw = this.pref.getSync(PROFILES_LIST_KEY, '[]') as string
      const parsed = JSON.parse(raw) as ServerProfile[]
      if (Array.isArray(parsed)) {
        this.profiles = parsed
      } else {
        this.profiles = []
      }
    } catch (err) {
      Logger.error('ServerProfileStore', `init failed: ${JSON.stringify(err)}`)
      this.profiles = []
    }
  }

  private persist(): void {
    if (!this.pref) {
      return
    }
    try {
      this.pref.putSync(PROFILES_LIST_KEY, JSON.stringify(this.profiles))
      this.pref.flushSync()
    } catch (err) {
      Logger.error('ServerProfileStore', `persist failed: ${JSON.stringify(err)}`)
    }
  }

  getAllProfiles(): ServerProfile[] {
    return this.profiles.slice()
  }

  getActiveProfile(): ServerProfile | undefined {
    for (let i = 0; i < this.profiles.length; i++) {
      if (this.profiles[i].isActive) {
        return this.profiles[i]
      }
    }
    return this.profiles.length > 0 ? this.profiles[0] : undefined
  }

  getProfileById(profileId: string): ServerProfile | undefined {
    for (let i = 0; i < this.profiles.length; i++) {
      if (this.profiles[i].profileId === profileId) {
        return this.profiles[i]
      }
    }
    return undefined
  }

  upsertServerConnection(
    baseUrl: string,
    alias: string,
    allowInsecureHttp: boolean,
    info: SystemInfoResponse
  ): ServerProfile {
    const now = Date.now()
    let existingIndex = -1
    for (let i = 0; i < this.profiles.length; i++) {
      if (this.profiles[i].baseUrl === baseUrl && this.profiles[i].userId.length === 0) {
        existingIndex = i
        break
      }
    }

    for (let i = 0; i < this.profiles.length; i++) {
      this.profiles[i].isActive = false
    }

    if (existingIndex >= 0) {
      const target = this.profiles[existingIndex]
      target.alias = alias || target.alias
      target.allowInsecureHttp = allowInsecureHttp
      target.serverCapabilitiesJson = JSON.stringify(info)
      target.isActive = true
      target.updatedAt = now
      this.persist()
      return target
    }

    const profileId = DateTimeUtil.generateUuid()
    const created: ServerProfile = {
      profileId: profileId,
      alias: alias || baseUrl,
      baseUrl: baseUrl,
      allowInsecureHttp: allowInsecureHttp,
      userId: '',
      username: '',
      displayName: '',
      role: 'member',
      timezone: 'Asia/Shanghai',
      defaultBookId: '',
      lastActiveBookId: '',
      tokenRefKey: `flytodo_tok_${profileId}`,
      serverCapabilitiesJson: JSON.stringify(info),
      isActive: true,
      updatedAt: now
    }
    this.profiles.unshift(created)
    this.persist()
    return created
  }

  async saveAuthSession(
    profileId: string,
    token: string,
    user: UserProfile,
    info?: SystemInfoResponse
  ): Promise<ServerProfile | undefined> {
    const profile = this.getProfileById(profileId)
    if (!profile) {
      return undefined
    }
    profile.userId = user.id
    profile.username = user.username
    profile.displayName = user.display_name
    profile.role = user.role
    profile.timezone = user.timezone || 'Asia/Shanghai'
    profile.defaultBookId = user.default_book_id
    if (!profile.lastActiveBookId) {
      profile.lastActiveBookId = user.default_book_id
    }
    if (info) {
      profile.serverCapabilitiesJson = JSON.stringify(info)
    }
    profile.updatedAt = Date.now()

    await AssetTokenStore.getInstance().saveToken(profile.tokenRefKey, token)
    this.setActiveProfile(profile.profileId)
    return profile
  }

  updateUserInfo(profileId: string, user: UserProfile): void {
    const profile = this.getProfileById(profileId)
    if (!profile) {
      return
    }
    profile.displayName = user.display_name
    profile.timezone = user.timezone
    profile.defaultBookId = user.default_book_id
    profile.role = user.role
    profile.updatedAt = Date.now()
    this.persist()
  }

  updateCapabilities(profileId: string, info: SystemInfoResponse): void {
    const profile = this.getProfileById(profileId)
    if (!profile) {
      return
    }
    profile.serverCapabilitiesJson = JSON.stringify(info)
    profile.updatedAt = Date.now()
    this.persist()
  }

  updateLastActiveBook(profileId: string, bookId: string): void {
    const profile = this.getProfileById(profileId)
    if (!profile || !bookId) {
      return
    }
    if (profile.lastActiveBookId === bookId) {
      return
    }
    profile.lastActiveBookId = bookId
    profile.updatedAt = Date.now()
    this.persist()
  }

  setActiveProfile(profileId: string): ServerProfile | undefined {
    let found: ServerProfile | undefined = undefined
    for (let i = 0; i < this.profiles.length; i++) {
      const isMatch = this.profiles[i].profileId === profileId
      this.profiles[i].isActive = isMatch
      if (isMatch) {
        found = this.profiles[i]
      }
    }
    this.persist()
    return found
  }

  async clearProfileToken(profileId: string): Promise<void> {
    const profile = this.getProfileById(profileId)
    if (!profile) {
      return
    }
    await AssetTokenStore.getInstance().removeToken(profile.tokenRefKey)
  }

  async removeProfile(profileId: string): Promise<void> {
    const profile = this.getProfileById(profileId)
    if (profile) {
      await AssetTokenStore.getInstance().removeToken(profile.tokenRefKey)
    }
    const next: ServerProfile[] = []
    for (let i = 0; i < this.profiles.length; i++) {
      if (this.profiles[i].profileId !== profileId) {
        next.push(this.profiles[i])
      }
    }
    this.profiles = next
    if (this.profiles.length > 0 && !this.getActiveProfile()) {
      this.profiles[0].isActive = true
    }
    this.persist()
  }

  parseCapabilities(profile?: ServerProfile): SystemInfoResponse | undefined {
    if (!profile || !profile.serverCapabilitiesJson) {
      return undefined
    }
    try {
      return JSON.parse(profile.serverCapabilitiesJson) as SystemInfoResponse
    } catch (_) {
      return undefined
    }
  }
}
