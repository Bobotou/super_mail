# 像素信封发送进度 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在邮件真实发送期间展示像素信封投递进度，成功后短暂停留再关闭，失败时保留草稿供重试。

**Architecture:** `sendProgressState.ts` 提供可测试的进度推进规则，`PixelSendProgress.tsx` 只负责无副作用展示，`ComposePanel` 管理发送生命周期和定时器。保留现有 `onSend(draft): Promise<boolean>` 接口，不修改后端。

**Tech Stack:** React 19、TypeScript、Vitest、Testing Library、CSS animations

## Global Constraints

- 发送等待阶段最大显示 88%，真实请求成功后才显示 100%。
- 成功态展示约 450ms 后调用 `onSent`。
- 失败必须保留收件人、主题和正文，并允许再次发送。
- 发送期间禁止重复提交。
- 全局 `busy` 不能单独触发发送进度。
- 支持 `prefers-reduced-motion: reduce`。

---

### Task 1: 发送进度状态规则

**Files:**
- Create: `frontend/src/sendProgressState.ts`
- Create: `frontend/src/sendProgressState.test.ts`

**Interfaces:**
- Produces: `SendProgressPhase`、`advanceSendingProgress(current: number): number`、`sendProgressCopy(phase)`。

- [ ] **Step 1: 写失败测试**

```ts
expect(advanceSendingProgress(0)).toBeGreaterThan(0);
expect(advanceSendingProgress(87)).toBe(88);
expect(advanceSendingProgress(88)).toBe(88);
expect(sendProgressCopy('success')).toBe('投递成功');
```

- [ ] **Step 2: 运行并确认失败**

Run: `cd frontend && npm test -- --run src/sendProgressState.test.ts`

Expected: FAIL，模块不存在。

- [ ] **Step 3: 实现纯函数**

```ts
export type SendProgressPhase = 'idle' | 'sending' | 'success' | 'error';
export const advanceSendingProgress = (current: number) =>
  Math.min(88, current + Math.max(1, Math.ceil((88 - current) * 0.16)));
export const sendProgressCopy = (phase: SendProgressPhase) => ({
  idle: '', sending: '正在投递邮件…', success: '投递成功', error: '投递失败，请检查后重试',
}[phase]);
```

- [ ] **Step 4: 运行定向测试**

Run: `cd frontend && npm test -- --run src/sendProgressState.test.ts`

Expected: PASS。

---

### Task 2: 像素信封进度组件

**Files:**
- Create: `frontend/src/components/PixelSendProgress.tsx`
- Create: `frontend/src/components/PixelSendProgress.test.tsx`
- Modify: `frontend/src/styles/panels.css`

**Interfaces:**
- Consumes: `{ phase: Exclude<SendProgressPhase, 'idle'>; progress: number }`。
- Produces: `role="status"` 的像素信封分段轨道。

- [ ] **Step 1: 写失败测试**

```tsx
render(<PixelSendProgress phase="sending" progress={62} />);
expect(screen.getByRole('status')).toHaveTextContent('正在投递邮件');
expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '62');
```

- [ ] **Step 2: 运行并确认失败**

Run: `cd frontend && npm test -- --run src/components/PixelSendProgress.test.tsx`

Expected: FAIL，组件不存在。

- [ ] **Step 3: 实现组件和样式**

组件渲染状态文案、百分比、分段填充轨道和 CSS 像素信封；轨道使用 `--send-progress` 自定义属性定位填充与信封。`error` 使用陶土红，`success` 使用松绿色。CSS 添加小幅上下跳动和分段步进动画，并在减少动态效果媒体查询中关闭动画与 transition。

- [ ] **Step 4: 运行组件测试**

Run: `cd frontend && npm test -- --run src/components/PixelSendProgress.test.tsx`

Expected: PASS。

---

### Task 3: 写信发送生命周期接入

**Files:**
- Modify: `frontend/src/components/ComposePanel.tsx`
- Modify: `frontend/src/components/ComposePanel.test.tsx`

**Interfaces:**
- Consumes: `advanceSendingProgress`、`PixelSendProgress`、现有 `onSend`。
- Produces: `idle → sending → success/error` 生命周期。

- [ ] **Step 1: 写失败测试**

使用 fake timers 验证：发送 Promise 未完成时显示进度且不会调用第二次 `onSend`；成功后显示 100%，推进 450ms 才调用 `onSent`；失败后输入值与正文不变并重新启用发送按钮。

- [ ] **Step 2: 运行并确认失败**

Run: `cd frontend && npm test -- --run src/components/ComposePanel.test.tsx`

Expected: FAIL，当前没有发送进度状态。

- [ ] **Step 3: 实现发送状态**

在 `ComposePanel` 中增加局部 `sendPhase` 和 `sendProgress`。提交时设置为 `sending`，以约 220ms 间隔调用 `advanceSendingProgress`；Promise 返回 `true` 时清除推进定时器、设置 100 和 `success`，450ms 后调用 `onSent`；返回 `false` 时设置 `error` 并保留表单。发送按钮禁用条件加入 `sendPhase === 'sending' || sendPhase === 'success'`，进度组件只在非 `idle` 状态渲染。组件卸载时清理全部定时器。

- [ ] **Step 4: 运行写信面板测试**

Run: `cd frontend && npm test -- --run src/components/ComposePanel.test.tsx`

Expected: PASS。

---

### Task 4: 单次回归验证

- [ ] **Step 1: 运行涉及改动的测试**

Run: `cd frontend && npm test -- --run src/sendProgressState.test.ts src/components/PixelSendProgress.test.tsx src/components/ComposePanel.test.tsx`

Expected: 0 failed。

- [ ] **Step 2: 运行生产构建**

Run: `cd frontend && npm run build`

Expected: 退出码 0。
