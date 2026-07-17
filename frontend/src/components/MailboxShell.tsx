import { Menu, PanelLeftOpen, RefreshCw } from 'lucide-react';
import { FormEvent, useEffect, useRef, useState } from 'react';
import { composeTransition, type ComposeMode } from '../composeState';
import type { MailSummaryState } from '../mailSummaryState';
import type { Account, AiSettings, AiSettingsLoadState, AiSettingsLoadTrigger, AiSettingsRequestIdentity, AiSettingsSessionContext, FolderMode, MailFolder, MessageDetail, MessageSummary, Session, SettingsTab, ToastNotice, ToastVariant } from '../types';
import { SettingsDrawer } from './SettingsDrawer';
import { ComposeDock } from './ComposeDock';
import { type ComposeDraft, type ComposeDraftMeta, type PolishDraft, ComposePanel } from './ComposePanel';
import type { PolishResponse } from '../aiComposeState';
import { MessageList } from './MessageList';
import { MessageReader } from './MessageReader';
import { Sidebar } from './Sidebar';
import { Toast } from './Toast';
import { createDailyReportDraft } from '../dailyReportTemplate';

type Props = { session: Session; accounts: Account[]; folders: MailFolder[]; messages: MessageSummary[]; selected: MessageDetail | null; accountId: string; folder: FolderMode; busy: boolean; aiBusy: boolean; aiSettingsOpenRequest: number; mailSummaryState: MailSummaryState; notice: ToastNotice; aiSettings: AiSettings | null; aiSettingsLoad: AiSettingsLoadState; aiSessionContext: AiSettingsSessionContext; onAccount: (id: string) => void; onFolder: (folder: FolderMode) => void; onOpen: (id: string) => void; onOpenSummary: (messageId: string) => void; onCloseSummary: (messageId: string) => void; onGenerateSummary: (messageId: string) => void; onRegenerateSummary: (messageId: string) => void; onSync: () => void; onSend: (draft: ComposeDraft) => Promise<boolean>; onPolish: (draft: PolishDraft) => Promise<PolishResponse | null>; onAddAccount: (event: FormEvent<HTMLFormElement>) => void; onLoadAiSettings: (trigger?: AiSettingsLoadTrigger) => void; onAiSettingsSaved: (settings: AiSettings, requestIdentity: AiSettingsRequestIdentity) => void; onNotice: (message: string, variant: ToastVariant) => void; onLogout: () => void; onClearNotice: () => void };

