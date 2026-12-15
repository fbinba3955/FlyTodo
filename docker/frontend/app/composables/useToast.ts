export type ToastType = 'success' | 'error' | 'info'

export interface ToastItem {
  id: number
  type: ToastType
  message: string
}

let toastSeed = 1

export function useToast() {
  const toasts = useState<ToastItem[]>('flytodo:toasts', () => [])

  const dismiss = (id: number) => {
    toasts.value = toasts.value.filter((item) => item.id !== id)
  }

  const push = (type: ToastType, message: string, duration = 3200) => {
    const text = message.trim()
    if (!text) return -1

    const id = toastSeed++
    toasts.value = [...toasts.value.slice(-4), { id, type, message: text }]

    if (import.meta.client && duration > 0) {
      window.setTimeout(() => {
        dismiss(id)
      }, duration)
    }
    return id
  }

  return {
    toasts,
    dismiss,
    success: (message: string, duration = 2800) => push('success', message, duration),
    error: (message: string, duration = 4200) => push('error', message, duration),
    info: (message: string, duration = 3200) => push('info', message, duration),
  }
}
