import { defineConfig, presetUno, presetAttributify, presetIcons } from 'unocss'

/**
 * Reels Studio · UnoCSS Config · Gold Edition (v4.0)
 * ---------------------------------------------------
 * 从 Apple Blue #0071E3 迁移至 Champagne Gold #D4AF37
 * 与 src/assets/tokens.css 严格同步
 *
 * 重要：所有 shortcut 的类名保持不变，下游组件零改动
 */
export default defineConfig({
  presets: [
    presetUno(),
    presetAttributify(),
    presetIcons({ scale: 1.2 }),
  ],
  theme: {
    colors: {
      // 品牌主色：香槟金
      primary: {
        DEFAULT: '#D4AF37',
        hover:   '#E6C558',
        deep:    '#A8862B',
        bg:      '#FBF3D9',
      },
      // 深色装饰底（顶栏/登录页）
      ink: {
        DEFAULT: '#1A1611',
        2:       '#2A241B',
        3:       '#3D3628',
        text:    '#F5EDD6',
        'text-2':'#C9B98A',
      },
      // 表面
      surface: {
        DEFAULT: '#FFFFFF',
        alt:     '#FBF9F3',
      },
      bg: '#FAF8F3',
      // 文本
      text: {
        DEFAULT: '#1C1A15',
        2:       '#6E6654',
        3:       '#9C9480',
      },
      // 边框
      border: {
        DEFAULT: '#E8E2D0',
        2:       '#D6CDB0',
      },
      // 语义色（保留苹果标准，色盲友好）
      success: '#2FA95A',
      warning: '#E89200',
      danger:  '#D93B30',
      info:    '#2C7BC4',
      purple:  '#8B5CF6',
      pink:    '#E11D74',
      teal:    '#3B9890',
      // 半透明叠色（业务组件唯一允许的 rgba 入口）
      overlay: {
        soft:   'rgba(168,134,43,0.06)',
        medium: 'rgba(168,134,43,0.10)',
        strong: 'rgba(26,22,17,0.55)',
      },
      'danger-bg':  'rgba(217,59,48,0.08)',
      'success-bg': 'rgba(47,169,90,0.10)',
      'warning-bg': 'rgba(232,146,0,0.10)',
    },
    fontFamily: {
      sans: '-apple-system, "SF Pro Display", "PingFang SC", "Microsoft YaHei", sans-serif',
      mono: '"SF Mono", Consolas, monospace',
      display: '"SF Pro Display", "PingFang SC", "Noto Serif SC", serif',
    },
    fontSize: {
      '11': '11px', '12': '12px', '13': '13px', '14': '14px',
      '15': '15px', '17': '17px', '19': '19px', '22': '22px',
      '28': '28px', '34': '34px',
    },
    spacing: {
      's1': '4px', 's2': '8px', 's3': '12px', 's4': '16px',
      's5': '20px', 's6': '24px', 's8': '32px', 's10': '40px', 's12': '48px',
    },
    borderRadius: {
      'sm': '6px',
      'md': '10px',
      'lg': '14px',
      'xl': '20px',
    },
    boxShadow: {
      '1': '0 1px 2px rgba(70,50,20,0.05)',
      '2': '0 2px 8px rgba(70,50,20,0.07)',
      '3': '0 4px 16px rgba(70,50,20,0.10)',
      '4': '0 8px 32px rgba(70,50,20,0.14)',
      'focus':        '0 0 0 3px rgba(212,175,55,0.22)',
      'primary-glow': '0 4px 16px rgba(212,175,55,0.45), 0 1px 3px rgba(168,134,43,0.30)',
      'danger-glow':  '0 4px 16px rgba(217,59,48,0.35)',
      'logo-glow':    '0 8px 28px rgba(212,175,55,0.38), 0 2px 6px rgba(168,134,43,0.25)',
    },
    backgroundImage: {
      'gold-metal': 'linear-gradient(135deg, #E6C558 0%, #D4AF37 50%, #A8862B 100%)',
      'gold-soft':  'linear-gradient(135deg, #F5E3A8 0%, #D4AF37 100%)',
      'ink-gold':   'linear-gradient(135deg, #1A1611 0%, #2A241B 55%, #3D3628 100%)',
      'hero-gold':  'linear-gradient(135deg, #1A1611 0%, #3D3628 45%, #A8862B 100%)',
    },
  },
  shortcuts: {
    // ---------- 卡片 ----------
    'card':       'bg-surface rounded-lg shadow-2 p-s6',
    'card-lg':    'bg-surface rounded-xl shadow-3 p-s8',
    'card-hover': 'transition-all hover:shadow-3 hover:-translate-y-[2px] cursor-pointer',

    // ---------- 按钮(四态齐全) ----------
    // 主按钮：使用金属渐变 + 金色辉光 + 深色文字(金底配深字,可读性最佳)
    'btn':           'inline-flex items-center justify-center gap-s2 rounded-md font-medium transition-all cursor-pointer select-none',
    'btn-primary':   'btn h-9 px-s5 bg-gold-metal text-ink text-14 font-semibold hover:shadow-primary-glow hover:-translate-y-px active:translate-y-0 disabled:bg-text-3 disabled:bg-none disabled:cursor-not-allowed disabled:shadow-none disabled:translate-y-0 disabled:text-white',
    'btn-secondary': 'btn h-9 px-s5 bg-surface text-text border border-border-2 text-14 hover:border-primary hover:text-primary-deep hover:bg-primary-bg disabled:text-text-3 disabled:cursor-not-allowed',
    'btn-ghost':     'btn h-8 px-s3 text-text-2 text-14 hover:bg-overlay-soft hover:text-text disabled:text-text-3 disabled:cursor-not-allowed',
    'btn-danger':    'btn h-9 px-s5 bg-danger text-white text-14 hover:shadow-danger-glow hover:-translate-y-px active:translate-y-0 disabled:bg-text-3 disabled:cursor-not-allowed',
    'btn-sm':        'h-7 px-s3 text-13',
    'btn-lg':        'h-11 px-s6 text-15',

    // ---------- 输入 ----------
    'input': 'w-full h-10 px-s4 bg-surface text-text text-14 border border-border-2 rounded-md transition-all placeholder:text-text-3 hover:border-text-3 focus:outline-none focus:border-primary focus:shadow-focus disabled:bg-surface-alt disabled:text-text-3 disabled:cursor-not-allowed',
    'input-sm': 'h-8 px-s3 text-13',

    // ---------- 表单 ----------
    'field':       'grid gap-s2',
    'form-grid':   'grid gap-s5',
    'label-field': 'text-12 text-text-2 font-medium',

    // ---------- 徽章 / Tag (金色主调) ----------
    'badge':         'inline-flex items-center gap-s1 px-s3 py-s1 bg-primary-bg text-primary-deep rounded-sm text-12 font-medium',
    'badge-success': 'inline-flex items-center gap-s1 px-s3 py-s1 bg-success-bg text-success rounded-sm text-12 font-medium',
    'badge-warning': 'inline-flex items-center gap-s1 px-s3 py-s1 bg-warning-bg text-warning rounded-sm text-12 font-medium',
    'badge-danger':  'inline-flex items-center gap-s1 px-s3 py-s1 bg-danger-bg text-danger rounded-sm text-12 font-medium',

    // ---------- 侧边栏 ----------
    'sidebar-item':        'flex items-center justify-between gap-s3 px-s3 py-s2 rounded-sm text-13 text-text transition-all cursor-pointer hover:bg-overlay-soft',
    'sidebar-item-active': 'bg-primary-bg text-primary-deep font-semibold',
    'sidebar-group':       'text-11 text-text-3 uppercase tracking-[0.5px] px-s3 py-s2 mt-s3 font-semibold',

    // ---------- 小节标题(视觉签名:金色条) ----------
    'sec-title': 'flex items-center gap-s2 text-15 font-semibold text-text mb-s3 before:content-empty before:w-[3px] before:h-[14px] before:bg-gold-metal before:rounded-[2px]',

    // ---------- 对话框 ----------
    'dialog-backdrop': 'fixed inset-0 bg-overlay-strong backdrop-blur-md z-100 flex items-center justify-center',
    'dialog':          'bg-surface rounded-xl shadow-4 p-s8 min-w-[440px] max-w-[90vw] max-h-[85vh]',

    // ---------- 排版 ----------
    'h-hero':    'text-34 font-bold tracking-[-0.02em] text-text',
    'h-page':    'text-28 font-bold tracking-[-0.02em] text-text',
    'h-card':    'text-22 font-semibold tracking-[-0.01em] text-text',
    'h-sub':     'text-17 font-semibold text-text',
    'text-body': 'text-14 text-text',
    'text-sub':  'text-13 text-text-2',
    'text-mini': 'text-12 text-text-3',

    // ---------- 金色风品牌时刻(新增,按需使用) ----------
    // 在 logo、登录标题等"值得强调"的地方使用。全站不要超过 5 处。
    'gold-text':   'bg-gold-metal bg-clip-text text-transparent font-bold',
    'gold-chip':   'inline-flex items-center gap-s1 px-s3 py-s1 bg-gold-metal text-ink rounded-sm text-12 font-semibold',
    'gold-border': 'border border-primary/40',
  },
  rules: [
    ['tracking-tight-apple', { 'letter-spacing': '-0.02em' }],
  ],
})
