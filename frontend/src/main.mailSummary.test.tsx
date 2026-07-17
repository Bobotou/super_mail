// @vitest-environment jsdom
import { act, cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

vi.mock('react-dom/client', () => ({ createRoot: () => ({ render: () => undefined }) }));

import { App } from './main';

const occurredAt = '2026-07-16T08:00:00Z';
const messages = [
  { id: 'message-a', accountId: 'account-a', folder: 'INBOX', fromAddress: 'alice@example.com', toAddresses: 'user@example.com', subject: '项目更新', occurredAt, isRead: false },
  { id: 'message-b', accountId: 'account-a', folder: 'INBOX', fromAddress: 'bob@example.com', toAddresses: 'user@example.com', subject: '合同确认', occurredAt, isRead: true },
];

const emptySummary = {
  generated: false,
  overview: null,
  keyPoints: [],
  actionItems: [],
  importantFacts: [],
  risks: [],
  sourceTruncated: null,
  model: null,
  generatedAt: null,
};

function cachedSummary(overview: string, overrides: Record<string, unknown> = {}) {
  return {
    generated: true,
    overview,
    keyPoints: ['确认上线窗口'],
    actionItems: [{ task: '提交发布清单', owner: '小周', deadline: '周五 18:00' }],
    importantFacts: [],
    risks: [],
    sourceTruncated: false,
    model: 'deepseek-chat',
    generatedAt: '2026-07-16T10:00:00Z',
    ...overrides,
  };
}

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function deferred<T>() {
  let resolve!: (value: T) => void;
  let reject!: (reason?: unknown) => void;
  const promise = new Promise<T>((resolvePromise, rejectPromise) => {
    resolve = resolvePromise;
    reject = rejectPromise;
  });
  return { promise, resolve, reject };
}

async function flushDeferred(settle: () => void) {
  await act(async () => {
    settle();
    await Promise.resolve();
    await new Promise(resolve => window.setTimeout(resolve, 0));
  });
}

type SummaryRoute = (path: string, init?: RequestInit) => Response | Promise<Response>;

function mountApp(summaryRoute: SummaryRoute) {
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const path = String(input);
    if (path === '/api/v1/auth/session') return jsonResponse({ userId: 'user-a', email: 'user@example.com' });
    if (path === '/api/v1/accounts') return jsonResponse([{ id: 'account-a', providerType: 'IMAP', email: 'sender@example.com', status: 'ACTIVE' }]);
    if (path === '/api/v1/folders') return jsonResponse([]);
    if (path.startsWith('/api/v1/messages?')) return jsonResponse(messages);
    if (path === '/api/v1/messages/message-a') return jsonResponse({ ...messages[0], bodyText: '项目正文', bodyHtml: null });
    if (path === '/api/v1/messages/message-b') return jsonResponse({ ...messages[1], bodyText: '合同正文', bodyHtml: null });
    if (path === '/api/v1/auth/csrf') return new Response('summary-csrf-token');
    if (path === '/api/v1/ai/settings') return jsonResponse({ configured: false });
    if (path.includes('/ai-summary')) return summaryRoute(path, init);
    throw new Error(`Unexpected request: ${path}`);
  });
  vi.stubGlobal('fetch', fetchMock);
  render(<App />);
  return fetchMock;
}

async function openMessage(subject = '项目更新') {
  await userEvent.click(await screen.findByRole('button', { name: new RegExp(subject) }));
  await screen.findByRole('heading', { level: 1, name: subject });
}

async function openSummary() {
  await userEvent.click(screen.getByRole('button', { name: 'AI 总结' }));
}

function summaryCalls(fetchMock: ReturnType<typeof vi.fn>) {
  return fetchMock.mock.calls.filter(([path]) => String(path).includes('/ai-summary'));
}

