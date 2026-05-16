<script setup lang="ts">
import { CheckCircle, XCircle, Info, AlertTriangle, X } from 'lucide-vue-next'
import { useToast } from '@/composables/useToast'

const { toasts, dismiss } = useToast()

const icons = {
  success: CheckCircle,
  error: XCircle,
  info: Info,
  warning: AlertTriangle,
}
</script>

<template>
  <Teleport to="body">
    <div class="toast-viewport" aria-live="polite" aria-atomic="false">
      <TransitionGroup name="toast">
        <div
          v-for="t in toasts"
          :key="t.id"
          class="toast"
          :class="`toast--${t.type}`"
          role="alert"
        >
          <component :is="icons[t.type]" :size="16" :stroke-width="2" class="toast-icon" />
          <div class="toast-body">
            <p class="toast-title">{{ t.title }}</p>
            <p v-if="t.description" class="toast-desc">{{ t.description }}</p>
          </div>
          <button class="toast-close" @click="dismiss(t.id)">
            <X :size="14" :stroke-width="2" />
          </button>
        </div>
      </TransitionGroup>
    </div>
  </Teleport>
</template>

<style scoped>
.toast-viewport {
  position: fixed;
  bottom: 24px;
  right: 24px;
  z-index: 9999;
  display: flex;
  flex-direction: column;
  gap: 10px;
  width: 340px;
  pointer-events: none;
}

.toast {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px 14px;
  border-radius: var(--r-lg);
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  box-shadow: 0 8px 24px rgba(26, 22, 17, 0.14), 0 2px 6px rgba(26, 22, 17, 0.08);
  pointer-events: auto;
}

.toast--success { border-left: 3px solid var(--c-success); }
.toast--error   { border-left: 3px solid var(--c-danger); }
.toast--warning { border-left: 3px solid var(--c-warning); }
.toast--info    { border-left: 3px solid var(--c-info); }

.toast-icon {
  flex-shrink: 0;
  margin-top: 1px;
}
.toast--success .toast-icon { color: var(--c-success); }
.toast--error   .toast-icon { color: var(--c-danger); }
.toast--warning .toast-icon { color: var(--c-warning); }
.toast--info    .toast-icon { color: var(--c-info); }

.toast-body {
  flex: 1;
  min-width: 0;
}
.toast-title {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
  margin: 0;
  line-height: 1.4;
}
.toast-desc {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  margin: 3px 0 0;
  line-height: 1.45;
}

.toast-close {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  border: none;
  background: transparent;
  color: var(--c-text-3);
  border-radius: var(--r-sm);
  cursor: pointer;
  padding: 0;
  transition: all var(--dur-fast);
}
.toast-close:hover {
  background: var(--c-surface-2);
  color: var(--c-text);
}

/* 进入/离开动画 */
.toast-enter-active { transition: all 0.22s var(--ease-default); }
.toast-leave-active { transition: all 0.18s var(--ease-default); }
.toast-enter-from  { opacity: 0; transform: translateX(20px); }
.toast-leave-to    { opacity: 0; transform: translateX(20px); }
</style>
