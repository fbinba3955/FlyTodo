import type {
  AuthTokenResponse,
  BootstrapRequest,
  EventBookItem,
  LlmProviderOption,
  LoginRequest,
  RegisterRequest,
  SystemInfo,
  UserProfile,
} from '~/types/api'
import { ApiError, TOKEN_STORAGE_KEY } from './useApi'

function readInitialToken(): string | null {
  if (!import.meta.client) return null
  try {
    return window.localStorage.getItem(TOKEN_STORAGE_KEY)
  } catch {
    return null
  }
}

function getWebDeviceName(): string {
  if (!import.meta.client || typeof navigator === 'undefined') return 'Web Browser'
  const ua = navigator.userAgent || ''
  if (ua.includes('Edg/')) return 'Microsoft Edge'
  if (ua.includes('Chrome/')) return 'Google Chrome'
  if (ua.includes('Safari/') && !ua.includes('Chrome/')) return 'Safari'
  if (ua.includes('Firefox/')) return 'Firefox'
  return 'Web Browser'
}

export function useAuth() {
  const { apiFetch } = useApi()
  const router = useRouter()

  const systemInfo = useState<SystemInfo | null>('flytodo:system-info', () => null)
  const user = useState<UserProfile | null>('flytodo:user', () => null)
  const token = useState<string | null>('flytodo:token', () => readInitialToken())
  const books = useState<EventBookItem[]>('flytodo:books', () => [])
  const llmOptions = useState<LlmProviderOption[]>('flytodo:llm-options', () => [])
  const authReady = useState<boolean>('flytodo:auth-ready', () => false)

  const setToken = (nextToken: string | null) => {
    token.value = nextToken
    if (import.meta.client) {
      try {
        if (nextToken) {
          window.localStorage.setItem(TOKEN_STORAGE_KEY, nextToken)
        } else {
          window.localStorage.removeItem(TOKEN_STORAGE_KEY)
        }
      } catch {
        // 忽略隐私模式异常
      }
    }
  }

  const clearState = () => {
    setToken(null)
    user.value = null
    books.value = []
    llmOptions.value = []
    authReady.value = true
  }

  const fetchSystemInfo = async (force = false): Promise<SystemInfo> => {
    if (systemInfo.value && !force) {
      return systemInfo.value
    }
    const info = await apiFetch<SystemInfo>('/api/v1/system/info', {
      skipAuth: true,
      skipAuthRedirect: true,
    })
    systemInfo.value = info
    return info
  }

  const refreshBooks = async (): Promise<EventBookItem[]> => {
    if (!token.value) {
      books.value = []
      return []
    }
    const list = await apiFetch<EventBookItem[]>('/api/v1/books')
    const sorted = [...list].sort((a, b) => {
      if (a.is_default !== b.is_default) return a.is_default ? -1 : 1
      if (a.sort_order !== b.sort_order) return a.sort_order - b.sort_order
      return a.created_at.localeCompare(b.created_at)
    })
    books.value = sorted
    return sorted
  }

  const refreshLlmOptions = async (): Promise<LlmProviderOption[]> => {
    if (!token.value) {
      llmOptions.value = []
      return []
    }
    try {
      const list = await apiFetch<LlmProviderOption[]>('/api/v1/system/llm-options', {
        skipAuthRedirect: true,
      })
      llmOptions.value = list
      return list
    } catch (err) {
      if (err instanceof ApiError && err.status === 404) {
        try {
          const fallback = await apiFetch<LlmProviderOption[]>('/api/v1/llm-providers', {
            skipAuthRedirect: true,
          })
          llmOptions.value = fallback
          return fallback
        } catch {
          llmOptions.value = []
          return []
        }
      }
      return llmOptions.value
    }
  }

  const initAuth = async (force = false): Promise<UserProfile | null> => {
    if (!token.value && import.meta.client) {
      token.value = readInitialToken()
    }
    if (!token.value) {
      user.value = null
      authReady.value = true
      return null
    }
    if (user.value && authReady.value && !force) {
      return user.value
    }

    try {
      const profile = await apiFetch<UserProfile>('/api/v1/auth/me', {
        skipAuthRedirect: true,
      })
      user.value = profile
      authReady.value = true
      await Promise.allSettled([refreshBooks(), refreshLlmOptions()])
      return profile
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        clearState()
        return null
      }
      authReady.value = true
      return user.value
    }
  }

  const applyAuthResponse = async (res: AuthTokenResponse) => {
    setToken(res.token)
    user.value = res.user
    authReady.value = true
    await Promise.allSettled([refreshBooks(), refreshLlmOptions()])
  }

  const login = async (payload: LoginRequest): Promise<AuthTokenResponse> => {
    const res = await apiFetch<AuthTokenResponse>('/api/v1/auth/login', {
      method: 'POST',
      skipAuth: true,
      skipAuthRedirect: true,
      body: {
        device_type: 'web',
        device_name: getWebDeviceName(),
        ...payload,
      },
    })
    await applyAuthResponse(res)
    return res
  }

  const register = async (payload: RegisterRequest): Promise<AuthTokenResponse> => {
    const res = await apiFetch<AuthTokenResponse>('/api/v1/auth/register', {
      method: 'POST',
      skipAuth: true,
      skipAuthRedirect: true,
      body: {
        timezone: Intl.DateTimeFormat().resolvedOptions().timeZone || 'Asia/Shanghai',
        device_type: 'web',
        device_name: getWebDeviceName(),
        ...payload,
      },
    })
    await applyAuthResponse(res)
    return res
  }

  const bootstrap = async (payload: BootstrapRequest): Promise<AuthTokenResponse> => {
    const res = await apiFetch<AuthTokenResponse>('/api/v1/system/bootstrap', {
      method: 'POST',
      skipAuth: true,
      skipAuthRedirect: true,
      body: {
        timezone: Intl.DateTimeFormat().resolvedOptions().timeZone || 'Asia/Shanghai',
        ...payload,
      },
    })
    await applyAuthResponse(res)
    await fetchSystemInfo(true)
    return res
  }

  const logout = async () => {
    if (token.value) {
      try {
        await apiFetch('/api/v1/auth/logout', {
          method: 'POST',
          skipAuthRedirect: true,
        })
      } catch {
        // 登出接口失败仍清理本地凭证
      }
    }
    clearState()
    if (import.meta.client) {
      await router.replace('/login')
    }
  }

  const isAuthenticated = computed(() => Boolean(token.value && user.value))
  const isAdmin = computed(() => user.value?.role === 'admin')
  const defaultBook = computed(
    () => books.value.find((b) => b.is_default) || books.value[0] || null,
  )
  const hasAvailableLlm = computed(
    () => llmOptions.value.length > 0 || Boolean(systemInfo.value?.has_default_llm),
  )

  return {
    systemInfo,
    user,
    token,
    books,
    llmOptions,
    authReady,
    isAuthenticated,
    isAdmin,
    defaultBook,
    hasAvailableLlm,
    fetchSystemInfo,
    initAuth,
    login,
    register,
    bootstrap,
    logout,
    refreshBooks,
    refreshLlmOptions,
  }
}
