# Reels Studio · 设计系统(前端必读)

> **这是 Reels Studio 的视觉圣经**。前端每次开场**必须**读完本文件,每次写 UI 都要对照。
> **源头**:`docs/gold-theme-kit/tokens.css` + `collab/design-system/tokens.css`(金色主题,2026-04 起生效)。

---

## 一、设计哲学(香槟金 · 沉香黑 · 象牙白)

Reels Studio 使用**顶级金色视觉语言**:以香槟金 `#D4AF37` 为主色,以沉香黑 `#1A1611` 为深色装饰,以象牙白 `#FAF8F3` 为暖色背景。不浮夸、不堆金,保持克制感,只在品牌时刻(logo、登录、主按钮)让金属质感登场。

### 四条铁律

1. **暖色克制 + 金色点睛**。页面大面积用 `#FAF8F3` 象牙白 + `#FFFFFF` 白卡,只在主按钮、logo、选中态、登录品牌面板等"值得强调"的地方用 `#D4AF37` 香槟金或 `var(--grad-gold-metal)` 金属渐变。**全站金色主按钮不超过 1 类,金箔渐变文字不超过 5 处**。
2. **精确的 token,不自造数值**。所有颜色、间距、radii、字号、阴影**必须**来自本文件的 token 表。禁止写 `#eee` / `rounded-md` / `p-5` 这种魔法值。禁止用 `#0071E3` 等旧苹果蓝 — 旧主题已废弃。
3. **克制的动效**。hover / focus / press 必须有,但不要炫技。150ms / 200ms cubic-bezier 的简单 transform + shadow 改变就够了。金箔流光/光影追踪由 `motion.css` 统一提供,业务组件不要自写。
4. **字体层级要宽**。原型用了 10 档字号(11~34px),**大就非常大(`h1: 28px` 以上),小就非常小**,中间段少用,避免字号"糊在一起"。

### 禁止的 AI slop 模式(出现即不合格)

```
❌ bg-white rounded-md shadow-sm border border-gray-200   ← 通用卡片 slop
❌ text-gray-500 / text-gray-700 / text-gray-900          ← Tailwind 默认灰,非项目 token
❌ primary-500: #3b82f6                                    ← Tailwind 蓝,非项目金
❌ #0071E3 / #0077ED / #E8F1FE                            ← 旧苹果蓝主题残留,禁止复活
❌ focus:outline-none focus:border-primary-500            ← 无焦点光晕
❌ from-primary-50 to-gray-50                             ← LLM 条件反射渐变
❌ px-3 py-2 / p-5 / mb-1                                 ← 随机 tailwind 间距不走 token
```

**这些一旦在 `.vue` 里出现,`/design-review` 必须打回重写**。详细对照见 `anti-slop.md`。

---

## 二、Design Tokens(**唯一真值**)

> 这些值 100% 来自原型 HTML `:root`。前端的 `tokens.css` 必须一字不差地对齐。

### 2.1 颜色

#### 表面与背景

| token | 值 | 用途 |
|---|---|---|
| `--c-bg` | `#FAF8F3` | **主背景**(象牙白,微暖基调),body 默认背景 |
| `--c-surface` | `#FFFFFF` | 卡片 / 主内容区 / 弹窗 |
| `--c-surface-2` | `#FBF9F3` | 次要卡片 / 禁用态 / 斑马纹 |
| `--c-border` | `#E8E2D0` | 主边框 / 分隔线 |
| `--c-border-2` | `#D6CDB0` | 强调边框 / 输入框 |

#### 文本

