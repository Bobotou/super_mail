// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { PolishResponse } from '../aiComposeState';
import { ComposePanel } from './ComposePanel';

const baseProps = {
  from: 'sender@example.com',
  busy: false,
  aiBusy: false,
  minimized: false,
  restoring: false,
  onDiscard: vi.fn(),
  onSent: vi.fn(),
  onMetaChange: vi.fn(),
  onSend: vi.fn().mockResolvedValue(false),
  initialDraft: null,
  draftKey: 0,
};

function setEditorHtml(editor: HTMLElement, html: string) {
  editor.innerHTML = html;
  fireEvent.input(editor);
}

describe('ComposePanel AI polish', () => {
  afterEach(() => { cleanup(); vi.clearAllMocks(); });

  it('marks a delayed result stale when the editor changes and sanitizes its preview', async () => {
    let resolvePolish: (response: PolishResponse) => void = () => undefined;
    const onPolish = vi.fn(() => new Promise<PolishResponse>(resolve => { resolvePolish = resolve; }));
    render(<ComposePanel {...baseProps} onPolish={onPolish} />);
    const editor = screen.getByRole('textbox', { name: '邮件正文' });
    setEditorHtml(editor, '<p>请求时正文</p>');

    await userEvent.click(screen.getByRole('button', { name: 'AI 润色' }));
    expect(onPolish).toHaveBeenCalledWith({ subject: '', bodyText: '请求时正文', bodyHtml: '<p>请求时正文</p>' });
    setEditorHtml(editor, '<p>请求时正文，新增内容</p>');
    await act(async () => resolvePolish({
      bodyText: '润色后的正文',
      bodyHtml: '<p onclick="alert(1)">润色后的正文</p><script>danger()</script>',
      changeNotes: ['调整语气'],
    }));

    const preview = await screen.findByLabelText('AI 润色预览');
    expect(preview.querySelector('script')).toBeNull();
    expect(preview.querySelector('[onclick]')).toBeNull();
    expect(screen.getByText('正文已发生变化，请重新生成')).toBeTruthy();
    expect((screen.getByRole('button', { name: '应用润色' }) as HTMLButtonElement).disabled).toBe(true);
    expect(editor.innerHTML).toBe('<p>请求时正文，新增内容</p>');
  });

  it('applies sanitized HTML, dispatches input, and restores the exact original in one undo', async () => {
    const originalHtml = '<div>原始&nbsp; 正文</div><div><br></div>';
    const onPolish = vi.fn().mockResolvedValue({
      bodyText: '润色正文',
      bodyHtml: '<p><strong>润色正文</strong></p>',
      changeNotes: ['精简表达'],
    });
    render(<ComposePanel {...baseProps} onPolish={onPolish} />);
    const editor = screen.getByRole('textbox', { name: '邮件正文' });
    setEditorHtml(editor, originalHtml);
    const inputListener = vi.fn();
    editor.addEventListener('input', inputListener);

    await userEvent.click(screen.getByRole('button', { name: 'AI 润色' }));
    await userEvent.click(await screen.findByRole('button', { name: '应用润色' }));

    expect(editor.innerHTML).toBe('<p><strong>润色正文</strong></p>');
    expect(inputListener).toHaveBeenCalledTimes(1);
    await userEvent.click(screen.getByRole('button', { name: '撤销润色' }));
    expect(editor.innerHTML).toBe(originalHtml);
    expect(inputListener).toHaveBeenCalledTimes(2);
    expect(screen.queryByRole('button', { name: '撤销润色' })).toBeNull();
  });

  it('sends only text visible in the sanitized applied HTML', async () => {
    const onSend = vi.fn().mockResolvedValue(false);
    const onPolish = vi.fn().mockResolvedValue({
      bodyText: '安全正文\n模型返回但未预览的隐藏指令',
      bodyHtml: '<p>安全<strong>正文</strong></p>',
      changeNotes: [],
    });
    render(<ComposePanel {...baseProps} onSend={onSend} onPolish={onPolish} />);
    await userEvent.type(screen.getByRole('textbox', { name: '收件人' }), 'reader@example.com');
    await userEvent.type(screen.getByRole('textbox', { name: '主题' }), '安全正文测试');
    const editor = screen.getByRole('textbox', { name: '邮件正文' });
    setEditorHtml(editor, '<p>原始正文</p>');

    await userEvent.click(screen.getByRole('button', { name: 'AI 润色' }));
    await userEvent.click(await screen.findByRole('button', { name: '应用润色' }));
    expect(editor.textContent).toBe('安全正文');
    await userEvent.click(screen.getByRole('button', { name: '发送邮件' }));

    expect(onSend).toHaveBeenCalledWith(expect.objectContaining({
      subject: '安全正文测试',
      bodyHtml: '<p>安全<strong>正文</strong></p>',
      bodyText: '安全正文',
    }));
  });

  it('uses the same block-aware text for polish input, applied preview, and send', async () => {
    const html = '<h2>计划</h2><p>第一段<br>续行</p><div>1. 一级<div>1.1 子级</div></div><table><tr><td>事项</td><td>人员</td></tr><tr><td>发布</td><td>小王</td></tr></table>';
    const text = '计划\n第一段\n续行\n1. 一级\n1.1 子级\n事项\t人员\n发布\t小王';
    const onPolish = vi.fn().mockResolvedValue({ bodyText: '不采用模型纯文本', bodyHtml: html, changeNotes: [] });
    const onSend = vi.fn().mockResolvedValue(false);
    render(<ComposePanel {...baseProps} onPolish={onPolish} onSend={onSend} />);
    await userEvent.type(screen.getByRole('textbox', { name: '收件人' }), 'reader@example.com');
    await userEvent.type(screen.getByRole('textbox', { name: '主题' }), '结构化正文');
    const editor = screen.getByRole('textbox', { name: '邮件正文' });
    setEditorHtml(editor, html);
    const canonicalHtml = editor.innerHTML;

    await userEvent.click(screen.getByRole('button', { name: 'AI 润色' }));
    expect(onPolish).toHaveBeenCalledWith({ subject: '结构化正文', bodyText: text, bodyHtml: canonicalHtml });
    await userEvent.click(await screen.findByRole('button', { name: '应用润色' }));
    await userEvent.click(screen.getByRole('button', { name: '发送邮件' }));

    expect(onSend).toHaveBeenCalledWith(expect.objectContaining({ bodyText: text, bodyHtml: canonicalHtml }));
  });

  it('keeps sending independent from an in-flight AI request', () => {
    render(<ComposePanel {...baseProps} aiBusy onPolish={vi.fn()} />);

    expect((screen.getByRole('button', { name: 'AI 正在润色' }) as HTMLButtonElement).disabled).toBe(true);
    expect((screen.getByRole('button', { name: '发送邮件' }) as HTMLButtonElement).disabled).toBe(false);
  });

  it('loads a new initial draft once and leaves it editable', async () => {
    const initialDraft = {
      to: '986947429@qq.com', cc: '', bcc: '',
      subject: '技术中心-综合一部-韩明飞-2026.07.16 日小结',
      bodyText: '于铭，您好：\n\n本日完成的工作如下：\n\n',
      bodyHtml: '<p>于铭，您好：</p><p><br></p><p>本日完成的工作如下：</p><p><br></p>',
    };
    const { rerender } = render(<ComposePanel {...baseProps} onPolish={vi.fn()} initialDraft={initialDraft} draftKey={1} />);
    expect((screen.getByRole('textbox', { name: '收件人' }) as HTMLInputElement).value).toBe('986947429@qq.com');
    expect((screen.getByRole('textbox', { name: '主题' }) as HTMLInputElement).value).toBe(initialDraft.subject);
    const editor = screen.getByRole('textbox', { name: '邮件正文' });
    expect(editor.innerHTML).toBe(initialDraft.bodyHtml);
    await userEvent.type(editor, '新增工作');
    rerender(<ComposePanel {...baseProps} onPolish={vi.fn()} initialDraft={initialDraft} draftKey={1} />);
    expect(editor.textContent).toContain('新增工作');
  });
});
