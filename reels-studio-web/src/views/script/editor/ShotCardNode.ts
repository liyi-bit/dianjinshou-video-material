/**
 * ShotCard · 分镜卡片 Block Node · TipTap M2-004 Spike
 *
 * Schema 设计(对齐原型图 P06):
 *   shotCard(block, draggable)
 *     ├── shotScriptSlot (block, 脚本文案, 必填)
 *     ├── shotNoteSlot   (block, 备注, 可选)
 *     └── shotDescSlot   (block, 画面描述, 可选)
 *
 *   Attrs:
 *     - shotId:    string (nanoid 或 uuid,客户端生成)
 *     - order:     number
 *     - duration:  number | null(秒)
 *     - shotType:  'wide'|'medium'|'closeup'|'extreme_closeup'|null(景别)
 *     - cameraType:'static'|'pan'|'zoom_in'|'zoom_out'|'dolly'|'handheld'|null(运镜)
 *     - assetRefs: number[](素材 id 数组)
 *     - previewSrc: string | null(预览帧 URL)
 *
 * 本 PoC 先只验证 shotCard + 3 slot + attrs,不做 inline marks / slash menu / drag handle。
 * 那些低风险项留 M2-Sprint1 正式实装。
 *
 * v3 API 注意:
 *   - Node.create 从 @tiptap/core(v3 拆出)
 *   - VueNodeViewRenderer 从 @tiptap/vue-3
 *   - mergeAttributes 签名与 v2 一致
 *   - content 表达式与 v2 一致
 */
import { Node, mergeAttributes } from '@tiptap/core'
import { VueNodeViewRenderer } from '@tiptap/vue-3'
import ShotCardNodeView from './ShotCardNodeView.vue'

// ===== 3 个 Slot Node(每个都是 block 级,包含 inline text)=====

export const ShotScriptSlot = Node.create({
  name: 'shotScriptSlot',
  group: 'shotSlot',
  content: 'inline*',
  defining: true, // 删除时不合并到上一个 block
  parseHTML() {
    return [{ tag: 'div[data-type="shot-script-slot"]' }]
  },
  renderHTML({ HTMLAttributes }) {
    return [
      'div',
      mergeAttributes(HTMLAttributes, {
        'data-type': 'shot-script-slot',
        class: 'shot-slot shot-slot-script',
      }),
      0,
    ]
  },
})

export const ShotNoteSlot = Node.create({
  name: 'shotNoteSlot',
  group: 'shotSlot',
  content: 'inline*',
  defining: true,
  parseHTML() {
    return [{ tag: 'div[data-type="shot-note-slot"]' }]
  },
  renderHTML({ HTMLAttributes }) {
    return [
      'div',
      mergeAttributes(HTMLAttributes, {
        'data-type': 'shot-note-slot',
        class: 'shot-slot shot-slot-note',
      }),
      0,
    ]
  },
})

export const ShotDescSlot = Node.create({
  name: 'shotDescSlot',
  group: 'shotSlot',
  content: 'inline*',
  defining: true,
  parseHTML() {
    return [{ tag: 'div[data-type="shot-desc-slot"]' }]
  },
  renderHTML({ HTMLAttributes }) {
    return [
      'div',
      mergeAttributes(HTMLAttributes, {
        'data-type': 'shot-desc-slot',
        class: 'shot-slot shot-slot-desc',
      }),
      0,
    ]
  },
})

// ===== 父节点 ShotCard =====

export interface ShotCardAttrs {
  shotId: string | null
  order: number
  duration: number | null
  shotType: 'wide' | 'medium' | 'closeup' | 'extreme_closeup' | null
  cameraType: 'static' | 'pan' | 'zoom_in' | 'zoom_out' | 'dolly' | 'handheld' | null
  assetRefs: number[]
  previewSrc: string | null
}

// 类型扩展:注册 commands 到 tiptap
declare module '@tiptap/core' {
  interface Commands<ReturnType> {
    shotCard: {
      insertShotCard: (attrs?: Partial<ShotCardAttrs>) => ReturnType
      focusNextSlot: () => ReturnType
      focusPrevSlot: () => ReturnType
      /**
       * R4 · 拖拽重排验证 · 通过 ProseMirror transaction 把第 fromIdx 个 shotCard
       * 移到第 toIdx 个 shotCard 的位置(fromIdx < toIdx → 移到目标后面;反之 → 目标前面)。
       * 这是 schema 层可行性验证,HTML5 drag UI 只是事件外壳。
       */
      reorderShotCard: (fromIdx: number, toIdx: number) => ReturnType
    }
  }

  /** V43 · editor.storage.shotCard 扩展类型 */
  interface Storage {
    shotCard: {
      scriptId: number | null
    }
  }
}

