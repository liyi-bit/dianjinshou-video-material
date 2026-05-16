import { defineStore } from 'pinia'
import { ref, watch } from 'vue'

const STORAGE_KEY = 'reels-ui-prefs'

interface PersistedState {
  sideNavCollapsed: boolean
  sideNavUserOverride: boolean
  librarySideCollapsed: boolean
  libraryDetailOpen: boolean
}

function loadState(): PersistedState {
  const fallback: PersistedState = {
    sideNavCollapsed: false,
    sideNavUserOverride: false,
    librarySideCollapsed: false,
    libraryDetailOpen: true,
  }
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return fallback
    const parsed = JSON.parse(raw) as Partial<PersistedState>
    return { ...fallback, ...parsed }
  } catch {
    return fallback
  }
}

export const useUiPreferencesStore = defineStore('ui-preferences', () => {
  const initial = loadState()

  const sideNavCollapsed = ref(initial.sideNavCollapsed)
  const sideNavUserOverride = ref(initial.sideNavUserOverride)
  const librarySideCollapsed = ref(initial.librarySideCollapsed)
  const libraryDetailOpen = ref(initial.libraryDetailOpen)

  function persist() {
    const snapshot: PersistedState = {
      sideNavCollapsed: sideNavCollapsed.value,
      sideNavUserOverride: sideNavUserOverride.value,
      librarySideCollapsed: librarySideCollapsed.value,
      libraryDetailOpen: libraryDetailOpen.value,
    }
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(snapshot))
    } catch {
      /* 忽略存储异常 */
    }
  }

  watch([sideNavCollapsed, sideNavUserOverride, librarySideCollapsed, libraryDetailOpen], persist)

  function toggleSideNav() {
    sideNavCollapsed.value = !sideNavCollapsed.value
    sideNavUserOverride.value = true
  }

  function autoSetSideNav(shouldCollapse: boolean) {
    if (sideNavUserOverride.value) return
    sideNavCollapsed.value = shouldCollapse
  }

  function toggleLibrarySide() {
    librarySideCollapsed.value = !librarySideCollapsed.value
  }

  function toggleLibraryDetail() {
    libraryDetailOpen.value = !libraryDetailOpen.value
  }

  function setLibraryDetailOpen(open: boolean) {
    libraryDetailOpen.value = open
  }

  return {
    sideNavCollapsed,
    sideNavUserOverride,
    librarySideCollapsed,
    libraryDetailOpen,
    toggleSideNav,
    autoSetSideNav,
    toggleLibrarySide,
    toggleLibraryDetail,
    setLibraryDetailOpen,
  }
})
