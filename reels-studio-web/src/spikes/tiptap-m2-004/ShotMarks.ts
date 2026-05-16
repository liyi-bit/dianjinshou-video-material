/**
 * ShotMarks · 分镜内联标记 · TipTap M2-004 Spike 扩展
 *
 * 对应原型图 P06 工具栏 6 种 inline mark(Session 17 验证 3 种 + Session 26 补齐 3 种):
 *   - 语气 tone       · 蓝色圆角背景
 *   - 情绪 emotion    · 粉色圆角背景
 *   - 动作 action     · 橘色圆角背景 + 括号视觉
 *   - 镜头 camera     · 紫色圆角背景(Session 26 新增)
 *   - 角色 character  · 绿色圆角背景(Session 26 新增)
 *   - 转场 transition · 青色圆角背景 + 箭头视觉(Session 26 新增)
 *
 * 验证目标:
 *   1. Mark.create API 在 v3 中可用
 *   2. `editor.chain().toggleToneMark().run()` 可行
 *   3. Mark 与 Node schema 共存(marks 出现在 shotScriptSlot 的 content 里)
 *   4. `editor.getJSON()` 里 mark 正确序列化(text 节点带 marks 数组)
 *   5. 工具栏按钮能 toggle 当前选区的 mark
 *   6. isActive API 可以高亮当前选区已存在的 mark(toolbar 反色)
 *
 * 实现要点:
 *   - excludes: ''  允许多个 mark 叠加(一段文字可同时是 tone + emotion)
 *   - inclusive: false  光标移出 mark 边界后不会继续携带(避免误标)
 *   - parseHTML + renderHTML 成对 · 保证 HTML 粘贴路径兜底
 */
import { Mark, mergeAttributes } from '@tiptap/core'

// 类型扩展:让 editor.chain().toggleToneMark() 等有类型
declare module '@tiptap/core' {
  interface Commands<ReturnType> {
    shotMarks: {
      toggleToneMark: () => ReturnType
      toggleEmotionMark: () => ReturnType
      toggleActionMark: () => ReturnType
      toggleCameraMark: () => ReturnType
      toggleCharacterMark: () => ReturnType
      toggleTransitionMark: () => ReturnType
    }
  }
}

export const ToneMark = Mark.create({
  name: 'toneMark',
  excludes: '', // 允许与其他 mark 叠加
  inclusive: false,

  parseHTML() {
    return [{ tag: 'span[data-mark="tone"]' }]
  },

  renderHTML({ HTMLAttributes }) {
    return [
      'span',
      mergeAttributes(HTMLAttributes, {
        'data-mark': 'tone',
        class: 'shot-mark shot-mark-tone',
      }),
      0,
    ]
  },

  addCommands() {
    return {
      toggleToneMark:
        () =>
        ({ commands }) =>
          commands.toggleMark(this.name),
    }
  },
})

export const EmotionMark = Mark.create({
  name: 'emotionMark',
  excludes: '',
  inclusive: false,

  parseHTML() {
    return [{ tag: 'span[data-mark="emotion"]' }]
  },

  renderHTML({ HTMLAttributes }) {
    return [
      'span',
      mergeAttributes(HTMLAttributes, {
        'data-mark': 'emotion',
        class: 'shot-mark shot-mark-emotion',
      }),
      0,
    ]
  },

  addCommands() {
    return {
      toggleEmotionMark:
        () =>
        ({ commands }) =>
          commands.toggleMark(this.name),
    }
  },
})

export const ActionMark = Mark.create({
  name: 'actionMark',
  excludes: '',
  inclusive: false,

  parseHTML() {
    return [{ tag: 'span[data-mark="action"]' }]
  },

  renderHTML({ HTMLAttributes }) {
    return [
      'span',
      mergeAttributes(HTMLAttributes, {
        'data-mark': 'action',
        class: 'shot-mark shot-mark-action',
      }),
      0,
    ]
  },

  addCommands() {
    return {
      toggleActionMark:
        () =>
        ({ commands }) =>
          commands.toggleMark(this.name),
    }
  },
})

// ===== Session 26 新增 3 mark · 完成原型图 P06 要求的 6 mark 全集 =====

export const CameraMark = Mark.create({
  name: 'cameraMark',
  excludes: '',
  inclusive: false,

  parseHTML() {
    return [{ tag: 'span[data-mark="camera"]' }]
  },

  renderHTML({ HTMLAttributes }) {
    return [
      'span',
      mergeAttributes(HTMLAttributes, {
        'data-mark': 'camera',
        class: 'shot-mark shot-mark-camera',
      }),
      0,
    ]
  },

  addCommands() {
    return {
      toggleCameraMark:
        () =>
        ({ commands }) =>
          commands.toggleMark(this.name),
    }
  },
})

export const CharacterMark = Mark.create({
  name: 'characterMark',
  excludes: '',
  inclusive: false,

  parseHTML() {
    return [{ tag: 'span[data-mark="character"]' }]
  },

  renderHTML({ HTMLAttributes }) {
    return [
      'span',
      mergeAttributes(HTMLAttributes, {
        'data-mark': 'character',
        class: 'shot-mark shot-mark-character',
      }),
      0,
    ]
  },

  addCommands() {
    return {
      toggleCharacterMark:
        () =>
        ({ commands }) =>
          commands.toggleMark(this.name),
    }
  },
})

export const TransitionMark = Mark.create({
  name: 'transitionMark',
  excludes: '',
  inclusive: false,

  parseHTML() {
    return [{ tag: 'span[data-mark="transition"]' }]
  },

  renderHTML({ HTMLAttributes }) {
    return [
      'span',
      mergeAttributes(HTMLAttributes, {
        'data-mark': 'transition',
        class: 'shot-mark shot-mark-transition',
      }),
      0,
    ]
  },

  addCommands() {
    return {
      toggleTransitionMark:
        () =>
        ({ commands }) =>
          commands.toggleMark(this.name),
    }
  },
})
