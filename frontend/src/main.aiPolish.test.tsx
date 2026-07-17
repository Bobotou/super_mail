// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

vi.mock('react-dom/client', () => ({ createRoot: () => ({ render: () => undefined }) }));

import { App } from './main';

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

describe('App AI polish guidance', () => {
  afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.clearAllMocks(); });

  it('preserves the draft and opens the AI settings tab for stable AI_NOT_CONFIGURED errors', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input);
      if (path === '/api/v1/auth/session') return jsonResponse({ userId: 'user-a', email: 'user@example.com' });
      if (path === '/api/v1/accounts') return jsonResponse([{ id: 'account-a', providerType: 'IMAP', email: 'sender@example.com', status: 'ACTIVE' }]);
      if (path === '/api/v1/folders') return jsonResponse([]);
      if (path.startsWith('/api/v1/messages?')) return jsonResponse([]);
      if (path === '/api/v1/auth/csrf') return new Response('csrf-token');
      if (path === '/api/v1/ai/polish' && init?.method === 'POST') return jsonResponse({ code: 'AI_NOT_CONFIGURED', message: 'upstream wording must not drive behavior' }, 409);
      if (path === '/api/v1/ai/settings') return jsonResponse({ configured: false });
      throw new Error(`Unexpected request: ${path}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<App />);

    await userEvent.click(await screen.findByRole('button', { name: '写邮件' }));
    const editor = screen.getByRole('textbox', { name: '邮件正文' });
    editor.innerHTML = '<p>不能丢失的草稿</p>';
    fireEvent.input(editor);
    await userEvent.type(screen.getByRole('textbox', { name: '主题' }), '季度复盘');
    await userEvent.click(screen.getByRole('button', { name: 'AI 润色' }));

    const aiTab = await screen.findByRole('tab', { name: 'AI 模型' });
    await waitFor(() => expect(aiTab.getAttribute('aria-selected')).toBe('true'));
    expect(editor.innerHTML).toBe('<p>不能丢失的草稿</p>');
    await waitFor(() => expect(screen.getByRole('alert').textContent).toContain('请先保存并启用 AI 配置'));
    const polishCall = fetchMock.mock.calls.find(([path, init]) => String(path) === '/api/v1/ai/polish' && init?.method === 'POST');
    expect(polishCall).toBeTruthy();
    const [, polishInit] = polishCall!;
    expect(JSON.parse(String(polishInit?.body))).toEqual({
      subject: '季度复盘',
      bodyText: '不能丢失的草稿',
      bodyHtml: '<p>不能丢失的草稿</p>',
    });
    const headers = new Headers(polishInit?.headers);
    expect(headers.get('Content-Type')).toBe('application/json');
    expect(headers.get('X-XSRF-TOKEN')).toBe('csrf-token');
  });
});
