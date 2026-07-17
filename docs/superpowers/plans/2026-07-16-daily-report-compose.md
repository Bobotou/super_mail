# 日报快捷写信 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 新增独立“写日报”入口，一键创建带当天日期、固定收件人和固定开头的可编辑日报邮件。

**Architecture:** 使用纯前端 `dailyReportTemplate` 模块在点击时生成 `ComposeDraft`，由 `MailboxShell` 管理当前写信实例及模板注入，`ComposePanel` 仅负责把新的初始草稿写入表单一次。沿用现有发送、AI 润色、最小化和草稿丢弃流程，不新增后端接口。

**Tech Stack:** React 19、TypeScript、Vitest、Testing Library、Lucide React

## Global Constraints

- 日报收件人固定为 `986947429@qq.com`。
- 主题格式固定为 `技术中心-综合一部-韩明飞-YYYY.MM.DD 日小结`。
- 日期使用 `Asia/Shanghai`，并在点击“写日报”时计算。
- 正文固定以“于铭，您好：”和“本日完成的工作如下：”开头。
- 现有普通写信、富文本编辑、AI 润色、发送、最小化和恢复行为不得回归。
- 当前目录不是 Git 仓库，实施过程中不执行提交步骤。

---

### Task 1: 日报模板生成器

**Files:**
- Create: `frontend/src/dailyReportTemplate.ts`
- Create: `frontend/src/dailyReportTemplate.test.ts`

**Interfaces:**
- Consumes: `ComposeDraft` 类型。
- Produces: `createDailyReportDraft(now?: Date): ComposeDraft`。

- [ ] **Step 1: 写失败测试**

```ts
import { describe, expect, it } from 'vitest';
import { createDailyReportDraft } from './dailyReportTemplate';

describe('createDailyReportDraft', () => {
  it('creates the fixed daily report template using the Shanghai calendar date', () => {
    expect(createDailyReportDraft(new Date('2026-07-15T16:30:00.000Z'))).toEqual({
      to: '986947429@qq.com',
      cc: '',
      bcc: '',
      subject: '技术中心-综合一部-韩明飞-2026.07.16 日小结',
      bodyText: '于铭，您好：\n\n本日完成的工作如下：\n\n',
      bodyHtml: '<p>于铭，您好：</p><p><br></p><p>本日完成的工作如下：</p><p><br></p>',
    });
  });
});
```

- [ ] **Step 2: 运行测试并确认失败**

Run: `cd frontend && npm test -- --run src/dailyReportTemplate.test.ts`

Expected: FAIL，提示无法解析 `./dailyReportTemplate`。

- [ ] **Step 3: 实现模板生成器**

```ts
import type { ComposeDraft } from './components/ComposePanel';

const dateFormatter = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
});

export function createDailyReportDraft(now = new Date()): ComposeDraft {
  const parts = Object.fromEntries(dateFormatter.formatToParts(now).map(part => [part.type, part.value]));
  const date = `${parts.year}.${parts.month}.${parts.day}`;
  return {
    to: '986947429@qq.com', cc: '', bcc: '',
    subject: `技术中心-综合一部-韩明飞-${date} 日小结`,
    bodyText: '于铭，您好：\n\n本日完成的工作如下：\n\n',
    bodyHtml: '<p>于铭，您好：</p><p><br></p><p>本日完成的工作如下：</p><p><br></p>',
  };
}
```

- [ ] **Step 4: 运行模板测试**

Run: `cd frontend && npm test -- --run src/dailyReportTemplate.test.ts`

Expected: 1 test passed。

---

### Task 2: 写信面板初始草稿注入

**Files:**
- Modify: `frontend/src/components/ComposePanel.tsx`
- Modify: `frontend/src/components/ComposePanel.test.tsx`

**Interfaces:**
- Consumes: `initialDraft: ComposeDraft | null` 和 `draftKey: number`。
- Produces: 每个新 `draftKey` 只注入一次初始表单内容，不覆盖后续用户编辑。

- [ ] **Step 1: 写失败测试**

```tsx
it('loads a new initial draft once and leaves it editable', async () => {
  const initialDraft = {
    to: '986947429@qq.com', cc: '', bcc: '',
    subject: '技术中心-综合一部-韩明飞-2026.07.16 日小结',
    bodyText: '于铭，您好：\n\n本日完成的工作如下：\n\n',
    bodyHtml: '<p>于铭，您好：</p><p><br></p><p>本日完成的工作如下：</p><p><br></p>',
  };
  const { rerender } = render(<ComposePanel {...baseProps} onPolish={vi.fn()} initialDraft={initialDraft} draftKey={1} />);
  expect(screen.getByRole('textbox', { name: '收件人' })).toHaveValue('986947429@qq.com');
  expect(screen.getByRole('textbox', { name: '主题' })).toHaveValue(initialDraft.subject);
  const editor = screen.getByRole('textbox', { name: '邮件正文' });
  expect(editor.innerHTML).toBe(initialDraft.bodyHtml);
  await userEvent.type(editor, '新增工作');
  rerender(<ComposePanel {...baseProps} onPolish={vi.fn()} initialDraft={initialDraft} draftKey={1} />);
  expect(editor.textContent).toContain('新增工作');
});
```

- [ ] **Step 2: 运行测试并确认失败**

Run: `cd frontend && npm test -- --run src/components/ComposePanel.test.tsx`

Expected: FAIL，`ComposePanel` 尚不接受 `initialDraft` 和 `draftKey`。

- [ ] **Step 3: 实现一次性初始化**

为 `Props` 增加：

```ts
initialDraft: ComposeDraft | null;
draftKey: number;
```