| token | 值 | 用途 |
|---|---|---|
| `--c-text` | `#1C1A15` | **正文**(近黑带棕,**禁止 #000**) |
| `--c-text-2` | `#6E6654` | 次要文本 / 标签 / 描述 |
| `--c-text-3` | `#9C9480` | 三级文本 / 占位 / 极次要 |

#### 品牌色(Champagne Gold)

| token | 值 | 用途 |
|---|---|---|
| `--c-primary` | `#D4AF37` | **品牌主色 · 香槟金** |
| `--c-primary-hover` | `#E6C558` | 按钮 hover · 亮金 |
| `--c-primary-deep` | `#A8862B` | 文字/图标用深金,正文链接色 |
| `--c-primary-bg` | `#FBF3D9` | 淡金背景(selected / badge 底) |

#### 深色装饰底(顶栏 / 登录页 / 品牌时刻)

| token | 值 | 用途 |
|---|---|---|
| `--c-ink` | `#1A1611` | **沉香黑**,顶栏/深色区主底 |
| `--c-ink-2` | `#2A241B` | 次级分层 |
| `--c-ink-3` | `#3D3628` | 深色分隔条 |
| `--c-ink-text` | `#F5EDD6` | 深色背景下的文字,米金色 |
| `--c-ink-text-2` | `#C9B98A` | 深色背景下的次级文字 |

#### 金属渐变(品牌时刻专用,不要滥用)

| token | 值 | 用途 |
|---|---|---|
| `--grad-gold-metal` | `linear-gradient(135deg, #E6C558 0%, #D4AF37 50%, #A8862B 100%)` | logo / 主按钮 |
| `--grad-gold-shine` | 金箔扫光渐变 | 登录页品牌标题文字 |
| `--grad-gold-soft` | `linear-gradient(135deg, #F5E3A8 0%, #D4AF37 100%)` | 柔和金色面 |
| `--grad-ink-gold` | 沉香黑三段渐变 | 登录左侧深色面板 |
| `--grad-hero-gold` | 沉香黑 → 古铜金 | 登录页大 Hero 背景 |

#### 语义状态

| token | 值 | 用途 |
|---|---|---|
| `--c-success` | `#2FA95A` | 成功 / 已通过 / 健康 |
| `--c-warning` | `#E89200` | 警告 / 待处理 |
| `--c-danger` | `#D93B30` | 错误 / 危险 / 删除 |
| `--c-info` | `#2C7BC4` | 信息 / 提示 |

#### 强调色(点缀,不做主色)

| token | 值 | 用途 |
|---|---|---|
| `--c-purple` | `#8B5CF6` | AI 相关功能 |
| `--c-pink` | `#E11D74` | 爆点 / 红心 |
| `--c-teal` | `#2C7BC4` | 备用 |

### 2.2 间距(4 倍数 scale)

| token | 值 | 用途 |
|---|---|---|
| `--s-1` | `4px` | 最小粘连(icon + label) |
| `--s-2` | `8px` | 紧凑元素间距 |
| `--s-3` | `12px` | 列表项间距 |
| `--s-4` | `16px` | 默认段间距 |
| `--s-5` | `20px` | 卡片 padding(小) |
| `--s-6` | `24px` | 卡片 padding(中) |
| `--s-8` | `32px` | 卡片 padding(大)/ 段落间距 |
| `--s-10` | `40px` | hero 类大间距 |
| `--s-12` | `48px` | 页面级大间距 |

**禁止**使用非 token 的间距值(`p-5 / mt-7 / gap-3.5` 等)。必须对齐到 s-1~s-12。

### 2.3 圆角

| token | 值 | 用途 |
|---|---|---|
| `--r-sm` | `6px` | tag / pill / 小 badge |
| `--r-md` | `10px` | 输入框 / 小按钮 / 列表项 |
| `--r-lg` | `14px` | 卡片 / 对话框 |
| `--r-xl` | `20px` | 大卡片 / hero 区 |

**禁止** `rounded-md`(歧义)、`rounded-full`(除非真的是圆),统一用 token。

### 2.4 字号(10 档宽级差)

| token | 值 | 用途 |
|---|---|---|
| `--fs-11` | `11px` | 角标 / 超小标签 / 大写小字 |
| `--fs-12` | `12px` | 次要文本 / 表单 label / 面包屑 |
| `--fs-13` | `13px` | 列表项 / 菜单 |
| `--fs-14` | `14px` | **正文默认**(body font-size) |
| `--fs-15` | `15px` | 卡片标题 |
| `--fs-17` | `17px` | 小节标题 / 重要按钮 |
| `--fs-19` | `19px` | 模块标题 |
| `--fs-22` | `22px` | 对话框标题 |
| `--fs-28` | `28px` | **页面 h2** |
| `--fs-34` | `34px` | **hero h1** |

**原则**:字号之间差距要大(14→17→22→28→34),不要 14→15→16→17 平铺。

### 2.5 字重

只用 400 / 500 / 600 / 700,不要 300 / 450 / 650。
- **400** 正文
- **500** 强调 / 按钮
- **600** 小节标题 / 卡片标题
- **700** 页面 h1/h2

### 2.6 阴影(暖色风的"几乎看不见的浮")

| token | 值 | 用途 |
|---|---|---|
| `--sh-1` | `0 1px 2px rgba(70,50,20,0.05)` | 微浮(列表项 hover) |
| `--sh-2` | `0 2px 8px rgba(70,50,20,0.07)` | **卡片默认** |
| `--sh-3` | `0 4px 16px rgba(70,50,20,0.10)` | 卡片 hover / 主要卡片 |
| `--sh-4` | `0 8px 32px rgba(70,50,20,0.14)` | 弹窗 / dropdown |
| `--sh-primary-glow` | 金色辉光 | 主按钮 hover |
| `--sh-logo-glow` | logo 金辉 | 品牌 logo 投影 |
| `--sh-focus` | `0 0 0 3px rgba(212,175,55,0.22)` | 输入框/按钮焦点环 |

**禁止** `shadow-sm`(Tailwind 默认,太硬)、`shadow-md`(太重)。必须用 `var(--sh-N)`。

### 2.7 字体栈

```css
/* 主字体 */
font-family: -apple-system, "SF Pro Display", "PingFang SC", "Microsoft YaHei", sans-serif;

/* 等宽 */
font-family: "SF Mono", Consolas, monospace;

/* 正文配置 */
font-size: var(--fs-14);
line-height: 1.5;
-webkit-font-smoothing: antialiased;
color: var(--c-text);
```

`-apple-system` 必须在第一位,macOS / iOS 上直接拿 SF Pro,Windows 上 fallback 到 PingFang / 微软雅黑。**禁止**引入 Google Fonts Inter / Noto 这类(慢 + 破坏苹果感)。

### 2.8 动效

| 场景 | 值 |
|---|---|
| 默认 transition | `transition: all 0.2s` |
| 微交互(tooltip / icon) | `transition: all 0.15s` |
| 大变化(抽屉 / 对话框) | `transition: all 0.3s` |
| 缓动函数 | 默认 `ease`(够用)或 `cubic-bezier(0.4, 0, 0.2, 1)` |

**焦点光晕**(不是 outline):
```css
input:focus {
  outline: none;
  border-color: var(--c-primary);
  box-shadow: 0 0 0 2px rgba(212, 175, 55, 0.22);  /* 苹果签名焦点环 */
}
```

**按钮 hover 浮起**:
```css
.btn-primary:hover {
  background: var(--c-primary-hover);
  box-shadow: 0 2px 12px rgba(212, 175, 55, 0.45);  /* 主色辉光 */
  transform: translateY(-1px);
}
```

**卡片 hover lift**:
```css
.card:hover {
  box-shadow: var(--sh-3);
  transform: translateY(-2px);
}
```

---

## 三、Primitive 组件规格

所有页面必须复用这套 primitive,禁止每个页面重新发明 button / input / card。

### 3.1 Button

```
variants: primary | secondary | ghost | danger
sizes:    sm (28px 高) | md (36px 高) | lg (44px 高)
```

**primary**:
```css
background: var(--c-primary);
color: #fff;
padding: var(--s-3) var(--s-5);  /* md */
border-radius: var(--r-md);
font-size: var(--fs-14);
font-weight: 500;
border: none;
cursor: pointer;
transition: all 0.2s;

&:hover {
  background: var(--c-primary-hover);
  box-shadow: 0 2px 12px rgba(212,175,55,0.45);
  transform: translateY(-1px);
}
&:active { transform: translateY(0); }
&:disabled {
  background: var(--c-text-3);
  cursor: not-allowed;
  box-shadow: none;
  transform: none;
}
```

**secondary**:
```css
background: var(--c-surface);
color: var(--c-text);
border: 1px solid var(--c-border-2);
/* 其余同上 */

&:hover {
  background: var(--c-surface-2);
  border-color: var(--c-primary);
  color: var(--c-primary);
}
```

**ghost**:
```css
background: transparent;
color: var(--c-text-2);
border: none;
padding: var(--s-2) var(--s-3);

&:hover {
  background: rgba(0,0,0,0.04);
  color: var(--c-text);
}
```

**danger**:同 primary 但 `background: var(--c-danger)` 和 `rgba(217,59,48,0.35)` 辉光。

### 3.2 Input

```css
width: 100%;
padding: var(--s-3) var(--s-4);
font-size: var(--fs-14);
color: var(--c-text);
background: var(--c-surface);
border: 1px solid var(--c-border-2);
border-radius: var(--r-md);
transition: all 0.2s;

&::placeholder { color: var(--c-text-3); }

&:hover { border-color: var(--c-text-3); }

&:focus {
  outline: none;
  border-color: var(--c-primary);
  box-shadow: 0 0 0 3px rgba(212,175,55,0.22);  /* 金色焦点环 */
}

&:disabled {
  background: var(--c-surface-2);
  color: var(--c-text-3);
  cursor: not-allowed;
}
```

### 3.3 Card

```css
background: var(--c-surface);
border-radius: var(--r-lg);     /* 14px */
padding: var(--s-6);             /* 24px */
box-shadow: var(--sh-2);         /* 微浮 */
transition: all 0.2s;
```

**大卡片 / page-section**:
```css
border-radius: var(--r-xl);      /* 20px */
padding: var(--s-8);             /* 32px */
box-shadow: var(--sh-3);
```

**hover 可交互卡片**:
```css
cursor: pointer;
&:hover {
  box-shadow: var(--sh-3);
  transform: translateY(-2px);
  border-color: var(--c-primary);
}
```

### 3.4 Sidebar Item(见原型图 P02~P21 左侧栏)

```css
.sb-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-3);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  font-size: var(--fs-13);
  color: var(--c-text);
  cursor: pointer;
  transition: all 0.15s;
  margin-bottom: 2px;
}

.sb-item:hover {
  background: rgba(0, 0, 0, 0.04);   /* 不用 gray-50,用透明黑 */
}

.sb-item.active {
  background: var(--c-primary-bg);    /* #FBF3D9 */
  color: var(--c-primary);
  font-weight: 600;
}

.sb-item .count {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  background: rgba(0, 0, 0, 0.06);
  padding: 1px 6px;
  border-radius: 8px;
}

.sb-item.active .count {
  background: var(--c-primary);
  color: #fff;
}
```

### 3.5 Section Header(原型的小节标题 · 左侧竖条 accent)

```css
.sec-title {
  font-size: var(--fs-15);
  font-weight: 600;
  margin-bottom: var(--s-3);
  display: flex;
  align-items: center;
  gap: var(--s-2);
}

.sec-title::before {
  content: "";
  width: 3px;
  height: 14px;
  background: var(--c-primary);
  border-radius: 2px;
}
```

这个 `::before` 小蓝条是**本项目的视觉签名**,所有小节标题都要带。

### 3.6 Badge / Tag

```css
.badge {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-1) var(--s-3);
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  font-weight: 500;
  background: var(--c-primary-bg);
  color: var(--c-primary);
}

.badge.success { background: rgba(47,169,90,0.1); color: var(--c-success); }
.badge.warning { background: rgba(232,146,0,0.1); color: var(--c-warning); }
.badge.danger  { background: rgba(217,59,48,0.1); color: var(--c-danger); }
```

### 3.7 Dialog(对话框)

```css
.dialog-backdrop {
  position: fixed; inset: 0;
  background: rgba(0, 0, 0, 0.45);
  backdrop-filter: blur(8px);    /* 苹果签名毛玻璃 */
  z-index: 100;
  display: flex; align-items: center; justify-content: center;
}

.dialog {
  background: var(--c-surface);
  border-radius: var(--r-xl);    /* 20px,弹窗用大圆角 */
  padding: var(--s-8);
  min-width: 440px;
  max-width: 90vw;
  max-height: 85vh;
  box-shadow: var(--sh-4);       /* 32px 大阴影 */
  animation: dialogIn 0.2s ease-out;
}

@keyframes dialogIn {
  from { opacity: 0; transform: translateY(20px) scale(0.96); }
  to   { opacity: 1; transform: translateY(0) scale(1); }
}
```

---

## 四、常见场景对照表(before / after)

### 4.1 登录卡片

❌ **Before(AI slop)**:
```vue
<div class="min-h-screen flex items-center justify-center bg-gradient-to-br from-primary-50 to-gray-50">
  <div class="card w-[26rem] p-8">
    <h1 class="text-2xl font-semibold text-gray-900">Reels Studio</h1>
    <input class="w-full px-3 py-2 border border-gray-300 rounded-md focus:outline-none focus:border-primary-500" />
  </div>
</div>
```

✅ **After(apple style)**:
```vue
<div class="login-shell">
  <div class="login-card">
    <div class="login-brand">
      <div class="login-logo">R</div>
      <h1>Reels Studio</h1>
      <p class="login-sub">短视频团队全流程协作平台</p>
    </div>
    <form class="login-form">
      <label class="field">
        <span>邮箱</span>
        <input type="email" class="input" />
      </label>
      ...
    </form>
  </div>
</div>

<style scoped>
.login-shell {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--c-bg);      /* #FAF8F3,不是渐变 */
  padding: var(--s-8);
}

.login-card {
  width: 420px;
  max-width: 100%;
  background: var(--c-surface);
  border-radius: var(--r-xl);    /* 20px */
  padding: var(--s-10) var(--s-8);  /* 40 / 32 */
  box-shadow: var(--sh-3);
}

.login-brand {
  text-align: center;
  margin-bottom: var(--s-8);
}

.login-logo {
  width: 56px; height: 56px;
  border-radius: var(--r-lg);
  background: linear-gradient(135deg, var(--c-primary), #2C7BC4);
  color: #fff;
  font-size: var(--fs-28);
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 0 auto var(--s-4);
  box-shadow: 0 8px 24px rgba(212,175,55,0.38);
}

.login-brand h1 {
  font-size: var(--fs-28);
  font-weight: 700;
  color: var(--c-text);
  margin-bottom: var(--s-1);
  letter-spacing: -0.02em;     /* 苹果风负字距 */
}

.login-sub {
  font-size: var(--fs-14);
  color: var(--c-text-2);
}

.login-form { display: grid; gap: var(--s-5); }

.field { display: grid; gap: var(--s-2); }
.field > span {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  font-weight: 500;
}

.input {
  padding: var(--s-3) var(--s-4);
  font-size: var(--fs-14);
  color: var(--c-text);
  background: var(--c-surface);
  border: 1px solid var(--c-border-2);
  border-radius: var(--r-md);
  transition: all 0.2s;
}
.input::placeholder { color: var(--c-text-3); }
.input:hover { border-color: var(--c-text-3); }
.input:focus {
  outline: none;
  border-color: var(--c-primary);
  box-shadow: 0 0 0 2px rgba(212,175,55,0.22);
}

.btn-primary {
  padding: var(--s-3) var(--s-5);
  background: var(--c-primary);
  color: #fff;
  border: none;
  border-radius: var(--r-md);
  font-size: var(--fs-15);
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s;
}
.btn-primary:hover:not(:disabled) {
  background: var(--c-primary-hover);
  box-shadow: 0 4px 16px rgba(212,175,55,0.45);
  transform: translateY(-1px);
}
.btn-primary:active { transform: translateY(0); }
.btn-primary:disabled { background: var(--c-text-3); cursor: not-allowed; }
</style>
```

**差异**:
- `#FAF8F3` 纯色背景,不是渐变
- 品牌 logo 是带辉光的圆角方块(苹果图标风),不是纯文字
- 字号 28px 大 h1 + 14px 小说明(宽级差)
- 字母 letter-spacing: -0.02em(苹果签名负字距)
- 卡片 radius 20px + sh-3 阴影(不是 rounded-lg shadow-sm)
- input 40 高 + 10px radius + 焦点光晕
- 按钮带辉光 + translateY 浮起

---

## 五、前端应用 token 的三种方式

### 方式 A:原生 CSS 变量(推荐,无学习成本)

1. 在 `reels-studio-web/src/assets/tokens.css` 创建文件(内容复制自 `collab/design-system/tokens.css`)
2. 在 `main.ts` 第一行 `import '@/assets/tokens.css'`
3. 所有 `.vue` 的 `<style scoped>` 用 `var(--c-primary)` / `var(--s-4)` / `var(--r-md)`

### 方式 B:UnoCSS 主题(推荐,配合方式 A)

**替换** `reels-studio-web/uno.config.ts` 的颜色调色板为苹果色,让 utility class 可用:

```ts
theme: {
  colors: {
    primary: {
      DEFAULT: '#D4AF37',
      hover: '#E6C558',
      bg: '#FBF3D9',
    },
    surface: {
      DEFAULT: '#FFFFFF',
      alt: '#FBF9F3',
    },
    bg: '#FAF8F3',
    text: {
      DEFAULT: '#1C1A15',
      2: '#6E6654',
      3: '#9C9480',
    },
    border: {
      DEFAULT: '#E8E2D0',
      2: '#D6CDB0',
    },
    success: '#2FA95A',
    warning: '#E89200',
    danger:  '#D93B30',
    info:    '#2C7BC4',
  },
  fontFamily: {
    sans: '-apple-system, "SF Pro Display", "PingFang SC", "Microsoft YaHei", sans-serif',
    mono: '"SF Mono", Consolas, monospace',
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
    'sm': '6px', 'md': '10px', 'lg': '14px', 'xl': '20px',
  },
  boxShadow: {
    '1': '0 1px 2px rgba(0,0,0,0.04)',
    '2': '0 2px 8px rgba(0,0,0,0.06)',
    '3': '0 4px 16px rgba(0,0,0,0.08)',
    '4': '0 8px 32px rgba(0,0,0,0.12)',
    'focus': '0 0 0 2px rgba(212,175,55,0.22)',
    'primary-glow': '0 4px 16px rgba(212,175,55,0.45)',
  },
},
shortcuts: {
  // 不再用 rounded-md border-gray-200 之类的 slop
  'card':        'bg-surface rounded-lg shadow-2 p-s6',
  'card-lg':     'bg-surface rounded-xl shadow-3 p-s8',
  'btn-primary': 'inline-flex items-center justify-center gap-s2 h-9 px-s5 bg-primary text-white rounded-md text-14 font-medium transition-all hover:bg-primary-hover hover:shadow-primary-glow hover:-translate-y-px active:translate-y-0 disabled:bg-text-3 disabled:cursor-not-allowed disabled:shadow-none disabled:translate-y-0',
  'btn-secondary': 'inline-flex items-center justify-center gap-s2 h-9 px-s5 bg-surface text-text border border-border-2 rounded-md text-14 font-medium transition-all hover:border-primary hover:text-primary',
  'btn-ghost':   'inline-flex items-center justify-center gap-s2 h-8 px-s3 text-text-2 rounded-md text-14 transition-all hover:bg-[rgba(0,0,0,0.04)] hover:text-text',
  'input-default': 'w-full px-s4 py-s3 bg-surface text-text text-14 border border-border-2 rounded-md transition-all placeholder:text-text-3 hover:border-text-3 focus:outline-none focus:border-primary focus:shadow-focus',
  'badge':       'inline-flex items-center gap-s1 px-s3 py-s1 bg-primary-bg text-primary rounded-sm text-12 font-medium',
  'sec-title':   'flex items-center gap-s2 text-15 font-semibold mb-s3 before:content-[\\"\\"] before:w-[3px] before:h-[14px] before:bg-primary before:rounded-[2px]',
},
```

### 方式 C:Scoped CSS + primitive 组件(最干净)

在 `src/components/primitives/` 建一套 `Button.vue` / `Input.vue` / `Card.vue` / `Dialog.vue` / `SidebarItem.vue` / `Badge.vue`,每个用 `<style scoped>` + `var(--*)`,全站都 import 这些。所有页面只用 primitive,不自造样式。

**最终推荐**:三种并行 —— **方式 A(tokens.css)是基础**,**方式 B(UnoCSS 配置)**让 utility class 可用,**方式 C(primitive 组件)**作为重复 UI 的封装。三位一体。

---

## 六、重构已有页面的优先级

当前已有 ugly 的页面(按"用户最先看到"优先级):

| # | 组件 / 页面 | 丑度 | 重构必需 |
|---|---|---|---|
| 1 | `views/login/LoginPage.vue` | 🔴 极丑 | **P0** |
| 2 | `views/login/WorkspaceSelect.vue` | 🔴 | P0 |
| 3 | `components/GlobalHeader.vue` | 🔴 | P0 |
| 4 | `components/SideNav.vue` | 🔴 | P0 |
| 5 | `layouts/AppLayout.vue` | 🟡 | P1 |
| 6 | `views/library/LibraryPage.vue` | 🟡 | P1 |
| 7 | `components/library/LibrarySwitcher.vue` | 🟡 | P1 |
| 8 | `components/library/NewLibraryDialog.vue` | 🟡 | P1 |
| 9 | `components/library/AssetCard.vue` | 🟡 | P1 |
| 10 | `components/library/FolderTree*.vue` | 🟡 | P1 |
| 11 | `components/library/AssetGrid/List/Waterfall.vue` | 🟡 | P2 |
| 12 | `views/ComingSoonPage.vue` | 🟢 | P2 |

**P0** 今天必须全部改完,改完后 Sprint1 Demo 重新跑一遍 `/browse` 对比原型图。**P1** 明天跟 M1-010 一起做。**P2** M1-Sprint2 收尾前。

---

## 七、每次写 UI 的收尾 checklist

写完任何一个 `.vue`,**在 git commit 之前**必须:

- [ ] 搜 `.vue` 里有没有 hardcoded 颜色(`#`、`rgba(`),应该全部走 `var(--*)` 或 UnoCSS token
- [ ] 搜有没有 `rounded-md / rounded-lg` 等歧义 class,改成 `rounded-md`(= `--r-md: 10px`)时必须确认值对齐
- [ ] 搜有没有 `text-gray-[0-9]+`,**一律**禁止,用 `text-text / text-text-2 / text-text-3`
- [ ] 搜有没有 `shadow-sm / shadow-md`,**一律**改成 `shadow-2 / shadow-3`
- [ ] 搜 `focus:` 是否带光晕(`shadow-focus`)
- [ ] hover / disabled / active 三态齐全
- [ ] 跑 `/browse` 打开对应页面和原型图页面做截图对照
- [ ] 跑 `/design-review` 过一遍(必要,不是可选)

全部勾完才能 commit + 写日报。

---

## 八、权威与优先级

- 本文件是**单一事实源**。与计划书冲突时,**本文件为准**
- 与原型图 HTML 冲突时,**以原型图 `:root` 为准**,本文件同步
- 与已有 `uno.config.ts` 冲突时,**改 `uno.config.ts`**(这就是重构的一部分)
- CLAUDE.md §5 F7 新增「禁止自造样式 token」条,引用本文件
- 表单控件(Input / Select / Dropdown / Popover 等)**不在本文件**,见 `collab/design-system/form-primitives.md`(Tier 2,更严格)

---

## 九、Tier 2 · 表单控件顶级规范

**本章是 Tier 1 的补丁,优先级更高**。如果你要写:

- `<input>` / `<textarea>`
- `<select>` / 自造下拉
- 弹出菜单 / 浮层
- Combobox(可搜索下拉)
- DropdownMenu / 右键菜单
- Tooltip / Popover

**必须先读** `collab/design-system/form-primitives.md`,用里面定义的 `AppInput` / `AppSelect` / `AppCombobox` / `AppDropdownMenu` / `AppPopover`,**禁止**:

1. **原生 `<select>`**(Windows 上不可定制,永远 90 年代 Windows 风)
2. **无 leading icon 的输入框**(邮箱 / 密码 / 搜索框必须带 lucide 16px 图标)
3. **无 clear button 的 search input**
4. **无 ⌘K kbd hint 的全局搜索框**
5. **无 inset 微高光**(`--sh-inset`)的输入框
6. **自造浮层**(必须走 Reka UI + Floating UI,避免 overflow 裁剪 / 翻转 / 滚动跟随问题)
7. **无进入动画**(scale + translateY + opacity 150-200ms)
8. **无键盘导航**(↑↓ / Enter / Esc / 首字母跳转)

详细规范 + 完整可粘贴实现代码见 `form-primitives.md`。
