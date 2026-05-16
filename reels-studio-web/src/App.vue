<script setup lang="ts">
import { onMounted } from 'vue'
import { RouterView } from 'vue-router'
import AppToast from '@/components/common/AppToast.vue'

onMounted(() => {
  document.addEventListener(
    'pointermove',
    (e) => {
      const target = e.target as HTMLElement | null
      const card = target?.closest<HTMLElement>('.u-card-follow, .card-follow')
      if (!card) return
      const rect = card.getBoundingClientRect()
      card.style.setProperty('--mx', `${((e.clientX - rect.left) / rect.width) * 100}%`)
      card.style.setProperty('--my', `${((e.clientY - rect.top) / rect.height) * 100}%`)
    },
    { passive: true },
  )
})
</script>

<template>
  <RouterView />
  <AppToast />
</template>
