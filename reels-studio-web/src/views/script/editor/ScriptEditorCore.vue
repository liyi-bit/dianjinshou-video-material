<script setup lang="ts">
/**
 * ScriptEditorCore · TipTap 分镜编辑器(生产版)· TASK-M2-004
 *
 * 由 spike(src/spikes/tiptap-m2-004/SpikeEditor.vue)改造而来:
 *   - 去掉全部测试代码
 *   - 内嵌工具栏(新增分镜 + 6 种 inline mark 切换)
 *   - readonly 模式支持
 *   - Marks 激活状态追踪(toolbar 按钮反色)
 *   - onUpdate 同步 Shot[] + outline 给父组件
 *
 * 技术要点(spike §12 已验证,直接复用):
 *   - TipTap v3.22.3(非 v2)
 *   - Tab/Shift-Tab 跨 shotSlot 跳转:ShotCardNode.addKeyboardShortcuts
 *   - 6 种 mark:excludes='' 允许多叠加,inclusive=false 光标离开不继续标
 *   - data-drag-handle 放在 NodeViewWrapper 上(Day 7 拖拽时精化到 GripVertical)
 */
import { ref, watch, onBeforeUnmount } from 'vue'
import { useEditor, EditorContent } from '@tiptap/vue-3'
import { BubbleMenu } from '@tiptap/vue-3/menus'
import StarterKit from '@tiptap/starter-kit'
import {
  MessageSquare,
  Heart,
  Zap,
  Camera,
  User,
  ArrowRight,
  Bold as IconBold,
  Italic as IconItalic,
  RemoveFormatting,
  Plus,
} from 'lucide-vue-next'
import { ShotCard, ShotScriptSlot, ShotNoteSlot, ShotDescSlot } from './ShotCardNode'
import { AssetRefNode } from './AssetRefNode'
import {
  ToneMark,
  EmotionMark,
  ActionMark,
  CameraMark,
  CharacterMark,
  TransitionMark,
} from './ShotMarks'
import { tiptapDocToShots, extractOutline } from './shotConverter'
import type { TiptapDoc, ShotOutlineItem } from './shotConverter'
import type { Shot } from '@/types/script'

const props = withDefaults(
  defineProps<{
    /** TipTap doc JSON from BE (via shotsToTiptapDoc).  null = empty doc */
    initialContent?: object | null
    /** 非 draft 状态 → 只读(工具栏灰掉,不可编辑) */
    readonly?: boolean
    /** V43 · 分镜预览帧上传/抽帧/删除端点需要 scriptId,写入 editor.storage.shotCard */
    scriptId?: number | null
  }>(),
  {
    initialContent: null,
    readonly: false,
    scriptId: null,
  },
)

const emit = defineEmits<{
  (e: 'update', payload: { json: object; shots: Shot[] }): void
  (e: 'ready'): void
  (e: 'outline-change', items: ShotOutlineItem[]): void
  (e: 'word-count-change', count: number): void
}>()

// --------- Mark 激活状态(toolbar 反色) ---------
const activeMarks = ref({
  tone: false,
  emotion: false,
  action: false,
  camera: false,
  character: false,
  transition: false,
  bold: false,
  italic: false,
})

function refreshActiveMarks() {
  if (!editor.value) return
  activeMarks.value = {
    tone:       editor.value.isActive('toneMark'),
    emotion:    editor.value.isActive('emotionMark'),
    action:     editor.value.isActive('actionMark'),
    camera:     editor.value.isActive('cameraMark'),
    character:  editor.value.isActive('characterMark'),
    transition: editor.value.isActive('transitionMark'),
    bold:       editor.value.isActive('bold'),
    italic:     editor.value.isActive('italic'),
  }
}

// --------- 实时字数 ---------
const liveWordCount = ref(0)
function refreshWordCount() {
  if (!editor.value) return
  const text = editor.value.getText()
  liveWordCount.value = text.replace(/\s/g, '').length // CJK 按字符数
}

