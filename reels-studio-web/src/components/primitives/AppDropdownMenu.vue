<script setup lang="ts">
import {
  DropdownMenuContent,
  DropdownMenuPortal,
  DropdownMenuRoot,
  DropdownMenuTrigger,
} from 'reka-ui'

interface Props {
  side?: 'top' | 'bottom' | 'left' | 'right'
  align?: 'start' | 'center' | 'end'
  offset?: number
  modal?: boolean
}

withDefaults(defineProps<Props>(), {
  side: 'bottom',
  align: 'end',
  offset: 8,
  modal: false,
})
</script>

<template>
  <DropdownMenuRoot :modal="modal">
    <DropdownMenuTrigger as-child>
      <slot name="trigger" />
    </DropdownMenuTrigger>
    <DropdownMenuPortal>
      <DropdownMenuContent
        class="ddm-content"
        :side="side"
        :align="align"
        :side-offset="offset"
      >
        <slot />
      </DropdownMenuContent>
    </DropdownMenuPortal>
  </DropdownMenuRoot>
</template>

<!--
  content 样式写在全局 src/assets/primitives.css(.ddm-content 选择器)。
  原因:reka-ui 的 Portal 把 content 传送到 document.body,Vue 的
  `<style scoped>` 的 data-v-* 无法跨 Portal 边界,scoped 样式不生效。
  见 handoff/2026-04-10-qa-to-fe-primitives-ddm-transparent.md。
-->
