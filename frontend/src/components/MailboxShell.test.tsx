// @vitest-environment jsdom
import { cleanup, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { initialMailSummaryState } from '../mailSummaryState';
import { MailboxShell } from './MailboxShell';

const sessionController = new AbortController();
const baseProps = {
  session: { userId: 'user-1', email: 'user@example.com' },
  accounts: [{ id: 'account-1', providerType: 'IMAP_SMTP', email: 'user@example.com', status: 'CONNECTED' }],
  folders: [],
  messages: [],
  selected: null,
  accountId: 'account-1',
  folder: 'INBOX' as const,
  busy: false,
  aiBusy: false,
  aiSettingsOpenRequest: 0,
  mailSummaryState: initialMailSummaryState,
  notice: { message: '邮件发送失败。', variant: 'error' as const },
  aiSettings: null,
  aiSettingsLoad: { status: 'idle' as const },
  aiSessionContext: { userId: 'user-1', generation: 1, signal: sessionController.signal },
  onAccount: vi.fn(),
  onFolder: vi.fn(),
  onOpen: vi.fn(),
  onOpenSummary: vi.fn(),
  onCloseSummary: vi.fn(),
  onGenerateSummary: vi.fn(),
  onRegenerateSummary: vi.fn(),
  onSync: vi.fn(),
  onSend: vi.fn().mockResolvedValue(false),
  onPolish: vi.fn().mockResolvedValue(null),
  onAddAccount: vi.fn(),
  onLoadAiSettings: vi.fn(),
  onAiSettingsSaved: vi.fn(),
  onNotice: vi.fn(),
  onLogout: vi.fn(),
  onClearNotice: vi.fn(),
};

describe('MailboxShell compose dock layout state', () => {
  afterEach(() => { cleanup(); vi.clearAllMocks(); });

  it('marks the workspace while compose is minimized', async () => {
    const { container } = render(<MailboxShell {...baseProps} />);
    const workspace = container.querySelector('main.workspace');

    await userEvent.click(screen.getByRole('button', { name: '写邮件' }));
    expect(workspace?.classList.contains('has-compose-dock')).toBe(false);

    await userEvent.click(screen.getByRole('button', { name: '收件箱' }));
    expect(screen.getByRole('complementary', { name: '正在编辑的草稿' })).toBeTruthy();
    expect(workspace?.classList.contains('has-compose-dock')).toBe(true);
  });

  it('opens a prefilled daily report from the dedicated sidebar action', async () => {
    render(<MailboxShell {...baseProps} />);
    await userEvent.click(screen.getByRole('button', { name: '写日报' }));
    expect((screen.getByRole('textbox', { name: '收件人' }) as HTMLInputElement).value).toBe('986947429@qq.com');
    expect((screen.getByRole('textbox', { name: '主题' }) as HTMLInputElement).value).toMatch(/^技术中心-综合一部-韩明飞-\d{4}\.\d{2}\.\d{2} 日小结$/);
    expect(screen.getByRole('textbox', { name: '邮件正文' }).textContent).toContain('本日完成的工作如下：');
  });

  it('does not replace a dirty draft when replacement is cancelled', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(false);
    render(<MailboxShell {...baseProps} />);
    await userEvent.click(screen.getByRole('button', { name: '写邮件' }));
    await userEvent.type(screen.getByRole('textbox', { name: '主题' }), '未完成邮件');
    await userEvent.click(screen.getByRole('button', { name: '写日报' }));
    expect((screen.getByRole('textbox', { name: '主题' }) as HTMLInputElement).value).toBe('未完成邮件');
  });
});
