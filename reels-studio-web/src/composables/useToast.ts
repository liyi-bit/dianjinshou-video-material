import { ref } from 'vue'

export type ToastType = 'success' | 'error' | 'info' | 'warning'

export interface ToastItem {
  id: number
  type: ToastType
  title: string
  description?: string
  duration?: number
}

const toasts = ref<ToastItem[]>([])
let nextId = 1

function show(type: ToastType, title: string, description?: string, duration = 4000) {
  const id = nextId++
  toasts.value.push({ id, type, title, description, duration })
  if (duration > 0) {
    setTimeout(() => dismiss(id), duration)
  }
  return id
}

function dismiss(id: number) {
  const idx = toasts.value.findIndex((t) => t.id === id)
  if (idx !== -1) toasts.value.splice(idx, 1)
}

export function useToast() {
  return {
    toasts,
    dismiss,
    success: (title: string, description?: string) => show('success', title, description),
    error: (title: string, description?: string) => show('error', title, description, 5000),
    info: (title: string, description?: string) => show('info', title, description),
    warning: (title: string, description?: string) => show('warning', title, description),
  }
}
