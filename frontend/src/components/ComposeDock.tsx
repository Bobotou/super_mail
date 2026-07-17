import { MailPlus, Maximize2, Trash2 } from 'lucide-react';

type Props = { subject: string; onRestore: () => void; onDiscard: () => void };

export function ComposeDock({ subject, onRestore, onDiscard }: Props) {
  const label = subject.trim() || '无主题草稿';
  return <aside className="compose-dock" aria-label="正在编辑的草稿">
    <button className="compose-dock-main" onClick={onRestore} title="恢复写信面板">
      <span className="compose-dock-icon"><MailPlus size={17} /></span>
      <span><small>正在写信</small><strong>{label}</strong></span>
    </button>
    <button className="compose-dock-action" onClick={onRestore} title="恢复写信面板"><Maximize2 size={16} /></button>
    <button className="compose-dock-action discard" onClick={onDiscard} title="丢弃草稿"><Trash2 size={16} /></button>
  </aside>;
}
