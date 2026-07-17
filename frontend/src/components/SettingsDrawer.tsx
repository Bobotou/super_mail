import { X } from 'lucide-react';
import { type FormEvent, type KeyboardEvent as ReactKeyboardEvent, type RefObject, useEffect, useRef, useState } from 'react';
import { focusTrapDestination } from '../settingsDrawerState';
import type { AiSettings, AiSettingsLoadState, AiSettingsLoadTrigger, AiSettingsRequestIdentity, AiSettingsSessionContext, SettingsTab, ToastVariant } from '../types';
import { AiSettingsForm } from './AiSettingsForm';

type Props = { open: boolean; initialTab: SettingsTab; accountBusy: boolean; aiSettings: AiSettings | null; aiSettingsLoad: AiSettingsLoadState; aiSessionContext: AiSettingsSessionContext; returnFocusRef: RefObject<HTMLElement | null>; onClose: () => void; onAccountSubmit: (event: FormEvent<HTMLFormElement>) => void; onAiTabOpen: (trigger?: AiSettingsLoadTrigger) => void; onAiSettingsSaved: (settings: AiSettings, requestIdentity: AiSettingsRequestIdentity) => void; onNotice: (message: string, variant: ToastVariant) => void };
const focusableSelector = 'button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), a[href], [tabindex]:not([tabindex="-1"])';
const isVisibleFocusTarget = (element: HTMLElement | null) => {
  if (!element?.isConnected || element.hidden || element.closest('[aria-hidden="true"]')) return false;
  const style = window.getComputedStyle(element);
  return style.display !== 'none' && style.visibility !== 'hidden';
};

export function SettingsDrawer({ open, initialTab, accountBusy, aiSettings, aiSettingsLoad, aiSessionContext, returnFocusRef, onClose, onAccountSubmit, onAiTabOpen, onAiSettingsSaved, onNotice }: Props) {
  const [activeTab, setActiveTab] = useState<SettingsTab>(initialTab);
  const drawerRef = useRef<HTMLElement>(null);
  const closeButtonRef = useRef<HTMLButtonElement>(null);
  const accountsTabRef = useRef<HTMLButtonElement>(null);
  const aiTabRef = useRef<HTMLButtonElement>(null);
  const triggerRef = useRef<HTMLElement | null>(null);
  const onAiTabOpenRef = useRef(onAiTabOpen);
  onAiTabOpenRef.current = onAiTabOpen;

  const activateTab = (tab: SettingsTab, focus = false) => {
    setActiveTab(tab);
    if (focus) (tab === 'accounts' ? accountsTabRef.current : aiTabRef.current)?.focus();
  };
  const handleTabKeyDown = (event: ReactKeyboardEvent<HTMLButtonElement>) => {
    let next: SettingsTab | null = null;
    if (event.key === 'ArrowRight') next = activeTab === 'accounts' ? 'ai' : 'accounts';
    if (event.key === 'ArrowLeft') next = activeTab === 'accounts' ? 'ai' : 'accounts';
    if (event.key === 'Home') next = 'accounts';
    if (event.key === 'End') next = 'ai';
    if (!next) return;
    event.preventDefault();
    activateTab(next, true);
  };

  useEffect(() => { if (open) setActiveTab(initialTab); }, [initialTab, open]);
  useEffect(() => {
    if (!open) return;
    triggerRef.current = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const fallback = returnFocusRef.current;
    const frame = window.requestAnimationFrame(() => closeButtonRef.current?.focus());
    return () => {
      window.cancelAnimationFrame(frame);
      const mobile = window.matchMedia?.('(max-width: 760px)').matches ?? false;
      const target = mobile && isVisibleFocusTarget(fallback) ? fallback : isVisibleFocusTarget(triggerRef.current) ? triggerRef.current : isVisibleFocusTarget(fallback) ? fallback : null;
      target?.focus();
      triggerRef.current = null;
    };
  }, [open, returnFocusRef]);
  useEffect(() => {
    if (!open) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') { event.preventDefault(); onClose(); return; }
      if (event.key !== 'Tab') return;
      const focusable = Array.from(drawerRef.current?.querySelectorAll<HTMLElement>(focusableSelector) || []);
      if (focusable.length === 0) { event.preventDefault(); return; }
      const activeIndex = focusable.indexOf(document.activeElement as HTMLElement);
      const destination = activeIndex < 0 ? 0 : focusTrapDestination(activeIndex, focusable.length, event.shiftKey);
      if (destination === null) return;
      event.preventDefault();
      focusable[destination]?.focus();
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [onClose, open]);
  useEffect(() => { if (open && activeTab === 'ai') onAiTabOpenRef.current('open'); }, [activeTab, open]);

  if (!open) return null;
  return <div className="drawer-layer"><button className="drawer-backdrop" aria-label="关闭设置" tabIndex={-1} onClick={onClose} /><aside ref={drawerRef} className="settings-drawer" role="dialog" aria-modal="true" aria-labelledby="settings-drawer-title">
    <header><div><span className="section-kicker">工作区设置</span><h2 id="settings-drawer-title">设置</h2></div><button ref={closeButtonRef} className="quiet-button" title="关闭" aria-label="关闭设置" onClick={onClose}><X size={19} /></button></header>
    <div className="settings-tabs" role="tablist" aria-label="设置类别"><button ref={accountsTabRef} type="button" id="settings-tab-accounts" role="tab" tabIndex={activeTab === 'accounts' ? 0 : -1} aria-selected={activeTab === 'accounts'} aria-controls="settings-panel-accounts" className={activeTab === 'accounts' ? 'active' : ''} onKeyDown={handleTabKeyDown} onClick={() => activateTab('accounts')}>邮箱账号</button><button ref={aiTabRef} type="button" id="settings-tab-ai" role="tab" tabIndex={activeTab === 'ai' ? 0 : -1} aria-selected={activeTab === 'ai'} aria-controls="settings-panel-ai" className={activeTab === 'ai' ? 'active' : ''} onKeyDown={handleTabKeyDown} onClick={() => activateTab('ai')}>AI 模型</button></div>
    {activeTab === 'accounts' && <section id="settings-panel-accounts" role="tabpanel" aria-labelledby="settings-tab-accounts"><form onSubmit={onAccountSubmit}><fieldset><legend>账号信息</legend><label>邮箱地址<input required name="email" type="email" /></label><label>登录用户名<input required name="username" /></label><label>应用专用密码<input required name="password" type="password" /></label></fieldset><fieldset><legend>服务器配置</legend><label>IMAP 服务器<input required name="imapHost" placeholder="imap.example.com" /></label><label>IMAP 端口<input required name="imapPort" defaultValue="993" /></label><label>SMTP 服务器<input required name="smtpHost" placeholder="smtp.example.com" /></label><label>SMTP 端口<input required name="smtpPort" defaultValue="465" /></label></fieldset><button className="primary" disabled={accountBusy} type="submit">{accountBusy ? '正在连接…' : '连接安全邮箱账号'}</button></form></section>}
    {activeTab === 'ai' && <section id="settings-panel-ai" role="tabpanel" aria-labelledby="settings-tab-ai"><AiSettingsForm settings={aiSettings} loadState={aiSettingsLoad} sessionContext={aiSessionContext} onRetry={() => onAiTabOpenRef.current('retry')} onSaved={onAiSettingsSaved} onNotice={onNotice} /></section>}
  </aside></div>;
}
