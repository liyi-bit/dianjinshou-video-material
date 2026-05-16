import '@/assets/tokens.css'
import '@/assets/motion.css'
import 'virtual:uno.css'
import '@/assets/primitives.css'
import './style.css'
import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { VueQueryPlugin } from '@tanstack/vue-query'
import App from './App.vue'
import router from './router'

const app = createApp(App)
app.use(createPinia())
app.use(router)
app.use(VueQueryPlugin)
app.mount('#app')
