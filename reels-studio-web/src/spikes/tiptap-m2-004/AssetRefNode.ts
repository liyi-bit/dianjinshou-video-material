/**
 * AssetRef · 素材引用节点 · TipTap M2-004 Spike(Session 28 追加)
 *
 * 用途:
 *   在文档里嵌入素材引用(缩略图 + 标题 + 时长)· 对齐原型图 P06
 *   「分镜下方挂素材缩略图」的交互。
 *
 * schema 设计(Session 28 最终版 · 放弃 assetRefSlot 方案):
 *   原设计:shotCard 内嵌 assetRefSlot > assetRef*
 *   最终方案:assetRef 作为 top-level `block` 节点,紧跟在 shotCard 后面
 *
 *   **为什么放弃嵌入式 slot 方案**:
 *   实测中发现修改 shotCard 的 content 表达式从 3 slot 扩到 4 slot 会触发 TipTap
 *   schema rebuild,导致 editor mount 时静默失败(DOM 里 `.ProseMirror` 根节点不创建,
 *   但 editor 实例的 `getJSON()` 仍可工作)· 根因尚未深挖,但 top-level 方案可完全避开,
 *   且命令层 `insertAssetRef` 的语义不变(在当前光标所在的 shotCard 之后插入一个
 *   assetRef),UX 完全一致。
 *
 *   M2-Sprint1 正式实装应:
 *   (a) 先复现 schema rebuild bug(在 clean 环境重走一遍本 spike 的嵌入式路径)
 *   (b) 如果 bug 复现 → 拆 issue 给 TipTap / 用 top-level 方案
 *   (c) 如果不复现 → 用嵌入式 slot(更贴合原型图)
 *
 *   - `assetRef` 是 atom(没有 content,不可编辑),只靠 attrs 承载数据
 *   - attrs 字段对齐 AssetListItemDTO 的最小子集 + 展示需要的派生字段
 *
 * Attrs:
 *   - assetId:      number            必填 · 对应 asset.id
 *   - assetCode:    string | null     AssetListItemDTO.assetId(业务码 ASSET-xxx)· 展示用
 *   - title:        string            展示标题
 *   - thumbnailUrl: string | null     缩略图(可能是 MinIO presigned URL 或 fallback)
 *   - duration:     number | null     秒
 *   - format:       string | null     扩展名如 'mp4' / 'mov'
 *
 * 为什么不存整个 AssetListItemDTO:
 *   - 脚本 JSON 会被反复序列化到 BE,字段越少越好(减少 shots_json 体积)
 *   - 缩略图 URL 存在 JSON 里会过期(presigned URL)· 生产实装应存 assetId 后
 *     fe 渲染时再调 getAssetDetail(id) 按需拉最新 URL
 *   - 本 spike 为了展示效果先把 thumbnailUrl 冗余存,M2-Sprint1 正式实装走「存 id
 *     + 渲染时 lazy 拉详情」模式(见 spike doc §12.14 产出建议)
 *
 * 与 ShotCardNode.attrs.assetRefs 的关系:
 *   - 原 ShotCardNode.attrs.assetRefs: number[] 是「旧设计」· spike doc §1.2 数据模型草拟
 *   - Session 28 引入 assetRef Node 后,assetRefs 字段保留为「派生字段」或废弃(spike
 *     PoC 不维护,M2-Sprint1 正式实装决定去留)
 *   - 目前本 spike 的真相来源是 assetRefSlot 里的 assetRef Node 数组,序列化后自然存在
 *     shots_json 的 content 数组里
 */
import { Node, mergeAttributes } from '@tiptap/core'
import { VueNodeViewRenderer } from '@tiptap/vue-3'
import AssetRefNodeView from './AssetRefNodeView.vue'

export interface AssetRefAttrs {
  assetId: number | null
  assetCode: string | null
  title: string
  thumbnailUrl: string | null
  duration: number | null
  format: string | null
}

