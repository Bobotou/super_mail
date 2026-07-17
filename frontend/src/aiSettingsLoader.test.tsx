// @vitest-environment jsdom
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useAiSettingsLoader } from './aiSettingsLoader';
import type { AiSettingsSessionContext } from './types';

function Harness({ context, onNotice }: { context: AiSettingsSessionContext; onNotice: (message: string, variant: 'error') => void }) {
  const loader = useAiSettingsLoader(context, onNotice);
  return <><button onClick={() => loader.load('open')}>加载</button><output aria-label="加载状态">{loader.loadState.status}</output><output aria-label="模型">{loader.settings?.model || ''}</output></>;
}

describe('useAiSettingsLoader session isolation', () => {
  afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

  it('ignores a delayed GET response from the previous session even when fetch ignores abort', async () => {
    let resolveGet: (response: Response) => void = () => undefined;
    const delayedGet = new Promise<Response>(resolve => { resolveGet = resolve; });
    const fetchMock = vi.fn().mockReturnValue(delayedGet);
    vi.stubGlobal('fetch', fetchMock);
    const oldContext: AiSettingsSessionContext = { userId: 'user-a', generation: 1, signal: new AbortController().signal };
    const newContext: AiSettingsSessionContext = { userId: 'user-a', generation: 2, signal: new AbortController().signal };
    const onNotice = vi.fn();
    const { rerender } = render(<Harness context={oldContext} onNotice={onNotice} />);

    await userEvent.click(screen.getByRole('button', { name: '加载' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
    rerender(<Harness context={newContext} onNotice={onNotice} />);
    resolveGet(new Response(JSON.stringify({ configured: true, model: 'stale-model' }), { status: 200, headers: { 'Content-Type': 'application/json' } }));

    await waitFor(() => expect(screen.getByLabelText('加载状态').textContent).toBe('idle'));
    expect(screen.getByLabelText('模型').textContent).toBe('');
    expect(onNotice).not.toHaveBeenCalled();
  });
});