export function MailboxShell(props: Props) {
  const [composeMode, setComposeMode] = useState<ComposeMode>('closed'); const [restoring, setRestoring] = useState(false); const [draftMeta, setDraftMeta] = useState<ComposeDraftMeta>({ subject: '', dirty: false }); const [drawerTab, setDrawerTab] = useState<SettingsTab | null>(null); const [collapsed, setCollapsed] = useState(false); const [mobileMenu, setMobileMenu] = useState(false);
  const mobileMenuButtonRef = useRef<HTMLButtonElement>(null);
  const [initialDraft, setInitialDraft] = useState<ComposeDraft | null>(null);
  const [draftKey, setDraftKey] = useState(0);
  useEffect(() => { if (props.selected || composeMode === 'expanded') setCollapsed(true); }, [props.selected, composeMode]);
  useEffect(() => { if (!restoring) return; const timer = window.setTimeout(() => setRestoring(false), 440); return () => window.clearTimeout(timer); }, [restoring]);
  useEffect(() => { if (props.aiSettingsOpenRequest > 0) { setDrawerTab('ai'); setMobileMenu(false); } }, [props.aiSettingsOpenRequest]);
  const account = props.accounts.find(item => item.id === props.accountId);
  const openMessage = (id: string) => { setComposeMode(mode => composeTransition(mode, 'READ_MESSAGE')); props.onOpen(id); };
  const restoreDraft = () => { setRestoring(true); setComposeMode(mode => composeTransition(mode, 'RESTORE')); };
  const startDraft = (draft: ComposeDraft | null) => {
    if (draftMeta.dirty && !window.confirm('当前草稿尚未完成，确定要丢弃并创建新邮件吗？')) return;
    setInitialDraft(draft);
    setDraftKey(key => key + 1);
    setComposeMode('expanded');
    setRestoring(false);
    setMobileMenu(false);
  };
  const openDraft = () => { if (composeMode === 'minimized') restoreDraft(); else if (composeMode === 'closed') startDraft(null); else setComposeMode(mode => composeTransition(mode, 'OPEN')); setMobileMenu(false); };
  const openDailyReport = () => { startDraft(createDailyReportDraft()); };
  const closeDraft = () => { setRestoring(false); setComposeMode(mode => composeTransition(mode, 'CLOSE')); setDraftMeta({ subject: '', dirty: false }); setInitialDraft(null); };
  const discardDraft = () => { if (draftMeta.dirty && !window.confirm('确定要丢弃这封未完成的草稿吗？')) return; closeDraft(); };
  const onOpenAiSettings = () => { setDrawerTab('ai'); setMobileMenu(false); };
  const openSettings = (tab: SettingsTab) => { if (tab === 'ai') { onOpenAiSettings(); return; } setDrawerTab(tab); setMobileMenu(false); };
  return <main className={`workspace ${collapsed ? 'list-collapsed' : ''} ${composeMode === 'minimized' ? 'has-compose-dock' : ''}`}>
    <div className={mobileMenu ? 'mobile-sidebar open' : 'mobile-sidebar'}><Sidebar accounts={props.accounts} folders={props.folders} accountId={props.accountId} folder={props.folder} onAccount={id => { setComposeMode(mode => composeTransition(mode, 'READ_MESSAGE')); setCollapsed(false); props.onAccount(id); setMobileMenu(false); }} onFolder={folder => { setComposeMode(mode => composeTransition(mode, 'READ_MESSAGE')); setCollapsed(false); props.onFolder(folder); setMobileMenu(false); }} onCompose={openDraft} onDailyReport={openDailyReport} onSettings={openSettings} onLogout={props.onLogout} /></div>
    <header className="workspace-bar"><button ref={mobileMenuButtonRef} className="mobile-menu" title="打开导航" onClick={() => setMobileMenu(!mobileMenu)}><Menu size={19} /></button><div className="workspace-account"><span>{account?.email || '尚未选择邮箱'}</span><small>{props.folder === 'INBOX' ? '收件箱' : '已发送'}</small></div><div className="workspace-tools"><button title="展开邮件列表" onClick={() => setCollapsed(false)}><PanelLeftOpen size={18} /></button><button title="同步收件箱" onClick={props.onSync} disabled={props.busy}><RefreshCw className={props.busy ? 'spin' : ''} size={18} /></button><span className="session-email">{props.session.email}</span></div></header>
    <MessageList messages={props.messages} folder={props.folder} accountReady={Boolean(props.accountId)} selectedId={props.selected?.id} collapsed={collapsed} busy={props.busy} onToggle={() => setCollapsed(!collapsed)} onSync={props.onSync} onOpen={openMessage} />
    <section className="focus-pane"><MessageReader message={props.selected} summaryState={props.mailSummaryState} onOpenSummary={props.onOpenSummary} onCloseSummary={props.onCloseSummary} onGenerateSummary={props.onGenerateSummary} onRegenerateSummary={props.onRegenerateSummary} onOpenAiSettings={onOpenAiSettings} />{composeMode !== 'closed' && <ComposePanel from={account?.email || ''} busy={props.busy} aiBusy={props.aiBusy} minimized={composeMode === 'minimized'} restoring={restoring} initialDraft={initialDraft} draftKey={draftKey} onDiscard={discardDraft} onSent={closeDraft} onMetaChange={setDraftMeta} onSend={props.onSend} onPolish={props.onPolish} />}</section>
    {composeMode === 'minimized' && <ComposeDock subject={draftMeta.subject} onRestore={restoreDraft} onDiscard={discardDraft} />}
    <SettingsDrawer open={drawerTab !== null} initialTab={drawerTab || 'accounts'} accountBusy={props.busy} aiSettings={props.aiSettings} aiSettingsLoad={props.aiSettingsLoad} aiSessionContext={props.aiSessionContext} returnFocusRef={mobileMenuButtonRef} onAiTabOpen={props.onLoadAiSettings} onAiSettingsSaved={props.onAiSettingsSaved} onClose={() => setDrawerTab(null)} onAccountSubmit={props.onAddAccount} onNotice={props.onNotice} />
    <Toast message={props.notice.message} variant={props.notice.variant} busy={props.busy} onClose={props.onClearNotice} />
  </main>;
}