// --------- TipTap editor ---------
const editor = useEditor({
  editable: !props.readonly,
  extensions: [
    StarterKit,
    ShotScriptSlot,
    ShotNoteSlot,
    ShotDescSlot,
    AssetRefNode,
    ShotCard,
    ToneMark,
    EmotionMark,
    ActionMark,
    CameraMark,
    CharacterMark,
    TransitionMark,
  ],
  content: props.initialContent ?? {
    type: 'doc',
    content: [{ type: 'paragraph', content: [] }],
  },
  onUpdate: ({ editor: ed }) => {
    const json   = ed.getJSON()
    const shots  = tiptapDocToShots(json as TiptapDoc)
    const outline = extractOutline(json as TiptapDoc)
    emit('update', { json, shots })
    emit('outline-change', outline)
    refreshActiveMarks()
    refreshWordCount()
    emit('word-count-change', liveWordCount.value)
  },
  onSelectionUpdate: () => {
    refreshActiveMarks()
  },
  onCreate: ({ editor: ed }) => {
    // V43 · 把 scriptId 塞进 ShotCard 扩展的 storage,供 NodeView 调接口用
    ed.storage.shotCard.scriptId = props.scriptId ?? null
    const json = ed.getJSON()
    emit('outline-change', extractOutline(json as TiptapDoc))
    emit('ready')
  },
})

// V43 · scriptId 变化时同步到 storage(页面切脚本时的兜底)
watch(
  () => props.scriptId,
  (id) => {
    if (editor.value) editor.value.storage.shotCard.scriptId = id ?? null
  },
)

onBeforeUnmount(() => {
  editor.value?.destroy()
})

// Sync readonly prop → editor.setEditable
watch(
  () => props.readonly,
  (val) => editor.value?.setEditable(!val),
)

// Sync initialContent prop (async script load)
watch(
  () => props.initialContent,
  (next) => {
    if (next && editor.value) {
      editor.value.commands.setContent(next, { emitUpdate: false })
      const json = editor.value.getJSON()
      emit('outline-change', extractOutline(json as TiptapDoc))
    }
  },
)

// --------- Toolbar commands ---------
function countShots(): number {
  if (!editor.value) return 0
  let n = 0
  editor.value.state.doc.descendants((node) => {
    if (node.type.name === 'shotCard') n++
    return true
  })
  return n
}

function insertShot() {
  if (!editor.value || props.readonly) return
  editor.value
    .chain()
    .focus()
    .insertShotCard({ order: countShots() + 1 })
    .run()
}

const markCommands: Record<string, () => void> = {
  tone:       () => editor.value?.chain().focus().toggleToneMark().run(),
  emotion:    () => editor.value?.chain().focus().toggleEmotionMark().run(),
  action:     () => editor.value?.chain().focus().toggleActionMark().run(),
  camera:     () => editor.value?.chain().focus().toggleCameraMark().run(),
  character:  () => editor.value?.chain().focus().toggleCharacterMark().run(),
  transition: () => editor.value?.chain().focus().toggleTransitionMark().run(),
}

function toggleMark(key: string) {
  if (!editor.value || props.readonly) return
  markCommands[key]?.()
}

function toggleBold()   { editor.value?.chain().focus().toggleBold().run() }
function toggleItalic() { editor.value?.chain().focus().toggleItalic().run() }
function clearFormat()  { editor.value?.chain().focus().unsetAllMarks().run() }

// --------- Expose ---------
defineExpose({
  insertShot,
  getJson:  () => editor.value?.getJSON() ?? {},
  getShots: () => {
    const json = editor.value?.getJSON()
    return json ? tiptapDocToShots(json as TiptapDoc) : []
  },
  setContent: (content: object) => {
    editor.value?.commands.setContent(content, { emitUpdate: false })
    const json = editor.value?.getJSON()
    if (json) emit('outline-change', extractOutline(json as TiptapDoc))
    refreshWordCount()
  },
  getEditor: () => editor.value ?? null,
  liveWordCount,
})

// --------- Toolbar mark definitions ---------
const markDefs = [
  { key: 'tone',       icon: MessageSquare, label: '语气' },
  { key: 'emotion',    icon: Heart,         label: '情绪' },
  { key: 'action',     icon: Zap,           label: '动作' },
  { key: 'camera',     icon: Camera,        label: '镜头' },
  { key: 'character',  icon: User,          label: '角色' },
  { key: 'transition', icon: ArrowRight,    label: '转场' },
] as const
</script>

