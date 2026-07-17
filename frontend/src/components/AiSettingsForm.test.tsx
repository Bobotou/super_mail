// @vitest-environment jsdom
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { AiSettingsSessionContext } from '../types';
import { AiSettingsForm } from './AiSettingsForm';

describe('AiSettingsForm session isolation', () => {
  afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

  it('ignores a delayed successful save after the session generation changes without relying on abort', async () => {
    let resolveSave: (response: Response) => void = () => undefined;
    const delayedSave = new Promise<Response>(resolve => { resolveSave = resolve; });
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response('csrf-token'))
      .mockReturnValueOnce(delayedSave);
    vi.stubGlobal('fetch', fetchMock);
    const oldContext: AiSettingsSessionContext = { userId: 'user-a', generation: 1, signal: new AbortController().signal };
    const newContext: AiSettingsSessionContext = { userId: 'user-a', generation: 2, signal: new AbortController().signal };
    const onSaved = vi.fn();
    const props = { loadState: { status: 'loaded' } as const, onRetry: vi.fn(), onSaved, onNotice: vi.fn() };
    const { rerender } = render(<AiSettingsForm {...props} settings={{ configured: true, baseUrl: 'https://old.example.com', model: 'old-model', requestTimeoutSeconds: 60, enabled: true }} sessionContext={oldContext} />);
    await waitFor(() => expect((screen.getByLabelText('模型名称') as HTMLInputElement).value).toBe('old-model'));

    await userEvent.click(screen.getByRole('button', { name: '保存配置' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
    rerender(<AiSettingsForm {...props} settings={{ configured: true, baseUrl: 'https://new.example.com', model: 'new-model', requestTimeoutSeconds: 60, enabled: true }} sessionContext={newContext} />);
    resolveSave(new Response(JSON.stringify({ configured: true, baseUrl: 'https://stale.example.com', model: 'stale-model', requestTimeoutSeconds: 60, enabled: true }), { status: 200, headers: { 'Content-Type': 'application/json' } }));

    await waitFor(() => expect((screen.getByLabelText('模型名称') as HTMLInputElement).value).toBe('new-model'));
    expect(onSaved).not.toHaveBeenCalled();
    expect(screen.queryByText('配置已保存。')).toBeNull();
  });

  it('ignores a delayed failed save after the session generation changes', async () => {
    let rejectSave: (error: Error) => void = () => undefined;
    const delayedSave = new Promise<Response>((_, reject) => { rejectSave = reject; });
    const fetchMock = vi.fn().mockResolvedValueOnce(new Response('csrf-token')).mockReturnValueOnce(delayedSave);
    vi.stubGlobal('fetch', fetchMock);
    const oldContext: AiSettingsSessionContext = { userId: 'user-a', generation: 5, signal: new AbortController().signal };
    const newContext: AiSettingsSessionContext = { userId: 'user-a', generation: 6, signal: new AbortController().signal };
    const onSaved = vi.fn();
    const onNotice = vi.fn();
    const props = { loadState: { status: 'loaded' } as const, onRetry: vi.fn(), onSaved, onNotice };
    const { rerender } = render(<AiSettingsForm {...props} settings={{ configured: true, baseUrl: 'https://old.example.com', model: 'old-model', requestTimeoutSeconds: 60, enabled: true }} sessionContext={oldContext} />);
    await waitFor(() => expect((screen.getByLabelText('模型名称') as HTMLInputElement).value).toBe('old-model'));

    await userEvent.click(screen.getByRole('button', { name: '保存配置' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
    rerender(<AiSettingsForm {...props} settings={{ configured: true, baseUrl: 'https://new.example.com', model: 'new-model', requestTimeoutSeconds: 60, enabled: true }} sessionContext={newContext} />);
    rejectSave(new Error('旧会话保存失败'));

    await waitFor(() => expect((screen.getByLabelText('模型名称') as HTMLInputElement).value).toBe('new-model'));
    expect(onSaved).not.toHaveBeenCalled();
    expect(onNotice).not.toHaveBeenCalled();
    expect(screen.queryByText('旧会话保存失败')).toBeNull();
  });
});
