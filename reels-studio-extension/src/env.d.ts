/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_MAIN_SITE: string
  readonly VITE_BACKEND_BASE: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
