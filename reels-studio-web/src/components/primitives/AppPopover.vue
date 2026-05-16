<script setup lang="ts">
import {
  PopoverContent,
  PopoverPortal,
  PopoverRoot,
  PopoverTrigger,
} from 'reka-ui'

interface Props {
  side?: 'top' | 'bottom' | 'left' | 'right'
  align?: 'start' | 'center' | 'end'
  offset?: number
  modal?: boolean
  defaultOpen?: boolean
  open?: boolean
}

withDefaults(defineProps<Props>(), {
  side: 'bottom',
  align: 'start',
  offset: 8,
  modal: false,
  defaultOpen: false,
})

const emit = defineEmits<{
  'update:open': [value: boolean]
}>()
</script>

<template>
  <PopoverRoot
    :modal="modal"
    :default-open="defaultOpen"
    :open="open"
    @update:open="(v: boolean) => emit('update:open', v)"
  >
    <PopoverTrigger as-child>
      <slot name="trigger" />
    </PopoverTrigger>
    <PopoverPortal>
      <PopoverContent
        class="pop-content"
        :side="side"
        :align="align"
        :side-offset="offset"
      >
        <slot />
      </PopoverContent>
    </PopoverPortal>
  </PopoverRoot>
</template>

<!-- content 样式写在全局 src/assets/primitives.css(.pop-content 选择器),原因同 AppDropdownMenu。 -->
