import { afterEach, describe, expect, it, vi } from 'vitest';
import { apiErrorMessage, ApiRequestError, request, requestText } from './api';

describe('requestText', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('passes an abort signal to fetch', async () => {
    const signal = new AbortController().signal;
    const fetchMock = vi.fn().mockResolvedValue(new Response('csrf-token'));
    vi.stubGlobal('fetch', fetchMock);

    await requestText('/api/v1/auth/csrf', { signal });

    expect(fetchMock).toHaveBeenCalledWith('/api/v1/auth/csrf', { credentials: 'include', signal });
  });

  it('preserves the backend error code, message, and status', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ code: 'AI_NOT_CONFIGURED', message: '请先保存并启用 AI 配置' }), { status: 400, headers: { 'Content-Type': 'application/json' } })));

    await expect(request('/api/v1/ai/settings/test')).rejects.toMatchObject({
      code: 'AI_NOT_CONFIGURED',
      message: '请先保存并启用 AI 配置',
      status: 400,
    });
  });

  it('maps known AI branches by stable error code', () => {
    expect(apiErrorMessage(new ApiRequestError('AI_RATE_LIMITED', 'upstream wording', 429), 'fallback')).toBe('模型服务请求过于频繁，请稍后重试');
  });
});
