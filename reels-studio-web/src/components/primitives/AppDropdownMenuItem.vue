<script setup lang="ts">
import { DropdownMenuItem } from 'reka-ui'

interface Props {
  disabled?: boolean
  variant?: 'default' | 'danger'
  shortcut?: string
}

withDefaults(defineProps<Props>(), {
  variant: 'default',
})

const emit = defineEmits<{
  select: [event: Event]
}>()
</script>

<template>
  <DropdownMenuItem
    class="ddm-item"
    :class="`ddm-item--${variant}`"
    :disabled="disabled"
    @select="(e: Event) => emit('select', e)"
  >
    <span v-if="$slots.leading" class="ddm-item-leading">
      <slot name="leading" />
    </span>
    <span class="ddm-item-label">
      <slot />
    </span>
    <kbd v-if="shortcut" class="ddm-item-kbd">{{ shortcut }}</kbd>
  </DropdownMenuItem>
</template>

<!-- item 在 portal 之内,样式在全局 src/assets/primitives.css(.ddm-item 选择器)。 -->
