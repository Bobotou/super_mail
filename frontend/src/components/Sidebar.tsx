import { Inbox, LogOut, MailPlus, NotebookPen, Send, Settings, UserRoundPlus } from 'lucide-react';
import type { Account, FolderMode, MailFolder, SettingsTab } from '../types';

type Props = { accounts: Account[]; folders: MailFolder[]; accountId: string; folder: FolderMode; onAccount: (id: string) => void; onFolder: (folder: FolderMode) => void; onCompose: () => void; onDailyReport: () => void; onSettings: (tab: SettingsTab) => void; onLogout: () => void };

export function Sidebar({ accounts, folders, accountId, folder, onAccount, onFolder, onCompose, onDailyReport, onSettings, onLogout }: Props) {
  return <aside className="sidebar">
    <div className="brand"><span className="brand-mark">超</span><span>超级邮箱</span></div>
    <button className="compose-button" onClick={onCompose}><MailPlus size={18} />写邮件</button>
    <button className="daily-report-button" onClick={onDailyReport}><NotebookPen size={18} />写日报</button>
    <nav className="primary-nav" aria-label="邮箱文件夹">
      <button className={folder === 'INBOX' ? 'active' : ''} onClick={() => onFolder('INBOX')}><Inbox size={18} /><span>收件箱</span></button>
      <button className={folder === 'SENT' ? 'active' : ''} onClick={() => onFolder('SENT')}><Send size={18} /><span>已发送</span></button>
      {folders.filter(item => !['INBOX', 'Sent'].includes(item.providerId)).map(item => <button disabled title="该文件夹暂未开放" key={item.id}><span className="folder-dot" /> <span>{item.name}</span></button>)}
    </nav>
    <div className="account-section"><div className="section-label"><span>邮箱账号</span><button title="连接邮箱账号" onClick={() => onSettings('accounts')}><UserRoundPlus size={16} /></button></div>
      <div className="account-list">{accounts.map(account => <button className={account.id === accountId ? 'active' : ''} key={account.id} onClick={() => onAccount(account.id)}><span className="account-avatar">{account.email.slice(0, 1).toUpperCase()}</span><span className="account-email">{account.email}</span><span className="status-dot" /></button>)}</div>
    </div>
    <div className="sidebar-footer"><button onClick={() => onSettings('accounts')}><Settings size={17} />设置</button><button onClick={onLogout}><LogOut size={17} />退出登录</button></div>
  </aside>;
}
