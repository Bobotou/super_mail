import { MailOpen, MoreHorizontal, Reply, Sparkles, Star } from 'lucide-react';
import type { MailSummaryState } from '../mailSummaryState';
import type { MessageDetail } from '../types';
import { HtmlMessageBody } from './HtmlMessageBody';
import { MailSummaryPanel } from './MailSummaryPanel';

type Props = {
  message: MessageDetail | null;
  summaryState: MailSummaryState;
  onOpenSummary: (messageId: string) => void;
  onCloseSummary: (messageId: string) => void;
  onGenerateSummary: (messageId: string) => void;
  onRegenerateSummary: (messageId: string) => void;
  onOpenAiSettings: () => void;
};

export function MessageReader({ message, summaryState, onOpenSummary, onCloseSummary, onGenerateSummary, onRegenerateSummary, onOpenAiSettings }: Props) {
  if (!message) return <section className="focus-empty"><div className="empty-seal"><MailOpen size={28} /></div><h2>选择一封邮件开始阅读</h2><p>邮件会在这里以舒适的宽度展开。</p></section>;
  const summaryOpen = summaryState.messageId === message.id && summaryState.status !== 'closed';
  const reader = <article className="reader-view"><header className="reader-header"><div className="reader-actions"><button title="标记星标"><Star size={17} /></button><button title="回复"><Reply size={17} /></button><button className="reader-summary-button" title="AI 总结" aria-label="AI 总结" aria-pressed={summaryOpen} onClick={() => summaryOpen ? onCloseSummary(message.id) : onOpenSummary(message.id)}><Sparkles size={17} /></button><button title="更多操作"><MoreHorizontal size={18} /></button></div><h1>{message.subject || '（无主题）'}</h1><div className="message-meta"><span className="sender-avatar">{message.fromAddress.slice(0, 1).toUpperCase()}</span><div><strong>{message.fromAddress}</strong><span>发送至 {message.toAddresses}</span></div><time>{new Date(message.occurredAt).toLocaleString('zh-CN')}</time></div></header>{message.bodyHtml ? <HtmlMessageBody html={message.bodyHtml} title={message.subject} /> : <div className="reader-body">{message.bodyText}</div>}</article>;
  if (!summaryOpen) return reader;
  return <div className="reader-with-summary">{reader}<MailSummaryPanel state={summaryState} onClose={() => onCloseSummary(message.id)} onRetryCache={() => onOpenSummary(message.id)} onGenerate={() => onGenerateSummary(message.id)} onRegenerate={() => onRegenerateSummary(message.id)} onOpenAiSettings={onOpenAiSettings} /></div>;
}
