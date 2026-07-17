// @vitest-environment jsdom
import { StrictMode } from 'react';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

vi.mock('react-dom/client', () => ({ createRoot: () => ({ render: () => undefined }) }));

import { App } from './main';

const occurredAt = '2026-07-16T08:00:00Z';
const account = (id: string, email: string) => ({ id, providerType: 'IMAP', email, status: 'ACTIVE' });
const message = (id: string, accountId: string, folder: 'INBOX' | 'SENT', subject: string) => ({
  id, accountId, folder, subject, occurredAt, isRead: false,
  fromAddress: `${id}@example.com`, toAddresses: 'reader@example.com',
});

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>(resolvePromise => { resolve = resolvePromise; });
  return { promise, resolve };
}

async function settle(settlePromise: () => void) {
  await act(async () => {
    settlePromise();
    await Promise.resolve();
    await new Promise(resolve => window.setTimeout(resolve, 0));
  });
}

describe('App authenticated request isolation', () => {
  afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.clearAllMocks(); });

  it('does not let user A list data write after logout and user B login when fetch ignores abort', async () => {
    const oldList = deferred<Response>();
    let currentUser: 'user-a' | 'user-b' | null = 'user-a';
    const fetchMock = vi.fn((input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input);
      if (path === '/api/v1/auth/session') return Promise.resolve(jsonResponse({ userId: currentUser, email: `${currentUser}@example.com` }));
      if (path === '/api/v1/auth/csrf') return Promise.resolve(new Response('csrf-token'));
      if (path === '/api/v1/auth/logout') { currentUser = null; return Promise.resolve(new Response(null, { status: 204 })); }
      if (path === '/api/v1/auth/login') { currentUser = 'user-b'; return Promise.resolve(jsonResponse({ userId: 'user-b', email: 'user-b@example.com' })); }
      if (path === '/api/v1/accounts') {
        return Promise.resolve(jsonResponse(currentUser === 'user-b' ? [account('account-b', 'b@example.com')] : [account('account-a', 'a@example.com')]));
      }
      if (path === '/api/v1/folders') return Promise.resolve(jsonResponse([]));
      if (path === '/api/v1/ai/settings') return Promise.resolve(jsonResponse({ configured: false }));
      if (path === '/api/v1/messages?folder=INBOX&accountId=account-a') return oldList.promise;
      if (path === '/api/v1/messages?folder=INBOX&accountId=account-b') return Promise.resolve(jsonResponse([message('message-b', 'account-b', 'INBOX', 'B 的当前邮件')]));
      throw new Error(`Unexpected request: ${path} ${init?.method || 'GET'}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<App />);

    await screen.findByRole('button', { name: /a@example.com/ });
    await waitFor(() => expect(fetchMock.mock.calls.some(([path]) => String(path).includes('account-a'))).toBe(true));
    await userEvent.click(screen.getByRole('button', { name: '退出登录' }));
    await userEvent.type(await screen.findByLabelText('邮箱地址'), 'user-b@example.com');
    await userEvent.type(screen.getByLabelText('密码'), 'password-for-b');
    await userEvent.click(screen.getByRole('button', { name: '登录' }));
    expect(await screen.findByRole('button', { name: /B 的当前邮件/ })).toBeTruthy();

    await settle(() => oldList.resolve(jsonResponse([message('message-a', 'account-a', 'INBOX', 'A 的迟到邮件')])));

    expect(screen.getByRole('button', { name: /B 的当前邮件/ })).toBeTruthy();
    expect(screen.queryByRole('button', { name: /A 的迟到邮件/ })).toBeNull();
    for (const [path, init] of fetchMock.mock.calls.filter(([path]) => ['/api/v1/accounts', '/api/v1/folders'].includes(String(path)) || String(path).startsWith('/api/v1/messages?'))) {
      expect(init?.signal, `missing signal for ${String(path)}`).toBeInstanceOf(AbortSignal);
    }
  });

  it('keeps the newest account and folder list when same-session responses resolve out of order', async () => {
    const oldAccountList = deferred<Response>();
    const oldSentList = deferred<Response>();
    let accountARequests = 0;
    const fetchMock = vi.fn((input: RequestInfo | URL) => {
      const path = String(input);
      if (path === '/api/v1/auth/session') return Promise.resolve(jsonResponse({ userId: 'user-a', email: 'user-a@example.com' }));
      if (path === '/api/v1/accounts') return Promise.resolve(jsonResponse([account('account-a', 'a@example.com'), account('account-b', 'b@example.com')]));
      if (path === '/api/v1/folders') return Promise.resolve(jsonResponse([]));
      if (path === '/api/v1/ai/settings') return Promise.resolve(jsonResponse({ configured: false }));
      if (path === '/api/v1/messages?folder=INBOX&accountId=account-a') {
        accountARequests += 1;
        return accountARequests === 1 ? oldAccountList.promise : Promise.resolve(jsonResponse([message('message-a-inbox', 'account-a', 'INBOX', 'A 当前收件箱')]));
      }
      if (path === '/api/v1/messages?folder=INBOX&accountId=account-b') return Promise.resolve(jsonResponse([message('message-b', 'account-b', 'INBOX', 'B 当前邮件')]));
      if (path === '/api/v1/messages?folder=SENT&accountId=account-b') return oldSentList.promise;
      throw new Error(`Unexpected request: ${path}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<App />);

    await userEvent.click(await screen.findByRole('button', { name: /b@example.com/ }));
    expect(await screen.findByRole('button', { name: /B 当前邮件/ })).toBeTruthy();
    await settle(() => oldAccountList.resolve(jsonResponse([message('message-a-old', 'account-a', 'INBOX', 'A 账号迟到列表')])));
    expect(screen.queryByRole('button', { name: /A 账号迟到列表/ })).toBeNull();

    await userEvent.click(screen.getByRole('button', { name: '已发送' }));
    await waitFor(() => expect(fetchMock.mock.calls.some(([path]) => String(path).includes('folder=SENT'))).toBe(true));
    await userEvent.click(screen.getByRole('button', { name: '收件箱' }));
    expect(await screen.findByRole('button', { name: /B 当前邮件/ })).toBeTruthy();
    await settle(() => oldSentList.resolve(jsonResponse([message('message-b-old-sent', 'account-b', 'SENT', '旧已发送迟到列表')])));
    expect(screen.getByRole('button', { name: /B 当前邮件/ })).toBeTruthy();
    expect(screen.queryByRole('button', { name: /旧已发送迟到列表/ })).toBeNull();
  });

  it('keeps the newest message detail when detail responses resolve out of order', async () => {
    const oldDetail = deferred<Response>();
    const summaries = [message('message-a', 'account-a', 'INBOX', '邮件 A'), message('message-b', 'account-a', 'INBOX', '邮件 B')];
    const fetchMock = vi.fn((input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input);
      if (path === '/api/v1/auth/session') return Promise.resolve(jsonResponse({ userId: 'user-a', email: 'user-a@example.com' }));
      if (path === '/api/v1/accounts') return Promise.resolve(jsonResponse([account('account-a', 'a@example.com')]));
      if (path === '/api/v1/folders') return Promise.resolve(jsonResponse([]));
      if (path === '/api/v1/ai/settings') return Promise.resolve(jsonResponse({ configured: false }));
      if (path.startsWith('/api/v1/messages?')) return Promise.resolve(jsonResponse(summaries));
      if (path === '/api/v1/messages/message-a') return oldDetail.promise;
      if (path === '/api/v1/messages/message-b') return Promise.resolve(jsonResponse({ ...summaries[1], bodyText: 'B 的当前正文', bodyHtml: null }));
      throw new Error(`Unexpected request: ${path} ${init?.method || 'GET'}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<App />);

    await userEvent.click(await screen.findByRole('button', { name: /邮件 A/ }));
    await userEvent.click(screen.getAllByRole('button', { name: '展开邮件列表' })[0]);
    await userEvent.click(screen.getByRole('button', { name: /邮件 B/ }));
    expect(await screen.findByRole('heading', { level: 1, name: '邮件 B' })).toBeTruthy();

    await settle(() => oldDetail.resolve(jsonResponse({ ...summaries[0], bodyText: 'A 的迟到正文', bodyHtml: null })));

    expect(screen.getByRole('heading', { level: 1, name: '邮件 B' })).toBeTruthy();
    expect(screen.getByText('B 的当前正文')).toBeTruthy();
    expect(screen.queryByText('A 的迟到正文')).toBeNull();
    const detailCalls = fetchMock.mock.calls.filter(([path]) => /^\/api\/v1\/messages\/message-[ab]$/.test(String(path)));
    expect(detailCalls).toHaveLength(2);
    expect(detailCalls.every(([, init]) => init?.signal instanceof AbortSignal)).toBe(true);
  });

  it('accepts only the latest StrictMode bootstrap and does not start workspace requests for the stale one', async () => {
    const staleSession = deferred<Response>();
    let sessionCalls = 0;
    const fetchMock = vi.fn((input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input);
      if (path === '/api/v1/auth/session') {
        sessionCalls += 1;
        return sessionCalls === 1 ? staleSession.promise : Promise.resolve(jsonResponse({ userId: 'user-a', email: 'user-a@example.com' }));
      }
      if (path === '/api/v1/accounts') return Promise.resolve(jsonResponse([account('account-a', 'a@example.com')]));
      if (path === '/api/v1/folders') return Promise.resolve(jsonResponse([]));
      if (path === '/api/v1/messages?folder=INBOX&accountId=account-a') return Promise.resolve(jsonResponse([]));
      if (path === '/api/v1/ai/settings') return Promise.resolve(jsonResponse({ configured: false }));
      throw new Error(`Unexpected request: ${path} ${init?.method || 'GET'}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<StrictMode><App /></StrictMode>);

    await screen.findByRole('button', { name: /a@example.com/ });
    await settle(() => staleSession.resolve(jsonResponse({ userId: 'user-a', email: 'user-a@example.com' })));

    expect(fetchMock.mock.calls.filter(([path]) => String(path) === '/api/v1/accounts')).toHaveLength(1);
    expect(fetchMock.mock.calls.filter(([path]) => String(path) === '/api/v1/folders')).toHaveLength(1);
    expect(fetchMock.mock.calls.filter(([path]) => String(path) === '/api/v1/auth/session').every(([, init]) => init?.signal instanceof AbortSignal)).toBe(true);
  });

  it('uses session generation when the same user logs out and back in with colliding request ids', async () => {
    const oldGenerationList = deferred<Response>();
    let listRequests = 0;
    const fetchMock = vi.fn((input: RequestInfo | URL) => {
      const path = String(input);
      if (path === '/api/v1/auth/session' || path === '/api/v1/auth/login') return Promise.resolve(jsonResponse({ userId: 'same-user', email: 'same@example.com' }));
      if (path === '/api/v1/auth/csrf') return Promise.resolve(new Response('csrf-token'));
      if (path === '/api/v1/auth/logout') return Promise.resolve(new Response(null, { status: 204 }));
      if (path === '/api/v1/accounts') return Promise.resolve(jsonResponse([account('same-account', 'same@example.com')]));
      if (path === '/api/v1/folders') return Promise.resolve(jsonResponse([]));
      if (path === '/api/v1/ai/settings') return Promise.resolve(jsonResponse({ configured: false }));
      if (path === '/api/v1/messages?folder=INBOX&accountId=same-account') {
        listRequests += 1;
        return listRequests === 1
          ? oldGenerationList.promise
          : Promise.resolve(jsonResponse([message('current-generation', 'same-account', 'INBOX', '当前 generation 邮件')]));
      }
      throw new Error(`Unexpected request: ${path}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<App />);

    await screen.findByRole('button', { name: /same@example.com/ });
    await waitFor(() => expect(listRequests).toBe(1));
    await userEvent.click(screen.getByRole('button', { name: '退出登录' }));
    await userEvent.type(await screen.findByLabelText('邮箱地址'), 'same@example.com');
    await userEvent.type(screen.getByLabelText('密码'), 'same-user-password');
    await userEvent.click(screen.getByRole('button', { name: '登录' }));
    expect(await screen.findByRole('button', { name: /当前 generation 邮件/ })).toBeTruthy();

    await settle(() => oldGenerationList.resolve(jsonResponse([message('stale-generation', 'same-account', 'INBOX', '旧 generation 迟到邮件')])));

    expect(screen.getByRole('button', { name: /当前 generation 邮件/ })).toBeTruthy();
    expect(screen.queryByRole('button', { name: /旧 generation 迟到邮件/ })).toBeNull();
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('uses workspace requestId for consecutive refreshes in one session', async () => {
    const oldAccounts = deferred<Response>();
    const oldFolders = deferred<Response>();
    let accountRequests = 0;
    let folderRequests = 0;
    const fetchMock = vi.fn((input: RequestInfo | URL) => {
      const path = String(input);
      if (path === '/api/v1/auth/session') return Promise.resolve(jsonResponse({ userId: 'same-user', email: 'same@example.com' }));
      if (path === '/api/v1/auth/csrf') return Promise.resolve(new Response('csrf-token'));
      if (path === '/api/v1/accounts/imap') return Promise.resolve(jsonResponse(account('current-account', 'current@example.com')));
      if (path === '/api/v1/accounts') {
        accountRequests += 1;
        return accountRequests === 1 ? oldAccounts.promise : Promise.resolve(jsonResponse([account('current-account', 'current@example.com')]));
      }
      if (path === '/api/v1/folders') {
        folderRequests += 1;
        return folderRequests === 1 ? oldFolders.promise : Promise.resolve(jsonResponse([]));
      }
      if (path.startsWith('/api/v1/messages?')) return Promise.resolve(jsonResponse([]));
      throw new Error(`Unexpected request: ${path}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<App />);

    await userEvent.click(await screen.findByRole('button', { name: '连接邮箱账号' }));
    fireEvent.submit(screen.getByRole('tabpanel').querySelector('form')!);
    expect(await screen.findByRole('button', { name: /current@example.com/ })).toBeTruthy();

    await settle(() => {
      oldAccounts.resolve(jsonResponse([account('stale-account', 'stale@example.com')]));
      oldFolders.resolve(jsonResponse([]));
    });

    expect(screen.getByRole('button', { name: /current@example.com/ })).toBeTruthy();
    expect(screen.queryByRole('button', { name: /stale@example.com/ })).toBeNull();
  });

  it('uses list requestId for consecutive requests with the same generation, account, and folder', async () => {
    const oldList = deferred<Response>();
    let listRequests = 0;
    const fetchMock = vi.fn((input: RequestInfo | URL) => {
      const path = String(input);
      if (path === '/api/v1/auth/session') return Promise.resolve(jsonResponse({ userId: 'same-user', email: 'same@example.com' }));
      if (path === '/api/v1/auth/csrf') return Promise.resolve(new Response('csrf-token'));
      if (path === '/api/v1/accounts/same-account/messages/sync') return Promise.resolve(jsonResponse({ messageCount: 1 }));
      if (path === '/api/v1/accounts') return Promise.resolve(jsonResponse([account('same-account', 'same@example.com')]));
      if (path === '/api/v1/folders') return Promise.resolve(jsonResponse([]));
      if (path === '/api/v1/ai/settings') return Promise.resolve(jsonResponse({ configured: false }));
      if (path === '/api/v1/messages?folder=INBOX&accountId=same-account') {
        listRequests += 1;
        return listRequests === 1
          ? oldList.promise
          : Promise.resolve(jsonResponse([message('current-list', 'same-account', 'INBOX', '当前列表邮件')]));
      }
      throw new Error(`Unexpected request: ${path}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<App />);

    await screen.findByRole('button', { name: /same@example.com/ });
    await waitFor(() => expect(listRequests).toBe(1));
    await userEvent.click(screen.getAllByRole('button', { name: '同步收件箱' })[0]);
    expect(await screen.findByRole('button', { name: /当前列表邮件/ })).toBeTruthy();

    await settle(() => oldList.resolve(jsonResponse({ message: '旧列表错误，不应显示' }, 500)));

    expect(screen.getByRole('button', { name: /当前列表邮件/ })).toBeTruthy();
    expect(screen.queryByRole('alert')).toBeNull();
    expect(screen.getByRole('status').textContent).toContain('已同步 1 封邮件');
  });

  it('uses detail requestId for consecutive requests for the same message', async () => {
    const oldDetail = deferred<Response>();
    const summary = message('same-message', 'same-account', 'INBOX', '同一封邮件');
    let detailRequests = 0;
    const fetchMock = vi.fn((input: RequestInfo | URL) => {
      const path = String(input);
      if (path === '/api/v1/auth/session') return Promise.resolve(jsonResponse({ userId: 'same-user', email: 'same@example.com' }));
      if (path === '/api/v1/accounts') return Promise.resolve(jsonResponse([account('same-account', 'same@example.com')]));
      if (path === '/api/v1/folders') return Promise.resolve(jsonResponse([]));
      if (path === '/api/v1/ai/settings') return Promise.resolve(jsonResponse({ configured: false }));
      if (path.startsWith('/api/v1/messages?')) return Promise.resolve(jsonResponse([summary]));
      if (path === '/api/v1/messages/same-message') {
        detailRequests += 1;
        return detailRequests === 1
          ? oldDetail.promise
          : Promise.resolve(jsonResponse({ ...summary, bodyText: '当前详情正文', bodyHtml: null }));
      }
      throw new Error(`Unexpected request: ${path}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<App />);

    await userEvent.click(await screen.findByRole('button', { name: /同一封邮件/ }));
    await userEvent.click(screen.getAllByRole('button', { name: '展开邮件列表' })[0]);
    await userEvent.click(screen.getByRole('button', { name: /同一封邮件/ }));
    expect(await screen.findByText('当前详情正文')).toBeTruthy();

    await settle(() => oldDetail.resolve(jsonResponse({ ...summary, bodyText: '旧详情迟到正文', bodyHtml: null })));

    expect(screen.getByText('当前详情正文')).toBeTruthy();
    expect(screen.queryByText('旧详情迟到正文')).toBeNull();
    expect(screen.queryByRole('alert')).toBeNull();
  });
});