// 类型扩展 · 注册 insertAssetRef / removeAssetRef / replaceAssetRef 命令
declare module '@tiptap/core' {
  interface Commands<ReturnType> {
    assetRef: {
      /**
       * 在当前光标所在 shotCard 的 assetRefSlot 末尾追加一个 AssetRef
       * 如果光标不在 shotCard 内,no-op 返回 false
       */
      insertAssetRef: (attrs: AssetRefAttrs) => ReturnType
      /**
       * 替换指定 pos 处的 AssetRef node 的 attrs(更换素材)
       */
      replaceAssetRef: (pos: number, attrs: AssetRefAttrs) => ReturnType
      /**
       * 删除指定 pos 处的 AssetRef node
       */
      removeAssetRef: (pos: number) => ReturnType
    }
  }
}

// ===== AssetRef · atom block node(top-level,紧跟 shotCard 之后)=====

export const AssetRefNode = Node.create({
  name: 'assetRef',
  group: 'block',
  atom: true,
  selectable: true,
  draggable: false,

  addAttributes() {
    return {
      assetId: { default: null },
      assetCode: { default: null },
      title: { default: '' },
      thumbnailUrl: { default: null },
      duration: { default: null },
      format: { default: null },
    }
  },

  parseHTML() {
    return [
      {
        tag: 'div[data-type="asset-ref"]',
        getAttrs: (el) => {
          if (!(el instanceof HTMLElement)) return false
          const assetId = Number(el.getAttribute('data-asset-id'))
          return {
            assetId: Number.isFinite(assetId) ? assetId : null,
            assetCode: el.getAttribute('data-asset-code'),
            title: el.getAttribute('data-title') ?? '',
            thumbnailUrl: el.getAttribute('data-thumbnail-url'),
            duration: el.getAttribute('data-duration')
              ? Number(el.getAttribute('data-duration'))
              : null,
            format: el.getAttribute('data-format'),
          }
        },
      },
    ]
  },

  renderHTML({ HTMLAttributes, node }) {
    const attrs = node.attrs as AssetRefAttrs
    return [
      'div',
      mergeAttributes(HTMLAttributes, {
        'data-type': 'asset-ref',
        'data-asset-id': attrs.assetId != null ? String(attrs.assetId) : '',
        'data-asset-code': attrs.assetCode ?? '',
        'data-title': attrs.title,
        'data-thumbnail-url': attrs.thumbnailUrl ?? '',
        'data-duration': attrs.duration != null ? String(attrs.duration) : '',
        'data-format': attrs.format ?? '',
      }),
    ]
  },

  addNodeView() {
    return VueNodeViewRenderer(AssetRefNodeView)
  },

  addCommands() {
    return {
      insertAssetRef:
        (attrs) =>
        ({ state, chain }) => {
          // 1. 找到当前光标所在的 shotCard(若有)· 在其后插入 AssetRef
          //    若光标不在 shotCard 内 → 在光标当前位置的父 block 之后插入
          const { $from } = state.selection
          let shotCardEnd: number | null = null
          for (let d = $from.depth; d >= 0; d--) {
            if ($from.node(d).type.name === 'shotCard') {
              shotCardEnd = $from.after(d)
              break
            }
          }

          // 2. 插入位置:shotCard 之后;若无 shotCard 则在当前选区末尾
          const insertAt = shotCardEnd != null ? shotCardEnd : $from.end()

          return chain()
            .insertContentAt(insertAt, {
              type: 'assetRef',
              attrs,
            })
            .run()
        },

      replaceAssetRef:
        (pos, attrs) =>
        ({ state, tr, dispatch }) => {
          const node = state.doc.nodeAt(pos)
          if (!node || node.type.name !== 'assetRef') return false
          tr.setNodeMarkup(pos, undefined, attrs)
          if (dispatch) dispatch(tr)
          return true
        },

      removeAssetRef:
        (pos) =>
        ({ state, tr, dispatch }) => {
          const node = state.doc.nodeAt(pos)
          if (!node || node.type.name !== 'assetRef') return false
          tr.delete(pos, pos + node.nodeSize)
          if (dispatch) dispatch(tr)
          return true
        },
    }
  },
})