<template>
  <div class="sec">
    <!-- ===== 固定顶部工具栏(非只读时显示) ===== -->
    <div v-if="!readonly" class="sec-toolbar">
      <!-- 新建分镜 -->
      <button
        type="button"
        class="sec-tb-btn sec-tb-btn--add"
        title="新建分镜 (Enter)"
        @click="insertShot"
      >
        <Plus :size="13" :stroke-width="2" />
        <span>新建分镜</span>
      </button>

      <div class="sec-tb-sep" />

      <!-- Bold -->
      <button
        type="button"
        class="sec-tb-btn"
        :class="{ 'is-active': activeMarks.bold }"
        title="加粗 (Ctrl+B)"
        @click="toggleBold"
      >
        <IconBold :size="13" :stroke-width="2" />
      </button>

      <!-- Italic -->
      <button
        type="button"
        class="sec-tb-btn"
        :class="{ 'is-active': activeMarks.italic }"
        title="斜体 (Ctrl+I)"
        @click="toggleItalic"
      >
        <IconItalic :size="13" :stroke-width="2" />
      </button>

      <div class="sec-tb-sep" />

      <!-- 6 inline marks -->
      <button
        v-for="mark in markDefs"
        :key="mark.key"
        type="button"
        class="sec-tb-btn"
        :class="[`sec-tb-btn--${mark.key}`, { 'is-active': activeMarks[mark.key] }]"
        :title="mark.label"
        @click="toggleMark(mark.key)"
      >
        <component :is="mark.icon" :size="13" :stroke-width="1.5" />
      </button>

      <div class="sec-tb-sep" />

      <!-- Clear formatting -->
      <button
        type="button"
        class="sec-tb-btn"
        title="清除格式"
        @click="clearFormat"
      >
        <RemoveFormatting :size="13" :stroke-width="1.5" />
      </button>

      <div class="sec-tb-spacer" />

      <!-- 字数 -->
      <span class="sec-tb-wordcount">{{ liveWordCount }} 字</span>
    </div>

    <!-- ===== Editor ===== -->
    <div class="sec-editor">
      <EditorContent :editor="editor" class="sec-editor-content" />
    </div>

    <!-- ===== Bubble menu (选中文字才出现,6 种 inline mark + Bold/Italic) ===== -->
    <BubbleMenu
      v-if="editor && !readonly"
      :editor="editor"
      :options="{ placement: 'top', offset: 8 }"
    >
      <div class="sec-bubble">
        <button
          type="button"
          class="sec-bubble-btn sec-bubble-btn--bold"
          :class="{ 'is-active': activeMarks.bold }"
          title="加粗 Ctrl+B"
          @click="toggleBold"
        >
          <IconBold :size="12" :stroke-width="2" />
          <span>加粗</span>
        </button>
        <button
          type="button"
          class="sec-bubble-btn sec-bubble-btn--italic"
          :class="{ 'is-active': activeMarks.italic }"
          title="斜体 Ctrl+I"
          @click="toggleItalic"
        >
          <IconItalic :size="12" :stroke-width="2" />
          <span>斜体</span>
        </button>
        <div class="sec-bubble-sep" />
        <button
          v-for="mark in markDefs"
          :key="mark.key"
          type="button"
          class="sec-bubble-btn"
          :class="[`sec-bubble-btn--${mark.key}`, { 'is-active': activeMarks[mark.key] }]"
          :title="mark.label"
          @click="toggleMark(mark.key)"
        >
          <component :is="mark.icon" :size="13" :stroke-width="1.5" />
          <span>{{ mark.label }}</span>
        </button>
      </div>
    </BubbleMenu>
  </div>
</template>

<style scoped>
/* ===== Container ===== */
.sec {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}

/* ===== Fixed top toolbar ===== */
.sec-toolbar {
  display: flex;
  align-items: center;
  gap: 2px;
  padding: 0 var(--s-3);
  height: 36px;
  flex-shrink: 0;
  background: var(--c-surface);
  border-bottom: 1px solid var(--c-border);
}

.sec-tb-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 0 var(--s-2);
  height: 26px;
  border: 1px solid transparent;
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  font-weight: 500;
  cursor: pointer;
  background: transparent;
  color: var(--c-text-2);
  white-space: nowrap;
  transition: all var(--dur-fast);
}
.sec-tb-btn:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}
.sec-tb-btn.is-active {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  border-color: transparent;
}
.sec-tb-btn--add {
  color: var(--c-text);
  font-weight: 600;
  padding: 0 var(--s-3);
}
.sec-tb-btn--add:hover { background: var(--c-overlay-soft); }

