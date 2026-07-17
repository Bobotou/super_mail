import { type FormEvent, StrictMode, useCallback, useEffect, useReducer, useRef, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { ApiRequestError, apiErrorMessage, request, requestText } from './api';
import { useAiSettingsLoader } from './aiSettingsLoader';
import type { PolishResponse } from './aiComposeState';
import { initialMailSummaryState, isCurrentMailSummaryRequest, mailSummaryReducer, type MailSummaryError, type MailSummaryRequestIdentity } from './mailSummaryState';
import { SessionRequestState } from './sessionRequestState';
import { AuthScreen } from './components/AuthScreen';
import { type ComposeDraft, type PolishDraft } from './components/ComposePanel';
import { MailboxShell } from './components/MailboxShell';
import type { Account, AiSettingsSessionContext, FolderMode, MailFolder, MailSummaryResponse, MessageDetail, MessageSummary, Session, ToastNotice, ToastVariant } from './types';
import './styles/tokens.css';
import './styles/index.css';
import './styles/auth.css';
import './styles/shell.css';
import './styles/messages.css';
import './styles/panels.css';
import './styles/ai.css';
import './styles/toast.css';

export function App() {
  const [session, setSession] = useState<Session | null>(null);
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [folders, setFolders] = useState<MailFolder[]>([]);
  const [messages, setMessages] = useState<MessageSummary[]>([]);
  const [selected, setSelected] = useState<MessageDetail | null>(null);
  const [accountId, setAccountId] = useState('');
  const [folder, setFolder] = useState<FolderMode>('INBOX');
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [notice, setNotice] = useState<ToastNotice>({ message: '', variant: 'info' });
  const [busy, setBusy] = useState(false);
  const [aiBusy, setAiBusy] = useState(false);
  const [aiSettingsOpenRequest, setAiSettingsOpenRequest] = useState(0);
  const [mailSummaryState, dispatchMailSummary] = useReducer(mailSummaryReducer, initialMailSummaryState);
  const mailSummaryRequestSequenceRef = useRef(0);
  const activeMailSummaryRequestRef = useRef<MailSummaryRequestIdentity | null>(null);
  const sessionRef = useRef<Session | null>(null);
  const requestStateRef = useRef<SessionRequestState | null>(null);
  if (!requestStateRef.current) requestStateRef.current = new SessionRequestState();
  const requestState = requestStateRef.current;

  const showNotice = useCallback((message: string, variant: ToastVariant) => setNotice({ message, variant }), []);
  const clearNotice = useCallback(() => setNotice({ message: '', variant: 'info' }), []);
  const adoptSession = useCallback((current: Session) => {
    const previousIdentity = requestState.currentSession();
    const nextIdentity = requestState.adoptSession(current.userId);
    const identityChanged = !previousIdentity
      || previousIdentity.userId !== nextIdentity.userId
      || previousIdentity.sessionGeneration !== nextIdentity.sessionGeneration;
    sessionRef.current = current;
    if (identityChanged) {
      setAccounts([]);
      setFolders([]);
      setMessages([]);
      setSelected(null);
      setAccountId('');
      setFolder('INBOX');
      activeMailSummaryRequestRef.current = null;
      dispatchMailSummary({ type: 'selected', messageId: null });
    }
    setSession(current);
  }, [requestState]);
  const currentRequestSession = requestState.currentSession();
  const aiSessionContext: AiSettingsSessionContext | null = session && currentRequestSession
    ? { userId: currentRequestSession.userId, generation: currentRequestSession.sessionGeneration, signal: currentRequestSession.signal }
    : null;
  const { settings: aiSettings, loadState: aiSettingsLoad, load: loadAiSettings, applySaved: applySavedAiSettings } = useAiSettingsLoader(aiSessionContext, showNotice);

  const refreshWorkspace = useCallback(async (current: Session) => {
    adoptSession(current);
    const identity = requestState.beginWorkspace();
    let accountList: Account[];
    let folderList: MailFolder[];
    try {
      [accountList, folderList] = await Promise.all([
        request<Account[]>('/api/v1/accounts', { signal: identity.signal }),
        request<MailFolder[]>('/api/v1/folders', { signal: identity.signal }),
      ]);
    } catch (error) {
      if (!requestState.isCurrentWorkspace(identity)) return;
      throw error;
    }
    if (!requestState.isCurrentWorkspace(identity)) return;
    setAccounts(accountList);
    setFolders(folderList);
    setAccountId(currentId => accountList.some(item => item.id === currentId) ? currentId : accountList[0]?.id || '');
  }, [adoptSession, requestState]);

  const loadWorkspace = useCallback(async () => {
    const identity = requestState.beginBootstrap();
    let current: Session;
    try {
      current = await request<Session>('/api/v1/auth/session', { signal: identity.signal });
    } catch (error) {
      if (!requestState.isCurrentBootstrap(identity)) return;
      throw error;
    }
    if (!requestState.isCurrentBootstrap(identity)) return;
    requestState.cancelBootstrap(identity);
    await refreshWorkspace(current);
  }, [refreshWorkspace, requestState]);

  const loadMessages = useCallback(async (targetAccountId = accountId, targetFolder = folder) => {
    if (!targetAccountId || !requestState.currentSession()) {
      requestState.cancelMessageList();
      setMessages([]);
      return;
    }
    const identity = requestState.beginMessageList(targetAccountId, targetFolder);
    try {
      const result = await request<MessageSummary[]>(`/api/v1/messages?folder=${targetFolder}&accountId=${targetAccountId}`, { signal: identity.signal });
      if (requestState.isCurrentMessageList(identity)) setMessages(result);
    } catch (error) {
      if (!requestState.isCurrentMessageList(identity)) return;
      throw error;
    }
  }, [accountId, folder, requestState]);

  useEffect(() => {
    loadWorkspace().catch(() => undefined);
    return () => requestState.cancelBootstrap();
  }, [loadWorkspace, requestState]);
  useEffect(() => {
    if (session) loadMessages().catch(error => showNotice(error instanceof Error ? error.message : '无法加载邮件。', 'error'));
  }, [session, loadMessages, showNotice]);

  const csrfHeaders = async () => ({
    'Content-Type': 'application/json',
    'X-XSRF-TOKEN': await requestText('/api/v1/auth/csrf'),
  });

  const summaryError = (error: unknown, fallback: string): MailSummaryError => ({
    code: error instanceof ApiRequestError ? error.code : 'SUMMARY_REQUEST_FAILED',
    message: apiErrorMessage(error, fallback),
  });

  const beginMailSummaryRequest = (messageId: string): MailSummaryRequestIdentity => {
    const identity = { messageId, requestId: ++mailSummaryRequestSequenceRef.current };
    activeMailSummaryRequestRef.current = identity;
    return identity;
  };

  const selectMailSummaryMessage = (messageId: string | null) => {
    activeMailSummaryRequestRef.current = null;
    dispatchMailSummary({ type: 'selected', messageId });
  };

  const authenticate = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    clearNotice();
    const data = new FormData(event.currentTarget);
    setBusy(true);
    requestState.cancelBootstrap();
    try {
      const authenticatedSession = await request<Session>(`/api/v1/auth/${mode === 'login' ? 'login' : 'register'}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email: data.get('email'), password: data.get('password') }),
      });
      await refreshWorkspace(authenticatedSession);
    } catch (error) {
      showNotice(error instanceof Error ? error.message : '无法完成登录，请稍后重试。', 'error');
    } finally {
      setBusy(false);
    }
  };

  const addAccount = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    clearNotice();
    const form = event.currentTarget;
    const data = new FormData(form);
    setBusy(true);
    try {
      await request<Account>('/api/v1/accounts/imap', {
        method: 'POST',
        headers: await csrfHeaders(),
        body: JSON.stringify(Object.fromEntries(data)),
      });
      form.reset();
      if (sessionRef.current) await refreshWorkspace(sessionRef.current);
      showNotice('邮箱账号已连接。', 'success');
    } catch (error) {
      showNotice(error instanceof Error ? error.message : '无法连接邮箱账号。', 'error');
    } finally {
      setBusy(false);
    }
  };

  const sync = async () => {
    if (!accountId) {
      showNotice('请先连接邮箱账号。', 'error');
      return;
    }
    setBusy(true);
    showNotice('正在同步收件箱...', 'info');
    try {
      const result = await request<{ messageCount: number }>(`/api/v1/accounts/${accountId}/messages/sync`, {
        method: 'POST',
        headers: { 'X-XSRF-TOKEN': await requestText('/api/v1/auth/csrf') },
      });
      setFolder('INBOX');
      setSelected(null);
      selectMailSummaryMessage(null);
      if (folder === 'INBOX') await loadMessages(accountId, 'INBOX');
      showNotice(`已同步 ${result.messageCount} 封邮件。`, 'success');
    } catch (error) {
      showNotice(error instanceof Error ? error.message : '无法同步邮件。', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openMessage = async (messageId: string) => {
    selectMailSummaryMessage(messageId);
    const identity = requestState.beginMessageDetail(messageId);
    setSelected(null);
    try {
      const detail = await request<MessageDetail>(`/api/v1/messages/${messageId}`, { signal: identity.signal });
      if (requestState.isCurrentMessageDetail(identity)) setSelected(detail);
    } catch (error) {
      if (!requestState.isCurrentMessageDetail(identity)) return;
      showNotice(error instanceof Error ? error.message : '无法打开邮件。', 'error');
    }
  };

  const openMailSummary = async (messageId: string) => {
    const identity = beginMailSummaryRequest(messageId);
    dispatchMailSummary({ type: 'opened', ...identity });
    try {
      const response = await request<MailSummaryResponse>(`/api/v1/messages/${messageId}/ai-summary`);
      const current = isCurrentMailSummaryRequest(activeMailSummaryRequestRef.current, identity);
      dispatchMailSummary({ type: 'cache-loaded', ...identity, response });
      if (current) activeMailSummaryRequestRef.current = null;
    } catch (error) {
      const failure = summaryError(error, '无法读取邮件总结，请稍后重试。');
      const current = isCurrentMailSummaryRequest(activeMailSummaryRequestRef.current, identity);
      dispatchMailSummary({ type: 'cache-failed', ...identity, error: failure });
      if (!current) return;
      activeMailSummaryRequestRef.current = null;
      showNotice(failure.message, 'error');
    }
  };

  const closeMailSummary = (messageId: string) => {
    activeMailSummaryRequestRef.current = null;
    dispatchMailSummary({ type: 'closed', messageId });
  };

  const generateMailSummary = async (messageId: string, regenerate: boolean) => {
    const identity = beginMailSummaryRequest(messageId);
    dispatchMailSummary({ type: 'generation-started', ...identity, regenerate });
    try {
      const suffix = regenerate ? '/regenerate' : '';
      const response = await request<MailSummaryResponse>(`/api/v1/messages/${messageId}/ai-summary${suffix}`, {
        method: 'POST',
        headers: await csrfHeaders(),
      });
      const current = isCurrentMailSummaryRequest(activeMailSummaryRequestRef.current, identity);
      dispatchMailSummary({ type: 'generation-succeeded', ...identity, response });
      if (current) activeMailSummaryRequestRef.current = null;
    } catch (error) {
      const failure = summaryError(error, regenerate ? '重新生成总结失败，请稍后重试。' : '生成总结失败，请稍后重试。');
      const current = isCurrentMailSummaryRequest(activeMailSummaryRequestRef.current, identity);
      dispatchMailSummary({ type: 'generation-failed', ...identity, error: failure });
      if (!current) return;
      activeMailSummaryRequestRef.current = null;
      showNotice(failure.message, 'error');
    }
  };

  const sendMail = async (draft: ComposeDraft): Promise<boolean> => {
    if (!accountId) {
      showNotice('请先连接邮箱账号。', 'error');
      return false;
    }
    setBusy(true);
    try {
      await request<MessageSummary>('/api/v1/messages/send', {
        method: 'POST',
        headers: await csrfHeaders(),
        body: JSON.stringify({ accountId, ...draft }),
      });
      setFolder('SENT');
      setSelected(null);
      selectMailSummaryMessage(null);
      showNotice('邮件已发送。', 'success');
      return true;
    } catch (error) {
      showNotice(error instanceof Error ? error.message : '邮件发送失败。', 'error');
      return false;
    } finally {
      setBusy(false);
    }
  };

  const polishMail = async (draft: PolishDraft): Promise<PolishResponse | null> => {
    if (!draft.bodyText.trim()) {
      showNotice('请先填写需要润色的正文。', 'error');
      return null;
    }
    setAiBusy(true);
    try {
      return await request<PolishResponse>('/api/v1/ai/polish', {
        method: 'POST',
        headers: await csrfHeaders(),
        body: JSON.stringify(draft),
      });
    } catch (error) {
      if (error instanceof ApiRequestError && error.code === 'AI_NOT_CONFIGURED') {
        setAiSettingsOpenRequest(current => current + 1);
      }
      showNotice(apiErrorMessage(error, 'AI 润色失败，请稍后重试。'), 'error');
      return null;
    } finally {
      setAiBusy(false);
    }
  };

  const logout = async () => {
    requestState.invalidateSession();
    sessionRef.current = null;
    setSession(null);
    setAccounts([]);
    setFolders([]);
    setAccountId('');
    setSelected(null);
    activeMailSummaryRequestRef.current = null;
    dispatchMailSummary({ type: 'selected', messageId: null });
    setMessages([]);
    try {
      const token = await requestText('/api/v1/auth/csrf');
      await request('/api/v1/auth/logout', { method: 'POST', headers: { 'X-XSRF-TOKEN': token } });
    } catch {
      showNotice('无法退出登录。', 'error');
    }
  };

  if (!session) {
    return <AuthScreen mode={mode} notice={notice.message} busy={busy} onSubmit={authenticate} onToggle={() => setMode(current => current === 'login' ? 'register' : 'login')} />;
  }

  return <MailboxShell
    session={session}
    accounts={accounts}
    folders={folders}
    messages={messages}
    selected={selected}
    accountId={accountId}
    folder={folder}
    busy={busy}
    aiBusy={aiBusy}
    aiSettingsOpenRequest={aiSettingsOpenRequest}
    mailSummaryState={mailSummaryState}
    notice={notice}
    onAccount={id => {
      requestState.cancelMessageList();
      requestState.cancelMessageDetail();
      setMessages([]);
      setAccountId(id);
      setSelected(null);
      selectMailSummaryMessage(null);
    }}
    onFolder={nextFolder => {
      requestState.cancelMessageList();
      requestState.cancelMessageDetail();
      setMessages([]);
      setFolder(nextFolder);
      setSelected(null);
      selectMailSummaryMessage(null);
    }}
    onOpen={openMessage}
    onOpenSummary={openMailSummary}
    onCloseSummary={closeMailSummary}
    onGenerateSummary={messageId => generateMailSummary(messageId, false)}
    onRegenerateSummary={messageId => generateMailSummary(messageId, true)}
    onSync={sync}
    onSend={sendMail}
    onPolish={polishMail}
    onAddAccount={addAccount}
    aiSettings={aiSettings}
    aiSettingsLoad={aiSettingsLoad}
    aiSessionContext={aiSessionContext!}
    onLoadAiSettings={loadAiSettings}
    onAiSettingsSaved={applySavedAiSettings}
    onNotice={showNotice}
    onLogout={logout}
    onClearNotice={clearNotice}
  />;
}

createRoot(document.getElementById('root')!).render(<StrictMode><App /></StrictMode>);
