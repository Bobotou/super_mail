import { LoaderCircle, RefreshCw, Settings2, Sparkles, X } from 'lucide-react';
import { sourceTruncatedNotice, type MailSummaryState } from '../mailSummaryState';

type Props = {
  state: MailSummaryState;
  onClose: () => void;
  onRetryCache: () => void;
  onGenerate: () => void;
  onRegenerate: () => void;
  onOpenAiSettings: () => void;
};

const nonempty = (values: string[]) => values.map(value => value.trim()).filter(Boolean);

function SummaryLoading({ label }: { label: string }) {
  return <div className="mail-summary-loading" role="status"><LoaderCircle className="spin" size={19} /><span>{label}</span></div>;
}

export function MailSummaryPanel({ state, onClose, onRetryCache, onGenerate, onRegenerate, onOpenAiSettings }: Props) {
  const summary = state.summary;
  const configurationRequired = state.error?.code === 'AI_NOT_CONFIGURED';
  const keyPoints = summary ? nonempty(summary.keyPoints) : [];
  const importantFacts = summary ? nonempty(summary.importantFacts) : [];
  const risks = summary ? nonempty(summary.risks) : [];
  const actionItems = summary?.actionItems.filter(item => item.task.trim()) ?? [];

  return <aside className="mail-summary-panel" aria-labelledby="mail-summary-title" aria-busy={state.status === 'loading-cache' || state.status === 'generating' || state.status === 'regenerating'}>
    <header className="mail-summary-header"><div><span className="section-kicker">阅读助手</span><h2 id="mail-summary-title"><Sparkles size={18} />AI 总结</h2></div><button className="summary-icon-button" type="button" title="关闭 AI 总结" aria-label="关闭 AI 总结" onClick={onClose}><X size={18} /></button></header>

    {state.status === 'loading-cache' && <SummaryLoading label="正在读取已有总结…" />}

    {state.status === 'error' && <div className="mail-summary-empty"><p>{state.error?.message || '暂时无法读取总结。'}</p><button className="summary-secondary-button" type="button" onClick={onRetryCache}><RefreshCw size={16} />重试加载</button></div>}

    {(state.status === 'empty' || state.status === 'generating') && <div className="mail-summary-empty">
      <span className="summary-empty-mark"><Sparkles size={21} /></span>
      <h3>还没有生成总结</h3>
      <p>需要时再生成，打开邮件不会产生模型调用。</p>
      {configurationRequired && <div className="summary-configuration"><strong>请先保存并启用 AI 配置</strong><button className="summary-secondary-button" type="button" onClick={onOpenAiSettings}><Settings2 size={16} />打开 AI 设置</button></div>}
      <button className="summary-primary-button" type="button" disabled={state.status === 'generating'} onClick={onGenerate}>{state.status === 'generating' ? <><LoaderCircle className="spin" size={16} />正在生成…</> : <><Sparkles size={16} />生成总结</>}</button>
    </div>}

    {summary && (state.status === 'ready' || state.status === 'regenerating') && <div className="mail-summary-content">
      {configurationRequired && <div className="summary-configuration"><strong>请先保存并启用 AI 配置</strong><button className="summary-secondary-button" type="button" onClick={onOpenAiSettings}><Settings2 size={16} />打开 AI 设置</button></div>}
      {summary.overview?.trim() && <section className="summary-section summary-overview"><h3>一句话说明</h3><p>{summary.overview.trim()}</p></section>}
      {keyPoints.length > 0 && <section className="summary-section"><h3>关键要点</h3><ul>{keyPoints.map((point, index) => <li key={`${index}-${point}`}>{point}</li>)}</ul></section>}
      {actionItems.length > 0 && <section className="summary-section summary-actions"><h3>待办事项</h3><div className="summary-table-scroll"><table><thead><tr><th>待办事项</th><th>负责人</th><th>截止时间</th></tr></thead><tbody>{actionItems.map((item, index) => <tr key={`${index}-${item.task}`}><td>{item.task.trim()}</td><td>{item.owner.trim() || '未提及'}</td><td>{item.deadline.trim() || '未提及'}</td></tr>)}</tbody></table></div></section>}
      {importantFacts.length > 0 && <section className="summary-section"><h3>重要信息</h3><ul>{importantFacts.map((fact, index) => <li key={`${index}-${fact}`}>{fact}</li>)}</ul></section>}
      {risks.length > 0 && <section className="summary-section summary-risks"><h3>风险与待确认</h3><ul>{risks.map((risk, index) => <li key={`${index}-${risk}`}>{risk}</li>)}</ul></section>}
      <footer className="mail-summary-footer"><div className="summary-metadata">{summary.model?.trim() && <span>模型：{summary.model.trim()}</span>}{summary.generatedAt && <span>生成于 {new Date(summary.generatedAt).toLocaleString('zh-CN')}</span>}{sourceTruncatedNotice(summary) && <strong>{sourceTruncatedNotice(summary)}</strong>}</div><button className="summary-secondary-button" type="button" disabled={state.status === 'regenerating'} onClick={onRegenerate}>{state.status === 'regenerating' ? <><LoaderCircle className="spin" size={16} />正在重新生成…</> : <><RefreshCw size={16} />重新生成</>}</button></footer>
    </div>}
  </aside>;
}
