<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { RouterView } from 'vue-router'

// keep-alive 白名单：只缓存列表页，详情/编辑/查看页每次进入都重新挂载
const CACHED_PAGES = ['ScriptPage', 'ReviewPage', 'FinalsPage', 'LibraryPage']
import GlobalHeader from '@/components/GlobalHeader.vue'
import SideNav from '@/components/SideNav.vue'
import DownloadManager from '@/components/DownloadManager.vue'
import { useUiPreferencesStore } from '@/stores/uiPreferences'

const uiPrefs = useUiPreferencesStore()
const bodyRef = ref<HTMLElement | null>(null)
let ro: ResizeObserver | null = null

const NARROW_BP = 1280
const WIDE_BP = 1400

function handleWidth(width: number) {
  if (width < NARROW_BP) {
    uiPrefs.autoSetSideNav(true)
  } else if (width >= WIDE_BP) {
    uiPrefs.autoSetSideNav(false)
  }
}

onMounted(() => {
  if (!bodyRef.value) return
  handleWidth(bodyRef.value.clientWidth)
  ro = new ResizeObserver((entries) => {
    for (const entry of entries) {
      handleWidth(entry.contentRect.width)
    }
  })
  ro.observe(bodyRef.value)
})

onBeforeUnmount(() => {
  ro?.disconnect()
  ro = null
})
</script>

<template>
  <div class="al">
    <GlobalHeader />
    <DownloadManager />
    <div ref="bodyRef" class="al-body">
      <SideNav />
      <main class="al-main">
        <RouterView v-slot="{ Component }">
          <keep-alive :include="CACHED_PAGES">
            <component :is="Component" />
          </keep-alive>
        </RouterView>
      </main>
    </div>
  </div>
</template>

<style scoped>
.al {
  display: flex;
  flex-direction: column;
  height: 100vh;
  background: var(--c-bg);
}

.al-body {
  flex: 1;
  display: flex;
  min-height: 0;
}

.al-main {
  flex: 1;
  min-width: 0;
  overflow: auto;
  padding: var(--s-6);
}
</style>