/* per-mark active colors in toolbar */
.sec-tb-btn--tone.is-active    { background: var(--c-primary-bg); color: var(--c-primary); }
.sec-tb-btn--emotion.is-active { background: var(--c-danger-bg); color: var(--c-pink); }
.sec-tb-btn--action.is-active  { background: var(--c-warning-bg); color: var(--c-warning); }
.sec-tb-btn--camera.is-active  { background: rgba(139,92,246,0.08); color: var(--c-purple); }
.sec-tb-btn--character.is-active { background: var(--c-success-bg); color: var(--c-success); }
.sec-tb-btn--transition.is-active { background: rgba(90,200,250,0.10); color: var(--c-info); }

.sec-tb-sep {
  width: 1px;
  height: 18px;
  background: var(--c-border);
  margin: 0 var(--s-1);
  flex-shrink: 0;
}

.sec-tb-spacer { flex: 1; }

.sec-tb-wordcount {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

/* ===== BubbleMenu · 选中文字才出现的浮动工具栏 =====
   设计要点:
   - 圆角胶囊 · 深色半透明底 + backdrop blur · 浮在文字上方 8px
   - 不占编辑区空间,只在 shouldShow=true 时渲染
   - 按钮是 ghost 风格,激活时按 mark 类型上色 */
.sec-bubble {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 4px;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: 999px;
  box-shadow: var(--sh-4);
  white-space: nowrap;
}

.sec-bubble-btn {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 0 var(--s-2);
  height: 26px;
  border: 1px solid transparent;
  border-radius: 999px;
  font-size: var(--fs-11);
  font-weight: 500;
  cursor: pointer;
  background: transparent;
  color: var(--c-text-2);
  white-space: nowrap;
  transition: all var(--dur-fast);
}

.sec-bubble-btn:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

.sec-bubble-sep {
  width: 1px;
  height: 16px;
  background: var(--c-border);
  margin: 0 2px;
  flex-shrink: 0;
}

/* Per-mark active colors (same palette as before) */
.sec-bubble-btn--bold.is-active,
.sec-bubble-btn--italic.is-active {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}
.sec-bubble-btn--tone.is-active {
  background: var(--c-primary-bg);
  color: var(--c-primary);
}
.sec-bubble-btn--emotion.is-active {
  background: var(--c-danger-bg);
  color: var(--c-pink);
}
.sec-bubble-btn--action.is-active {
  background: var(--c-warning-bg);
  color: var(--c-warning);
}
.sec-bubble-btn--camera.is-active {
  background: rgba(139, 92, 246, 0.08);
  color: var(--c-purple);
}
.sec-bubble-btn--character.is-active {
  background: var(--c-success-bg);
  color: var(--c-success);
}
.sec-bubble-btn--transition.is-active {
  background: rgba(90, 200, 250, 0.10);
  color: var(--c-info);
}

/* ===== Editor area ===== */
.sec-editor {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}

.sec-editor-content {
  padding: var(--s-4) var(--s-8);
  min-height: 100%;
}

/* ProseMirror root */
:deep(.ProseMirror) {
  outline: none;
  min-height: 400px;
  font-size: var(--fs-14);
  line-height: 1.6;
  color: var(--c-text);
}

:deep(.ProseMirror p) { margin: var(--s-2) 0; }
:deep(.ProseMirror > *:first-child) { margin-top: 0; }
:deep(.ProseMirror > *:last-child) { margin-bottom: 0; }

:deep(.ProseMirror-selectednode) {
  outline: 2px solid var(--c-primary);
  outline-offset: 2px;
}

/* Inline mark styles (mirror SpikeEditor.vue) */
:deep(.shot-mark) {
  display: inline;
  padding: 0 var(--s-1);
  border-radius: var(--r-sm);
  font-weight: 500;
}

:deep(.shot-mark-tone) {
  background: var(--c-primary-bg);
  color: var(--c-primary);
}

:deep(.shot-mark-emotion) {
  background: var(--c-danger-bg);
  color: var(--c-pink);
}

:deep(.shot-mark-action) {
  background: var(--c-warning-bg);
  color: var(--c-warning);
}

:deep(.shot-mark-action::before) { content: '['; opacity: 0.6; }
:deep(.shot-mark-action::after)  { content: ']'; opacity: 0.6; }

:deep(.shot-mark-camera) {
  color: var(--c-purple);
  border-bottom: 1px dashed var(--c-purple);
  padding: 0;
}

:deep(.shot-mark-character) {
  background: var(--c-success-bg);
  color: var(--c-success);
}

:deep(.shot-mark-transition) {
  color: var(--c-info);
  border-bottom: 1px dotted var(--c-info);
  padding: 0;
}

:deep(.shot-mark-transition::before) { content: '⇥ '; opacity: 0.6; }
</style>
