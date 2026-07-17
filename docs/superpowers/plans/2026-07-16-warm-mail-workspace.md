# 温暖邮件工作台 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 将前端重构为温暖浅色、高密度、响应式的可用邮件工作台。

**Architecture:** 将单个 `main.tsx` 拆分为 API、页面组件、通用提示和模块化样式。`MailboxShell` 持有已存在的会话与邮件数据流，子组件只接收数据和回调，不直接处理 CSRF 或网络协议。

**Tech Stack:** React 19、TypeScript、Vite、Lucide React、CSS variables。

## Global Constraints

- 保持现有登录、账号连接、同步、阅读 API 合约不变；发送 API 增加抄送、密送和 HTML 正文。
- 使用深森林绿导航和温暖象牙白工作区；不使用渐变背景或嵌套卡片。
- 所有用户可见文本使用中文，所有图标按钮都有中文 `title`。
- 桌面、平板和手机不得出现横向溢出或隐藏关键操作。

---

### Task 1: 拆分 API 与认证页面

**Files:**
- Create: `frontend/src/api.ts`
- Create: `frontend/src/components/AuthScreen.tsx`
- Create: `frontend/src/styles/tokens.css`
- Create: `frontend/src/styles/auth.css`
- Modify: `frontend/src/main.tsx`
- Modify: `frontend/src/styles/index.css`

**Interfaces:**
- Produces: `request<T>`, `requestText`, `AuthScreen`。
- Consumes: 现有认证 API。

- [ ] 写出 `AuthScreen` 的登录、注册、错误与提交中状态。
- [ ] 将请求解析和 CSRF 文本读取移入 `api.ts`。
- [ ] 以 CSS 变量定义颜色、间距、字体、边界和焦点环。
- [ ] 在 `main.tsx` 仅保留根渲染与页面状态切换。
- [ ] 运行 `cd frontend && npm run build && npm run lint`。

### Task 2: 建立邮件工作台骨架与导航

**Files:**
- Create: `frontend/src/components/Sidebar.tsx`
- Create: `frontend/src/components/MailboxShell.tsx`
- Create: `frontend/src/components/Toast.tsx`
- Create: `frontend/src/styles/shell.css`
- Modify: `frontend/src/main.tsx`

**Interfaces:**
- Produces: 可接收账号、文件夹、当前文件夹与回调的 `MailboxShell`。
- Consumes: Task 1 API 模块。

- [ ] 实现 216px 桌面导航、账号切换、写邮件、同步入口与禁用文件夹提示。
- [ ] 实现 360px 可收起邮件工作栏；打开邮件后内容区默认占据主视觉。
- [ ] 实现统一通知组件，支持成功、错误、进行中及关闭。
- [ ] 让中栏和主栏使用独立滚动区域，标题固定。
- [ ] 添加键盘焦点、悬停和禁用状态。
- [ ] 运行前端构建与 lint。

### Task 3: 邮件列表与阅读器

**Files:**
- Create: `frontend/src/components/MessageList.tsx`
- Create: `frontend/src/components/MessageReader.tsx`
- Create: `frontend/src/styles/messages.css`
- Modify: `frontend/src/components/MailboxShell.tsx`

**Interfaces:**
- Produces: `MessageList` 和 `MessageReader`。
- Consumes: `MessageSummary`、`MessageDetail` 与打开邮件回调。

- [ ] 邮件行展示发件人、主题、摘要、时间、未读与选中状态。
- [ ] 阅读器展示清晰邮件头、正文和关闭操作。
- [ ] 提供无账号、无邮件、加载和错误状态。
- [ ] 防止长主题、地址和正文破坏布局。
- [ ] 运行前端构建与 lint。

### Task 4: 写信和账号连接抽屉

**Files:**
- Create: `frontend/src/components/ComposePanel.tsx`
- Create: `frontend/src/components/AccountDrawer.tsx`
- Create: `frontend/src/styles/panels.css`
- Modify: `frontend/src/components/MailboxShell.tsx`

**Interfaces:**
- Produces: `ComposePanel`、`AccountDrawer`。
- Consumes: 发送、连接账号和关闭回调。

- [ ] 写信主栏包含账号提示、可展开抄送/密送、常用富文本工具栏、发送状态和未发送确认。
- [ ] 账号连接移入带遮罩的右侧抽屉，并区分基础身份与服务器字段。
- [ ] 成功发送后切换已发送，失败保留草稿。
- [ ] 实现 Escape 关闭和移动端全屏面板。
- [ ] 运行前端构建与 lint。

### Task 5: 响应式视觉验收

**Files:**
- Modify: `frontend/src/styles/shell.css`
- Modify: `frontend/src/styles/messages.css`
- Modify: `frontend/src/styles/panels.css`
- Modify: `README.md`

- [ ] 在 1440px、1024px、390px 宽度检查导航、列表、阅读和写信流程。
- [ ] 小于 760px 时实现单栏页面栈和返回控制，不隐藏操作。
- [ ] 更新 README 的界面能力说明与邮件功能限制。
- [ ] 运行 `cd backend && mvn -q test && cd ../frontend && npm run build && npm run lint`。
