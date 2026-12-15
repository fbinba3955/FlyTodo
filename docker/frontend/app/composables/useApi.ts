export const TOKEN_STORAGE_KEY = 'flytodo_token'

export class ApiError extends Error {
  status: number
  detail: unknown

  constructor(message: string, status: number, detail?: unknown) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.detail = detail
  }
}

export type QueryValue = string | number | boolean | null | undefined | Array<string | number | boolean>

export interface ApiRequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  body?: unknown
  query?: Record<string, QueryValue>
  headers?: Record<string, string>
  skipAuth?: boolean
  skipAuthRedirect?: boolean
  signal?: AbortSignal
}

function getStoredToken(): string | null {
  const tokenState = useState<string | null>('flytodo:token', () => null)
  if (tokenState.value) return tokenState.value
  if (import.meta.client) {
    try {
      const saved = window.localStorage.getItem(TOKEN_STORAGE_KEY)
      if (saved) {
        tokenState.value = saved
        return saved
      }
    } catch {
      return null
    }
  }
  return null
}

function clearAuthSession() {
  const tokenState = useState<string | null>('flytodo:token', () => null)
  const userState = useState<unknown>('flytodo:user', () => null)
  tokenState.value = null
  userState.value = null
  if (import.meta.client) {
    try {
      window.localStorage.removeItem(TOKEN_STORAGE_KEY)
    } catch {
      // 忽略存储异常
    }
  }
}

export function extractApiErrorMessage(payload: unknown, status: number): string {
  if (payload && typeof payload === 'object') {
    const record = payload as Record<string, unknown>
    const detail = record.detail ?? record.message

    if (typeof detail === 'string' && detail.trim()) {
      return detail.trim()
    }

    if (Array.isArray(detail) && detail.length > 0) {
      const messages = detail
        .map((item) => {
          if (typeof item === 'string') return item
          if (item && typeof item === 'object') {
            const errObj = item as Record<string, unknown>
            const loc = Array.isArray(errObj.loc) ? errObj.loc.filter((x) => x !== 'body').join('.') : ''
            const msg = typeof errObj.msg === 'string' ? errObj.msg : ''
            if (loc && msg) return `${loc}: ${msg}`
            return msg
          }
          return ''
        })
        .filter(Boolean)
      if (messages.length > 0) {
        return messages.join('；')
      }
    }

    if (detail && typeof detail === 'object') {
      const nestedMsg = (detail as Record<string, unknown>).message
      if (typeof nestedMsg === 'string' && nestedMsg.trim()) {
        return nestedMsg.trim()
      }
    }
  }

  if (typeof payload === 'string' && payload.trim()) {
    return payload.trim()
  }

  switch (status) {
    case 400:
      return '请求参数有误，请检查后重试'
    case 401:
      return '登录已过期，请重新登录'
    case 403:
      return '没有权限执行该操作'
    case 404:
      return '请求的资源不存在'
    case 409:
      return '数据冲突，请刷新后重试'
    case 413:
      return '上传文件超出大小限制'
    case 422:
      return '提交的数据格式不符合要求'
    case 429:
      return '请求过于频繁，请稍后再试'
    case 502:
    case 503:
    case 504:
      return '后端服务暂不可用，请稍后重试'
    default:
      return status >= 500 ? '服务器内部错误，请稍后重试' : `请求失败 (${status})`
  }
}

export function useApi() {
  const config = useRuntimeConfig()
  const router = useRouter()

  const getApiBase = () => {
    const raw = String(config.public.apiBase || '').trim()
    return raw.endsWith('/') ? raw.slice(0, -1) : raw
  }

  const buildApiUrl = (path: string, query?: Record<string, QueryValue>): string => {
    const base = getApiBase()
    const normalizedPath = path.startsWith('/') ? path : `/${path}`
    const full = `${base}${normalizedPath}`

    if (!query) return full

    const params = new URLSearchParams()
    for (const [key, val] of Object.entries(query)) {
      if (val === undefined || val === null || val === '') continue
      if (Array.isArray(val)) {
        for (const entry of val) {
          if (entry !== undefined && entry !== null && String(entry) !== '') {
            params.append(key, String(entry))
          }
        }
      } else {
        params.append(key, String(val))
      }
    }

    const qs = params.toString()
    return qs ? `${full}${full.includes('?') ? '&' : '?'}${qs}` : full
  }

  const resolveAssetUrl = (url: string | null | undefined): string => {
    if (!url) return ''
    if (/^https?:\/\//i.test(url) || url.startsWith('data:') || url.startsWith('blob:')) {
      return url
    }
    const base = getApiBase()
    const normalized = url.startsWith('/') ? url : `/${url}`
    return `${base}${normalized}`
  }

  const request = async <T>(
    path: string,
    options: ApiRequestOptions = {},
    isMultipart = false,
  ): Promise<T> => {
    const url = buildApiUrl(path, options.query)
    const headers: Record<string, string> = {
      Accept: 'application/json',
      ...(options.headers || {}),
    }

    if (!options.skipAuth) {
      const token = getStoredToken()
      if (token) {
        headers.Authorization = `Bearer ${token}`
      }
    }

    let body: BodyInit | undefined
    if (options.body !== undefined && options.body !== null) {
      if (isMultipart && options.body instanceof FormData) {
        body = options.body
      } else if (typeof options.body === 'string' || options.body instanceof Blob || options.body instanceof URLSearchParams) {
        body = options.body
      } else {
        headers['Content-Type'] = 'application/json'
        body = JSON.stringify(options.body)
      }
    }

    let response: Response
    try {
      response = await fetch(url, {
        method: options.method || (body !== undefined ? 'POST' : 'GET'),
        headers,
        body,
        signal: options.signal,
      })
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') {
        throw err
      }
      throw new ApiError('无法连接到服务器，请检查网络连接', 0, err)
    }

    const contentType = response.headers.get('content-type') || ''
    let payload: unknown = null
    if (response.status !== 204) {
      if (contentType.includes('application/json')) {
        try {
          payload = await response.json()
        } catch {
          payload = null
        }
      } else {
        try {
          payload = await response.text()
        } catch {
          payload = null
        }
      }
    }

    if (!response.ok) {
      if (response.status === 401 && !options.skipAuth) {
        clearAuthSession()
        if (!options.skipAuthRedirect && import.meta.client) {
          const currentPath = router.currentRoute.value.path
          if (currentPath !== '/login' && currentPath !== '/setup') {
            router.replace('/login')
          }
        }
      }
      const message = extractApiErrorMessage(payload, response.status)
      throw new ApiError(message, response.status, payload)
    }

    return payload as T
  }

  const apiFetch = <T>(path: string, options: ApiRequestOptions = {}): Promise<T> => {
    return request<T>(path, options, false)
  }

  const apiUpload = <T>(
    path: string,
    formData: FormData,
    options: Omit<ApiRequestOptions, 'body'> = {},
  ): Promise<T> => {
    return request<T>(
      path,
      {
        ...options,
        method: options.method || 'POST',
        body: formData,
      },
      true,
    )
  }

  return {
    apiFetch,
    apiUpload,
    buildApiUrl,
    resolveAssetUrl,
  }
}
