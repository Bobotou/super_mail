// @vitest-environment jsdom
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { type FormEvent, useRef, useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AiSettingsLoadState, AiSettingsLoadTrigger } from '../types';
import { SettingsDrawer } from './SettingsDrawer';

const controller = new AbortController();
const baseProps = {
  open: true,
  accountBusy: false,
  aiSettings: null,
  aiSessionContext: { userId: 'user-a', generation: 1, signal: controller.signal },
  returnFocusRef: { current: null },
  onClose: vi.fn(),
  onAccountSubmit: (event: FormEvent<HTMLFormElement>) => event.preventDefault(),
  onAiSettingsSaved: vi.fn(),
  onNotice: vi.fn(),
};

function mockViewport(mobile: boolean) {
  window.matchMedia = vi.fn().mockImplementation((query: string) => ({
    matches: mobile && query === '(max-width: 760px)',
    media: query,
    onchange: null,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    addListener: vi.fn(),
    removeListener: vi.fn(),
    dispatchEvent: vi.fn(),
  }));
}

describe('SettingsDrawer', () => {
  beforeEach(() => {
    window.requestAnimationFrame = callback => window.setTimeout(callback, 0);
    window.cancelAnimationFrame = handle => window.clearTimeout(handle);
    mockViewport(false);
  });
  afterEach(() => { cleanup(); vi.clearAllMocks(); vi.unstubAllGlobals(); });

  it('does not repeat a failed AI load until the user clicks retry', async () => {
    const fetchMock = vi.fn()
      .mockRejectedValueOnce(new Error('加载失败'))
      .mockResolvedValueOnce(new Response(JSON.stringify({ configured: false }), { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);
    function Harness() {
      const [loadState, setLoadState] = useState<AiSettingsLoadState>({ status: 'idle' });
      const onAiTabOpen = (trigger: AiSettingsLoadTrigger = 'open') => {
        if (loadState.status === 'loading' || loadState.status === 'loaded' || (loadState.status === 'error' && trigger !== 'retry')) return;
        setLoadState({ status: 'loading' });
        void fetch('/api/v1/ai/settings').then(() => setLoadState({ status: 'loaded' })).catch(error => setLoadState({ status: 'error', error: error.message }));
      };
      return <SettingsDrawer {...baseProps} initialTab="ai" aiSettingsLoad={loadState} onAiTabOpen={onAiTabOpen} />;
    }

    render(<Harness />);
    expect((await screen.findByRole('alert')).textContent).toContain('加载失败');
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock).toHaveBeenLastCalledWith('/api/v1/ai/settings');

    await userEvent.click(screen.getByRole('button', { name: '重试' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
  });

  it('traps focus and restores mobile focus to the visible fallback', async () => {
    mockViewport(true);
    function Harness() {
      const [open, setOpen] = useState(false);
      const fallbackRef = useRef<HTMLButtonElement>(null);
      return <><button onClick={() => setOpen(true)}>侧栏设置</button><button ref={fallbackRef}>移动菜单</button><SettingsDrawer {...baseProps} open={open} initialTab="accounts" aiSettingsLoad={{ status: 'idle' }} onAiTabOpen={() => undefined} onClose={() => setOpen(false)} returnFocusRef={fallbackRef} /></>;
    }

    render(<Harness />);
    await userEvent.click(screen.getByRole('button', { name: '侧栏设置' }));
    const close = await screen.findByTitle('关闭');
    await waitFor(() => expect(document.activeElement).toBe(close));

    const lastControl = screen.getByRole('button', { name: '连接安全邮箱账号' });
    lastControl.focus();
    await userEvent.tab();
    expect(document.activeElement).toBe(close);

    await userEvent.click(close);
    await waitFor(() => expect(document.activeElement).toBe(screen.getByRole('button', { name: '移动菜单' })));
  });

  it('restores desktop focus to the original visible trigger', async () => {
    function Harness() {
      const [open, setOpen] = useState(false);
      const fallbackRef = useRef<HTMLButtonElement>(null);
      return <><button onClick={() => setOpen(true)}>桌面设置</button><button ref={fallbackRef}>移动菜单</button><SettingsDrawer {...baseProps} open={open} initialTab="accounts" aiSettingsLoad={{ status: 'idle' }} onAiTabOpen={() => undefined} onClose={() => setOpen(false)} returnFocusRef={fallbackRef} /></>;
    }

    render(<Harness />);
    const trigger = screen.getByRole('button', { name: '桌面设置' });
    await userEvent.click(trigger);
    await userEvent.click(await screen.findByTitle('关闭'));

    await waitFor(() => expect(document.activeElement).toBe(trigger));
  });

  it('supports roving tab focus with arrow, Home, and End keys', async () => {
    render(<SettingsDrawer {...baseProps} initialTab="accounts" aiSettingsLoad={{ status: 'idle' }} onAiTabOpen={() => undefined} />);
    const accountsTab = screen.getByRole('tab', { name: '邮箱账号' });
    const aiTab = screen.getByRole('tab', { name: 'AI 模型' });

    expect(accountsTab.tabIndex).toBe(0);
    expect(aiTab.tabIndex).toBe(-1);
    await waitFor(() => expect(document.activeElement).toBe(screen.getByTitle('关闭')));
    accountsTab.focus();
    await userEvent.keyboard('{ArrowRight}');
    expect(document.activeElement).toBe(aiTab);
    expect(aiTab.getAttribute('aria-selected')).toBe('true');
    expect(aiTab.tabIndex).toBe(0);
    expect(accountsTab.tabIndex).toBe(-1);

    await userEvent.keyboard('{Home}');
    expect(document.activeElement).toBe(accountsTab);
    await userEvent.keyboard('{End}');
    expect(document.activeElement).toBe(aiTab);
    await userEvent.keyboard('{ArrowLeft}');
    expect(document.activeElement).toBe(accountsTab);
  });
});
