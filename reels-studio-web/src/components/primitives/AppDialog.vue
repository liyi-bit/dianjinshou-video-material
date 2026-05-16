<script setup lang="ts">
import {
  DialogRoot,
  DialogPortal,
  DialogOverlay,
  DialogContent,
  DialogTitle,
  DialogDescription,
  DialogClose,
} from 'reka-ui'
import { X } from 'lucide-vue-next'

interface Props {
  open: boolean
  title: string
  description?: string
  /** sm = 380 / md = 480 / lg = 600 / xl = 640 */
  size?: 'sm' | 'md' | 'lg' | 'xl'
  /** 关闭按钮(右上角 X)是否显示。confirm dialog 一般保留,form dialog 看场景 */
  closable?: boolean
}

const props = withDefaults(defineProps<Props>(), {
  description: '',
  size: 'md',
  closable: true,
})

const emit = defineEmits<{
  (e: 'update:open', v: boolean): void
}>()

function onOpenChange(v: boolean) {
  emit('update:open', v)
}
</script>

<template>
  <DialogRoot :open="props.open" @update:open="onOpenChange">
    <DialogPortal>
      <DialogOverlay class="dlg-overlay" />
      <DialogContent class="dlg-content" :data-size="props.size">
        <header class="dlg-content-head" :data-with-hero="$slots.hero ? 'true' : 'false'">
          <div v-if="$slots.hero" class="dlg-content-hero">
            <slot name="hero" />
          </div>
          <div class="dlg-content-title-wrap">
            <DialogTitle class="dlg-content-title">{{ props.title }}</DialogTitle>
            <DialogDescription v-if="props.description" class="dlg-content-desc">
              {{ props.description }}
            </DialogDescription>
          </div>
          <DialogClose v-if="props.closable" class="dlg-content-close" aria-label="关闭">
            <X :size="18" :stroke-width="1.5" />
          </DialogClose>
        </header>

        <div class="dlg-content-body">
          <slot />
        </div>

        <footer v-if="$slots.footer" class="dlg-content-foot">
          <slot name="footer" />
        </footer>
      </DialogContent>
    </DialogPortal>
  </DialogRoot>
</template>

<!--
  content 样式写在全局 src/assets/primitives.css(.dlg-content / .dlg-overlay 选择器)。
  原因:reka-ui 的 Portal 把 content 传送到 document.body,Vue 的 <style scoped> 的
  data-v-* 无法跨 Portal 边界,scoped 样式不生效。同 AppDropdownMenu / AppPopover /
  AppSelect 的处理(见 handoff/2026-04-10-qa-to-fe-primitives-ddm-transparent.md)。
-->