在组件中增加初始化 effect：

```ts
useEffect(() => {
  if (!form.current || !editor.current) return;
  const draft = initialDraft ?? { to: '', cc: '', bcc: '', subject: '', bodyText: '', bodyHtml: '' };
  for (const name of ['to', 'cc', 'bcc', 'subject'] as const) {
    const input = form.current.elements.namedItem(name) as HTMLInputElement | null;
    if (input) input.value = draft[name];
  }
  writeEditor({ bodyText: draft.bodyText, bodyHtml: draft.bodyHtml });
  setExpanded(Boolean(draft.cc || draft.bcc));
  setPreview(null);
  setUndoLevel(null);
  onMetaChange({ subject: draft.subject, dirty: Object.values(draft).some(value => value.trim()) });
  editor.current.focus();
}, [draftKey]);
```

同时从 React 导入 `useEffect`，并在现有测试的 `baseProps` 中加入 `initialDraft: null`、`draftKey: 0`。

- [ ] **Step 4: 运行写信面板测试**

Run: `cd frontend && npm test -- --run src/components/ComposePanel.test.tsx`

Expected: 全部通过。

---

### Task 3: 侧栏入口与草稿保护

**Files:**
- Modify: `frontend/src/components/Sidebar.tsx`
- Modify: `frontend/src/components/MailboxShell.tsx`
- Modify: `frontend/src/components/MailboxShell.test.tsx`
- Modify: `frontend/src/styles/shell.css`

**Interfaces:**
- Consumes: `createDailyReportDraft()`、`ComposePanel.initialDraft`、`ComposePanel.draftKey`。
- Produces: 侧栏独立“写日报”按钮及安全创建日报流程。

- [ ] **Step 1: 写失败测试**

在 `MailboxShell.test.tsx` 增加：

```tsx
it('opens a prefilled daily report from the dedicated sidebar action', async () => {
  render(<MailboxShell {...baseProps} />);
  await userEvent.click(screen.getByRole('button', { name: '写日报' }));
  expect(screen.getByRole('textbox', { name: '收件人' })).toHaveValue('986947429@qq.com');
  expect(screen.getByRole('textbox', { name: '主题' })).toHaveValue(
    expect.stringMatching(/^技术中心-综合一部-韩明飞-\d{4}\.\d{2}\.\d{2} 日小结$/),
  );
  expect(screen.getByRole('textbox', { name: '邮件正文' }).textContent)
    .toContain('本日完成的工作如下：');
});

it('does not replace a dirty draft when replacement is cancelled', async () => {
  vi.spyOn(window, 'confirm').mockReturnValue(false);
  render(<MailboxShell {...baseProps} />);
  await userEvent.click(screen.getByRole('button', { name: '写邮件' }));
  await userEvent.type(screen.getByRole('textbox', { name: '主题' }), '未完成邮件');
  await userEvent.click(screen.getByRole('button', { name: '写日报' }));
  expect(screen.getByRole('textbox', { name: '主题' })).toHaveValue('未完成邮件');
});
```

- [ ] **Step 2: 运行测试并确认失败**

Run: `cd frontend && npm test -- --run src/components/MailboxShell.test.tsx`

Expected: FAIL，页面不存在“写日报”按钮。

- [ ] **Step 3: 接入按钮和状态流**

`Sidebar` 增加 `onDailyReport: () => void`，并在“写邮件”下渲染带 `NotebookPen` 图标的按钮：

```tsx
<button className="daily-report-button" onClick={onDailyReport}>
  <NotebookPen size={18} />写日报
</button>
```

`MailboxShell` 增加：

```ts
const [initialDraft, setInitialDraft] = useState<ComposeDraft | null>(null);
const [draftKey, setDraftKey] = useState(0);

const startDraft = (draft: ComposeDraft | null) => {
  if (draftMeta.dirty && !window.confirm('当前草稿尚未完成，确定要丢弃并创建新邮件吗？')) return;
  setInitialDraft(draft);
  setDraftKey(key => key + 1);
  setComposeMode('expanded');
  setRestoring(false);
  setMobileMenu(false);
};
```

普通写信在关闭状态调用 `startDraft(null)`；最小化状态仍恢复原草稿。日报入口调用 `startDraft(createDailyReportDraft())`。向 `ComposePanel` 传入 `initialDraft` 和 `draftKey`，关闭草稿时同时清空 `initialDraft`。

在 `shell.css` 中让 `.compose-button` 和 `.daily-report-button` 共享稳定尺寸，日报按钮使用较轻的纸张背景和边框，与主写信按钮形成清晰层级。

- [ ] **Step 4: 运行工作区测试**

Run: `cd frontend && npm test -- --run src/components/MailboxShell.test.tsx`

Expected: 全部通过。

---

### Task 4: 前端回归验证

**Files:**
- Verify: `frontend/src/**/*.test.ts`
- Verify: `frontend/src/**/*.test.tsx`

**Interfaces:**
- Consumes: Tasks 1-3 的完整日报写信流程。
- Produces: 可构建且无现有测试回归的前端。

- [ ] **Step 1: 运行全量测试**

Run: `cd frontend && npm test -- --run`

Expected: 所有测试通过，0 failed。

- [ ] **Step 2: 运行生产构建**

Run: `cd frontend && npm run build`

Expected: TypeScript 与 Vite 构建成功，退出码 0。

- [ ] **Step 3: 检查关键交互**

在已运行的本地前端验证：点击“写日报”后收件人、主题和正文均已填充；修改正文后最小化并恢复，内容仍保留；点击普通“写邮件”仍创建空白邮件。