describe('App mail summary integration', () => {
  afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.clearAllMocks(); });

  it('performs GET only on first open and leaves an empty cache explicit', async () => {
    const fetchMock = mountApp(() => jsonResponse(emptySummary));
    await openMessage();
    await openSummary();

    expect(await screen.findByText('还没有生成总结')).toBeTruthy();
    expect(screen.getByRole('button', { name: '生成总结' })).toBeTruthy();
    expect(summaryCalls(fetchMock)).toHaveLength(1);
    expect(summaryCalls(fetchMock)[0][0]).toBe('/api/v1/messages/message-a/ai-summary');
    expect(summaryCalls(fetchMock)[0][1]?.method).toBeUndefined();
  });

  it('generates only after the explicit command and sends CSRF to the base endpoint', async () => {
    let summaryRequest = 0;
    const fetchMock = mountApp((path, init) => {
      summaryRequest += 1;
      if (summaryRequest === 1) return jsonResponse(emptySummary);
      expect(path).toBe('/api/v1/messages/message-a/ai-summary');
      expect(init?.method).toBe('POST');
      const headers = new Headers(init?.headers);
      expect(headers.get('X-XSRF-TOKEN')).toBe('summary-csrf-token');
      return jsonResponse(cachedSummary('首次生成的总结'));
    });
    await openMessage();
    await openSummary();
    await userEvent.click(await screen.findByRole('button', { name: '生成总结' }));

    expect(await screen.findByText('首次生成的总结')).toBeTruthy();
    expect(summaryCalls(fetchMock)).toHaveLength(2);
  });

  it('shows a cached summary directly with nonempty sections and metadata only', async () => {
    const generatedAt = '2026-07-16T10:00:00Z';
    const fetchMock = mountApp(() => jsonResponse(cachedSummary('缓存中的一句话说明', {
      keyPoints: ['关键节点已确认'],
      importantFacts: ['  '],
      risks: [],
      sourceTruncated: true,
      generatedAt,
    })));
    await openMessage();
    await openSummary();

    expect(await screen.findByText('缓存中的一句话说明')).toBeTruthy();
    expect(screen.getByRole('heading', { name: '关键要点' })).toBeTruthy();
    expect(screen.getByRole('columnheader', { name: '待办事项' })).toBeTruthy();
    expect(screen.getByRole('columnheader', { name: '负责人' })).toBeTruthy();
    expect(screen.getByRole('columnheader', { name: '截止时间' })).toBeTruthy();
    expect(screen.queryByRole('heading', { name: '重要信息' })).toBeNull();
    expect(screen.queryByRole('heading', { name: '风险与待确认' })).toBeNull();
    expect(screen.getByText('模型：deepseek-chat')).toBeTruthy();
    expect(screen.getByText(`生成于 ${new Date(generatedAt).toLocaleString('zh-CN')}`)).toBeTruthy();
    expect(screen.getByText('基于部分正文生成')).toBeTruthy();
    expect(summaryCalls(fetchMock)).toHaveLength(1);
    expect(summaryCalls(fetchMock)[0][1]?.method).toBeUndefined();
  });

  it('keeps cached content visible when the regenerate endpoint fails', async () => {
    let summaryRequest = 0;
    const fetchMock = mountApp((path, init) => {
      summaryRequest += 1;
      if (summaryRequest === 1) return jsonResponse(cachedSummary('必须保留的旧总结'));
      expect(path).toBe('/api/v1/messages/message-a/ai-summary/regenerate');
      expect(init?.method).toBe('POST');
      expect(new Headers(init?.headers).get('X-XSRF-TOKEN')).toBe('summary-csrf-token');
      return jsonResponse({ code: 'AI_TIMEOUT', message: 'upstream wording' }, 504);
    });
    await openMessage();
    await openSummary();
    await screen.findByText('必须保留的旧总结');
    await userEvent.click(screen.getByRole('button', { name: '重新生成' }));

    await waitFor(() => expect(screen.getByRole('alert').textContent).toContain('模型响应超时'));
    expect(screen.getByText('必须保留的旧总结')).toBeTruthy();
    expect(summaryCalls(fetchMock)).toHaveLength(2);
  });

  it('ignores the old summary response after switching messages', async () => {
    let resolveOld!: (response: Response) => void;
    const oldResponse = new Promise<Response>(resolve => { resolveOld = resolve; });
    const fetchMock = mountApp(path => {
      if (path.includes('message-a')) return oldResponse;
      return jsonResponse(cachedSummary('合同邮件的新总结'));
    });
    await openMessage('项目更新');
    await openSummary();
    await userEvent.click(screen.getAllByRole('button', { name: '展开邮件列表' })[0]);
    await openMessage('合同确认');
    await openSummary();
    expect(await screen.findByText('合同邮件的新总结')).toBeTruthy();

    await act(async () => {
      resolveOld(jsonResponse(cachedSummary('迟到的项目总结')));
      await oldResponse;
      await new Promise(resolve => window.setTimeout(resolve, 0));
    });
    expect(summaryCalls(fetchMock)).toHaveLength(2);
    expect(screen.getByText('合同邮件的新总结')).toBeTruthy();
    expect(screen.queryByText('迟到的项目总结')).toBeNull();
  });

  it('accepts GET2 when the same message closes and reopens before GET1 resolves', async () => {
    const get1 = deferred<Response>();
    const get2 = deferred<Response>();
    let getCount = 0;
    mountApp((_path, init) => {
      expect(init?.method).toBeUndefined();
      getCount += 1;
      return getCount === 1 ? get1.promise : get2.promise;
    });
    await openMessage();
    await openSummary();
    await userEvent.click(screen.getByRole('button', { name: 'AI 总结' }));
    await openSummary();

    await flushDeferred(() => get1.resolve(jsonResponse(cachedSummary('GET1 迟到缓存'))));
    expect(screen.queryByText('GET1 迟到缓存')).toBeNull();

    await flushDeferred(() => get2.resolve(jsonResponse(cachedSummary('GET2 当前缓存'))));

    expect(screen.getByText('GET2 当前缓存')).toBeTruthy();
    expect(screen.queryByText('GET1 迟到缓存')).toBeNull();
  });

  it('accepts POST2 when the same message closes and reopens before POST1 resolves', async () => {
    const post1 = deferred<Response>();
    const post2 = deferred<Response>();
    let postCount = 0;
    mountApp((_path, init) => {
      if (init?.method !== 'POST') return jsonResponse(emptySummary);
      postCount += 1;
      return postCount === 1 ? post1.promise : post2.promise;
    });
    await openMessage();
    await openSummary();
    await userEvent.click(await screen.findByRole('button', { name: '生成总结' }));
    await userEvent.click(screen.getByRole('button', { name: 'AI 总结' }));
    await openSummary();
    await userEvent.click(await screen.findByRole('button', { name: '生成总结' }));

    await flushDeferred(() => post1.resolve(jsonResponse(cachedSummary('POST1 迟到生成'))));
    expect(screen.queryByText('POST1 迟到生成')).toBeNull();

    await flushDeferred(() => post2.resolve(jsonResponse(cachedSummary('POST2 当前生成'))));

    expect(screen.getByText('POST2 当前生成')).toBeTruthy();
    expect(screen.queryByText('POST1 迟到生成')).toBeNull();
  });

  it('suppresses a late POST failure and Toast after the same message starts a newer operation', async () => {
    const post1 = deferred<Response>();
    let postCount = 0;
    mountApp((_path, init) => {
      if (init?.method !== 'POST') return jsonResponse(emptySummary);
      postCount += 1;
      return postCount === 1 ? post1.promise : jsonResponse(cachedSummary('新一轮生成结果'));
    });
    await openMessage();
    await openSummary();
    await userEvent.click(await screen.findByRole('button', { name: '生成总结' }));
    await userEvent.click(screen.getByRole('button', { name: 'AI 总结' }));
    await openSummary();
    await userEvent.click(await screen.findByRole('button', { name: '生成总结' }));
    expect(await screen.findByText('新一轮生成结果')).toBeTruthy();

    await flushDeferred(() => post1.reject(new Error('旧 POST 失败，不应显示')));

    expect(screen.getByText('新一轮生成结果')).toBeTruthy();
    expect(screen.queryByRole('alert')).toBeNull();
    expect(screen.queryByText('旧 POST 失败，不应显示')).toBeNull();
  });

  it('keeps the panel open and opens AI settings on command for AI_NOT_CONFIGURED', async () => {
    let summaryRequest = 0;
    mountApp(() => {
      summaryRequest += 1;
      return summaryRequest === 1
        ? jsonResponse(emptySummary)
        : jsonResponse({ code: 'AI_NOT_CONFIGURED', message: 'unstable upstream wording' }, 409);
    });
    await openMessage();
    await openSummary();
    await userEvent.click(await screen.findByRole('button', { name: '生成总结' }));

    expect((await screen.findAllByText('请先保存并启用 AI 配置')).length).toBeGreaterThanOrEqual(2);
    await userEvent.click(screen.getByRole('button', { name: '打开 AI 设置' }));
    const aiTab = await screen.findByRole('tab', { name: 'AI 模型' });
    await waitFor(() => expect(aiTab.getAttribute('aria-selected')).toBe('true'));
    expect(screen.getByRole('heading', { name: 'AI 总结' })).toBeTruthy();
  });
});
