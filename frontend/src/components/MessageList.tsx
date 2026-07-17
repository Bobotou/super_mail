import { ChevronLeft, ChevronRight, Inbox, RefreshCw } from 'lucide-react';
import type { FolderMode, MessageSummary } from '../types';

type Props = { messages: MessageSummary[]; folder: FolderMode; accountReady: boolean; selectedId?: string; collapsed: boolean; busy: boolean; onToggle: () => void; onSync: () => void; onOpen: (id: string) => void };
const formatTime = (value: string) => new Intl.DateTimeFormat('zh-CN', { month: 'numeric', day: 'numeric', hour: '2-digit', minute: '2-digit' }).format(new Date(value));

export function MessageList({ messages, folder, accountReady, selectedId, collapsed, busy, onToggle, onSync, onOpen }: Props) {
  return <section className={`mail-column ${collapsed ? 'collapsed' : ''}`}>
    <header className="mail-column-header"><div><span className="section-kicker">邮件</span><h1>{folder === 'INBOX' ? '收件箱' : '已发送'}</h1></div><div className="header-actions"><button title="同步收件箱" onClick={onSync} disabled={busy}><RefreshCw className={busy ? 'spin' : ''} size={18} /></button><button title={collapsed ? '展开邮件列表' : '收起邮件列表'} onClick={onToggle}>{collapsed ? <ChevronRight size={18} /> : <ChevronLeft size={18} />}</button></div></header>
    {collapsed ? <div className="collapsed-label"><Inbox size={18} /><span>{messages.length}</span></div> : <div className="mail-items">{messages.map(message => <button key={message.id} className={`mail-item ${selectedId === message.id ? 'selected' : ''} ${message.isRead ? '' : 'unread'}`} onClick={() => onOpen(message.id)}><span className="unread-dot" /><span className="mail-sender">{folder === 'INBOX' ? message.fromAddress : message.toAddresses}</span><time>{formatTime(message.occurredAt)}</time><strong>{message.subject || '（无主题）'}</strong><span className="mail-preview">点击查看邮件正文</span></button>)}</div>}
    {!collapsed && messages.length === 0 && <div className="column-empty"><Inbox size={26} /><strong>{accountReady ? '这里还没有邮件' : '还没有连接邮箱'}</strong><p>{accountReady ? '点击右上角同步收件箱。' : '从左下角连接一个邮箱账号。'}</p></div>}
  </section>;
}
