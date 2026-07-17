# 可最小化写信面板 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 写信时可无损切换到邮件阅读，并通过右下角草稿浮条恢复写信面板。

**Architecture:** 使用纯函数状态机管理写信三态，`ComposePanel` 在草稿存在期间保持挂载并通过视觉状态隐藏。独立 `ComposeDock` 展示同步主题并负责恢复与丢弃，`MailboxShell` 编排邮件打开和自动最小化。

**Tech Stack:** React 19、TypeScript、Vitest、CSS 动画、Lucide React

## Global Constraints

- 草稿切换阅读后不得丢失收件人、抄送、密送、主题、正文或富文本格式。
- 收起动效约 520ms，恢复动效约 420ms，仅使用 transform 与 opacity。
- 遵循 prefers-reduced-motion。
- 只允许一个进行中的写信草稿。

---

### Task 1: 写信状态机

**Files:**
- Create: `frontend/src/composeState.ts`
- Create: `frontend/src/composeState.test.ts`
- Modify: `frontend/package.json`

**Interfaces:**
- Produces: `ComposeMode = 'closed' | 'expanded' | 'minimized'`
- Produces: `composeTransition(mode, event): ComposeMode`

- [ ] **Step 1: 写失败测试**

覆盖打开、阅读时最小化、恢复、发送或丢弃后关闭，以及关闭状态阅读不变。

- [ ] **Step 2: 运行测试确认失败**

Run: `npm test -- --run frontend/src/composeState.test.ts`
Expected: FAIL，因为 `composeTransition` 尚不存在。

- [ ] **Step 3: 实现最小状态机**

使用穷举 `switch` 将 `OPEN`、`READ_MESSAGE`、`RESTORE`、`CLOSE` 映射为三态结果。

- [ ] **Step 4: 运行测试确认通过**

Run: `npm test -- --run src/composeState.test.ts`
Expected: PASS。

### Task 2: 草稿元数据与驻留面板

**Files:**
- Modify: `frontend/src/components/ComposePanel.tsx`
- Create: `frontend/src/components/ComposeDock.tsx`

**Interfaces:**
- `ComposePanel` 新增 `mode: 'expanded' | 'minimized'` 与 `onMetaChange(meta)`。
- `ComposeDraftMeta = { subject: string; dirty: boolean }`。
- `ComposeDock` 接收 `subject`、`onRestore`、`onDiscard`。

- [ ] **Step 1: 让 ComposePanel 同步主题和 dirty 状态**

监听表单输入与富文本输入，计算是否存在任何草稿内容；最小化时设置 `aria-hidden` 和 `inert`，但不卸载节点。

- [ ] **Step 2: 创建草稿浮条**

浮条显示“无主题草稿”回退文案、恢复按钮和丢弃按钮，阻止丢弃按钮事件冒泡到恢复操作。

- [ ] **Step 3: 保持发送成功语义**

发送成功调用现有关闭回调，清理草稿；失败时保留完整内容。

### Task 3: 工作区编排与动画

**Files:**
- Modify: `frontend/src/components/MailboxShell.tsx`
- Modify: `frontend/src/styles/panels.css`

**Interfaces:**
- Consumes: `composeTransition`、`ComposeDock`、`ComposeDraftMeta`。

- [ ] **Step 1: 接入三态写信状态**

点击写邮件触发 `OPEN`；点击邮件先触发 `READ_MESSAGE` 再加载详情；点击浮条触发 `RESTORE`；发送或确认丢弃触发 `CLOSE`。

- [ ] **Step 2: 增加连续动效**

完整面板最小化时向右下缩放淡出，浮条延迟淡入上移；恢复执行反向视觉效果。不可见面板禁用 pointer-events。

- [ ] **Step 3: 增加响应式与减少动效规则**

手机浮条使用左右 12px 和底部安全区；`prefers-reduced-motion: reduce` 下取消过渡与动画。

### Task 4: 验收

**Files:**
- Verify: `frontend/src/**`

- [ ] **Step 1: 静态验证**

Run: `npm test -- --run && npm run lint && npm run build`
Expected: 全部通过且无 ESLint 警告。

- [ ] **Step 2: 桌面浏览器验证**

输入收件人、主题和格式化正文，打开一封邮件，确认草稿浮条出现；恢复后字段与 HTML 格式保持。

- [ ] **Step 3: 手机浏览器验证**

在 390x844 视口重复最小化和恢复，确认无横向溢出、浮条不遮挡关键操作。

- [ ] **Step 4: 控制台验证**

确认浏览器 error 日志为空，并保留 `http://localhost:5173` 供用户体验。
