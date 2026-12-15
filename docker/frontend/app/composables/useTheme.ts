export type ThemeMode = 'light' | 'dark' | 'system'
export type ResolvedTheme = 'light' | 'dark'

const STORAGE_KEY = 'flytodo_theme'

let mediaQueryBound = false

function resolveSystemTheme(): ResolvedTheme {
  if (!import.meta.client || typeof window === 'undefined' || !window.matchMedia) {
    return 'light'
  }
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
}

export function useTheme() {
  const mode = useState<ThemeMode>('flytodo:theme-mode', () => 'system')
  const resolvedTheme = useState<ResolvedTheme>('flytodo:theme-resolved', () => 'light')

  const applyResolved = (nextMode: ThemeMode) => {
    const resolved: ResolvedTheme =
      nextMode === 'system' ? resolveSystemTheme() : nextMode
    resolvedTheme.value = resolved
    if (import.meta.client && typeof document !== 'undefined') {
      document.documentElement.setAttribute('data-theme', resolved)
    }
  }

  const setTheme = (nextMode: ThemeMode) => {
    mode.value = nextMode
    if (import.meta.client) {
      try {
        window.localStorage.setItem(STORAGE_KEY, nextMode)
      } catch {
        // 忽略隐私模式等存储异常
      }
    }
    applyResolved(nextMode)
  }

  const toggleTheme = () => {
    const next: ThemeMode = resolvedTheme.value === 'dark' ? 'light' : 'dark'
    setTheme(next)
  }

  const initTheme = () => {
    if (!import.meta.client) return

    let saved: string | null = null
    try {
      saved = window.localStorage.getItem(STORAGE_KEY)
    } catch {
      saved = null
    }

    if (saved === 'light' || saved === 'dark' || saved === 'system') {
      mode.value = saved
    } else {
      mode.value = 'system'
    }

    applyResolved(mode.value)

    if (!mediaQueryBound && typeof window !== 'undefined' && window.matchMedia) {
      mediaQueryBound = true
      const mql = window.matchMedia('(prefers-color-scheme: dark)')
      const onChange = () => {
        if (mode.value === 'system') {
          applyResolved('system')
        }
      }
      if (typeof mql.addEventListener === 'function') {
        mql.addEventListener('change', onChange)
      } else if (typeof mql.addListener === 'function') {
        mql.addListener(onChange)
      }
    }
  }

  return {
    mode,
    resolvedTheme,
    initTheme,
    setTheme,
    toggleTheme,
  }
}
