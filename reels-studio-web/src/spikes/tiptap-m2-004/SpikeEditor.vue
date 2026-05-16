<script setup lang="ts">
/**
 * SpikeEditor · TipTap 编辑器实例包装 · M2-004 PoC
 *
 * 只做 spike 验证,不是生产代码:
 *   - 初始化 editor(StarterKit + ShotCard/3Slot)
 *   - 对外暴露 editor 实例 + 命令(插入分镜 / JSON 读写 / 聚焦)
 *   - 自动保存模拟:on('update') 里 console.debug(不真调 API)
 *
 * v3 API 用法:
 *   - useEditor({ ... })    返回 ref
 *   - extensions 数组直接放 Node 定义或 Extension
 *   - editor.value.chain().xxx().run()
 *   - editor.value!.getJSON() / setContent()
 */
import { onBeforeUnmount, watch } from 'vue'
import { useEditor, EditorContent } from '@tiptap/vue-3'
import StarterKit from '@tiptap/starter-kit'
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

const props = defineProps<{
  initialContent?: object | null
}>()

const emit = defineEmits<{
  (e: 'update', json: object): void
  (e: 'ready'): void
}>()

const editor = useEditor({
  extensions: [
    // StarterKit 提供 doc/paragraph/text/heading/bold/italic/history/keymap 等基础
    // 注意:starter-kit 会自动包含 Document,它默认 content: 'block+',我们的 shotCard 是 block 可以直接插入
    StarterKit,
    ShotScriptSlot,
    ShotNoteSlot,
    ShotDescSlot,
    AssetRefNode,
    ShotCard,
    // Inline marks(v3 Mark.create API 验证 · spike §12 扩展)
    // Session 17: tone / emotion / action · Session 26: camera / character / transition
    ToneMark,
    EmotionMark,
    ActionMark,
    CameraMark,
    CharacterMark,
    TransitionMark,
  ],
  content: props.initialContent ?? {
    type: 'doc',
    content: [
      {
        type: 'paragraph',
        content: [{ type: 'text', text: '这是 spike PoC · 点下方按钮插入分镜卡片 · Tab / Shift+Tab 在 slot 之间跳转' }],
      },
    ],
  },
  onUpdate: ({ editor: ed }) => {
    emit('update', ed.getJSON())
  },
  onCreate: () => {
    emit('ready')
  },
})

onBeforeUnmount(() => {
  editor.value?.destroy()
})

// 对外暴露方法
function insertShot() {
  if (!editor.value) return
  const currentCount = countShots()
  editor.value
    .chain()
    .focus()
    .insertShotCard({ order: currentCount + 1 })
    .run()
}

function countShots(): number {
  if (!editor.value) return 0
  let count = 0
  editor.value.state.doc.descendants((node) => {
    if (node.type.name === 'shotCard') count += 1
    return true
  })
  return count
}

function getJson(): object {
  return editor.value?.getJSON() ?? {}
}

function setJson(json: object) {
  editor.value?.commands.setContent(json, { emitUpdate: false })
}

function focusFirstShotScriptSlot() {
  if (!editor.value) return
  const { state } = editor.value
  let firstSlotPos: number | null = null
  state.doc.descendants((node, pos) => {
    if (firstSlotPos !== null) return false
    if (node.type.name === 'shotScriptSlot') {
      firstSlotPos = pos + 1
      return false
    }
    return true
  })
  if (firstSlotPos !== null) {
    editor.value.chain().focus().setTextSelection(firstSlotPos).run()
  }
}

// watch initialContent 变化时 reload
watch(
  () => props.initialContent,
  (next) => {
    if (next && editor.value) {
      editor.value.commands.setContent(next, { emitUpdate: false })
    }
  },
)

function getEditor() {
  return editor.value ?? null
}

defineExpose({
  insertShot,
  getJson,
  setJson,
  countShots,
  focusFirstShotScriptSlot,
  getEditor,
})
</script>

<template>
  <div class="se">
    <EditorContent :editor="editor" class="se-content" />
  </div>
</template>

<style scoped>
.se {
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  background: var(--c-surface);
  min-height: 400px;
  overflow-y: auto;
}

.se-content {
  padding: var(--s-4) var(--s-6);
  min-height: 400px;
}

/* TipTap 生成的 ProseMirror 根节点,需要显式 focus 样式 */
:deep(.ProseMirror) {
  outline: none;
  min-height: 380px;
  font-size: var(--fs-14);
  line-height: 1.6;
  color: var(--c-text);
}

/* 3 种 inline mark 视觉(spike §12 扩展 · 对齐原型图 P06 工具栏)*/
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
  /* spike 临时:pink 系没有 bg token,借 danger-bg 视觉接近 · M2-Sprint1 若需要精确 pink 再加 --c-pink-bg */
  background: var(--c-danger-bg);
  color: var(--c-pink);
}

:deep(.shot-mark-action) {
  background: var(--c-warning-bg);
  color: var(--c-warning);
}

:deep(.shot-mark-action::before) {
  content: '[';
  opacity: 0.6;
}

:deep(.shot-mark-action::after) {
  content: ']';
  opacity: 0.6;
}

/* Session 26 新增 3 mark · PoC 简化视觉(避免加新 bg token,用下划线+纯 text 色区分)*/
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

:deep(.shot-mark-transition::before) {
  content: '⇥ ';
  opacity: 0.6;
}

:deep(.ProseMirror p) {
  margin: var(--s-2) 0;
}

:deep(.ProseMirror > *:first-child) {
  margin-top: 0;
}

:deep(.ProseMirror > *:last-child) {
  margin-bottom: 0;
}

/* 选中的 block 高亮 */
:deep(.ProseMirror-selectednode) {
  outline: 2px solid var(--c-primary);
  outline-offset: 2px;
}
</style>