export const ShotCard = Node.create({
  name: 'shotCard',
  group: 'block',
  // 严格内容模型:必须依次有 script / note / desc 三个 slot
  content: 'shotScriptSlot shotNoteSlot shotDescSlot',
  defining: true,
  isolating: true, // 选区不能跨出 ShotCard 边界
  draggable: true,

  /**
   * V43 · 预览帧接口需要 scriptId,但 NodeView 自身拿不到路由参数,
   * 由 ScriptEditorCore 在 props 变化时写入 editor.storage.shotCard.scriptId,
   * NodeView 通过 props.editor.storage.shotCard.scriptId 读取。
   */
  addStorage() {
    return {
      scriptId: null as number | null,
    }
  },

  addAttributes() {
    return {
      shotId: { default: null },
      order: { default: 0 },
      duration: { default: null },
      shotType: { default: null },
      cameraType: { default: null },
      assetRefs: {
        default: [],
        parseHTML: (el) => {
          const raw = el.getAttribute('data-asset-refs')
          if (!raw) return []
          try {
            return JSON.parse(raw)
          } catch {
            return []
          }
        },
        renderHTML: (attrs) => ({
          'data-asset-refs': JSON.stringify(attrs.assetRefs ?? []),
        }),
      },
      previewSrc: { default: null },
    }
  },

  parseHTML() {
    return [{ tag: 'div[data-type="shot-card"]' }]
  },

  renderHTML({ HTMLAttributes }) {
    return [
      'div',
      mergeAttributes(HTMLAttributes, { 'data-type': 'shot-card' }),
      0,
    ]
  },

  addNodeView() {
    return VueNodeViewRenderer(ShotCardNodeView)
  },

  addCommands() {
    return {
      insertShotCard:
        (attrs = {}) =>
        ({ commands }) => {
          return commands.insertContent({
            type: this.name,
            attrs: {
              shotId: `shot-${Math.random().toString(36).slice(2, 10)}`,
              order: 0,
              duration: null,
              shotType: null,
              cameraType: null,
              assetRefs: [],
              previewSrc: null,
              ...attrs,
            },
            content: [
              { type: 'shotScriptSlot', content: [] },
              { type: 'shotNoteSlot', content: [] },
              { type: 'shotDescSlot', content: [] },
            ],
          })
        },

      // R1 核心:Tab 跨 slot 焦点跳转(向后)
      focusNextSlot:
        () =>
        ({ state, chain }) => {
          const { selection, doc } = state
          const { $from } = selection
          // 查找当前所在 slot 节点(向上找 shotSlot group)
          let slotDepth = -1
          for (let d = $from.depth; d >= 0; d--) {
            const node = $from.node(d)
            if (node.type.spec.group === 'shotSlot') {
              slotDepth = d
              break
            }
          }
          if (slotDepth === -1) return false
          const slotEnd = $from.end(slotDepth)
          // 向后查找下一个 shotSlot 的起点
          let nextPos: number | null = null
          doc.descendants((node, pos) => {
            if (nextPos !== null) return false
            if (node.type.spec.group === 'shotSlot' && pos + 1 > slotEnd) {
              nextPos = pos + 1
              return false
            }
            return true
          })
          if (nextPos === null) return false
          return chain().focus().setTextSelection(nextPos).run()
        },

      // R4 核心:程序化重排 shotCard(走 ProseMirror transaction,验证 schema 可重排)
      reorderShotCard:
        (fromIdx, toIdx) =>
        ({ state, tr, dispatch }) => {
          // 1. 收集所有 shotCard 位置(顶层)
          const cards: { node: typeof state.doc; from: number; to: number }[] = []
          state.doc.descendants((node, pos) => {
            if (node.type.name === 'shotCard') {
              // 存整节点 + range(同类型用 any 绕过类型,PoC)
              cards.push({ node: node as unknown as typeof state.doc, from: pos, to: pos + node.nodeSize })
              return false // 不下钻到子节点
            }
            return true
          })

          // 2. 边界校验
          if (fromIdx < 0 || fromIdx >= cards.length) return false
          if (toIdx < 0 || toIdx >= cards.length) return false
          if (fromIdx === toIdx) return true

          const src = cards[fromIdx]
          const dst = cards[toIdx]
          const srcNode = src.node as unknown as Parameters<typeof tr.insert>[1]

          // 3. 先删除 src 范围
          tr.delete(src.from, src.to)

          // 4. 通过 tr.mapping 把原 dst 坐标映射到删除后的 doc 坐标
          //    fromIdx < toIdx → 向后移 → 插到 dst 之后(用 dst.to)
          //    fromIdx > toIdx → 向前移 → 插到 dst 之前(用 dst.from)
          const dstAnchor = fromIdx < toIdx ? dst.to : dst.from
          const insertAt = tr.mapping.map(dstAnchor)

          // 5. 插入 srcNode
          tr.insert(insertAt, srcNode)

          if (dispatch) dispatch(tr)
          return true
        },

      // R1 核心:Shift+Tab 跨 slot 焦点跳转(向前)
      focusPrevSlot:
        () =>
        ({ state, chain }) => {
          const { selection, doc } = state
          const { $from } = selection
          let slotDepth = -1
          for (let d = $from.depth; d >= 0; d--) {
            const node = $from.node(d)
            if (node.type.spec.group === 'shotSlot') {
              slotDepth = d
              break
            }
          }
          if (slotDepth === -1) return false
          const slotStart = $from.start(slotDepth)
          // 记录前一个 shotSlot 的位置
          let prevPos: number | null = null
          doc.descendants((node, pos) => {
            if (node.type.spec.group === 'shotSlot' && pos + 1 < slotStart) {
              prevPos = pos + 1
            }
            return true
          })
          if (prevPos === null) return false
          return chain().focus().setTextSelection(prevPos).run()
        },
    }
  },

  // R1 核心:Tab / Shift+Tab 键位绑定
  addKeyboardShortcuts() {
    return {
      Tab: () => this.editor.commands.focusNextSlot(),
      'Shift-Tab': () => this.editor.commands.focusPrevSlot(),
    }
  },
})
