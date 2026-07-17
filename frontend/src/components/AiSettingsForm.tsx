import { CheckCircle2, LoaderCircle, RefreshCw } from 'lucide-react';
import { type FormEvent, useEffect, useRef, useState } from 'react';
import { apiErrorMessage, request, requestText } from '../api';
import { buildAiSettingsPayload, isCurrentAiSettingsRequest, maskedKeyHint, toAiSettingsDraft } from '../aiSettingsState';
import type { AiConnectionTestResult, AiSettings, AiSettingsDraft, AiSettingsLoadState, AiSettingsRequestIdentity, AiSettingsSessionContext, ToastVariant } from '../types';

type Props = { settings: AiSettings | null; loadState: AiSettingsLoadState; sessionContext: AiSettingsSessionContext; onRetry: () => void; onSaved: (settings: AiSettings, requestIdentity: AiSettingsRequestIdentity) => void; onNotice: (message: string, variant: ToastVariant) => void };
const emptyDraft = (): AiSettingsDraft => toAiSettingsDraft({ configured: false });

export function AiSettingsForm({ settings, loadState, sessionContext, onRetry, onSaved, onNotice }: Props) {
  const [draft, setDraft] = useState<AiSettingsDraft>(emptyDraft);
  const [testBusy, setTestBusy] = useState(false);
  const [saveBusy, setSaveBusy] = useState(false);
  const [testSuccess, setTestSuccess] = useState('');
  const [saveSuccess, setSaveSuccess] = useState('');
  const sessionContextRef = useRef(sessionContext);
  sessionContextRef.current = sessionContext;

  useEffect(() => { if (loadState.status === 'loaded') setDraft(toAiSettingsDraft(settings || { configured: false })); }, [loadState.status, settings]);
  useEffect(() => { setTestBusy(false); setSaveBusy(false); setTestSuccess(''); setSaveSuccess(''); }, [sessionContext.generation, sessionContext.userId]);

  const update = <K extends keyof AiSettingsDraft>(key: K, value: AiSettingsDraft[K]) => setDraft(current => ({ ...current, [key]: value }));
  const payloadForRequest = () => {
    try { return buildAiSettingsPayload(draft); } catch (error) { onNotice(apiErrorMessage(error, 'AI 配置填写有误。'), 'error'); return null; }
  };
  const requestIdentity = (context: AiSettingsSessionContext): AiSettingsRequestIdentity => ({ userId: context.userId, generation: context.generation });
  const requestIsCurrent = (context: AiSettingsSessionContext) => !context.signal.aborted && isCurrentAiSettingsRequest(requestIdentity(context), sessionContextRef.current);
  const csrfHeaders = async (signal: AbortSignal) => ({ 'Content-Type': 'application/json', 'X-XSRF-TOKEN': await requestText('/api/v1/auth/csrf', { signal }) });

  const testConnection = async () => {
    const payload = payloadForRequest();
    if (!payload) return;
    const context = sessionContext;
    setTestBusy(true); setTestSuccess('');
    try {
      const result = await request<AiConnectionTestResult>('/api/v1/ai/settings/test', { method: 'POST', headers: await csrfHeaders(context.signal), body: JSON.stringify(payload), signal: context.signal });
      if (!requestIsCurrent(context)) return;
      setTestSuccess(`连接成功：${result.model} · ${result.latencyMs} ms`);
    } catch (error) {
      if (requestIsCurrent(context)) onNotice(apiErrorMessage(error, '无法测试 AI 模型连接。'), 'error');
    } finally { if (requestIsCurrent(context)) setTestBusy(false); }
  };

  const save = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const payload = payloadForRequest();
    if (!payload) return;
    const context = sessionContext;
    setSaveBusy(true); setSaveSuccess('');
    try {
      const saved = await request<AiSettings>('/api/v1/ai/settings', { method: 'PUT', headers: await csrfHeaders(context.signal), body: JSON.stringify(payload), signal: context.signal });
      if (!requestIsCurrent(context)) return;
      onSaved(saved, requestIdentity(context));
      setDraft(toAiSettingsDraft(saved));
      setSaveSuccess('配置已保存。');
    } catch (error) {
      if (requestIsCurrent(context)) onNotice(apiErrorMessage(error, '无法保存 AI 配置。'), 'error');
    } finally { if (requestIsCurrent(context)) setSaveBusy(false); }
  };

  if (loadState.status === 'error') return <div className="ai-settings-error" role="alert"><span>{loadState.error}</span><button className="secondary" type="button" onClick={onRetry}><RefreshCw size={16} />重试</button></div>;
  if (loadState.status !== 'loaded') return <div className="ai-settings-loading"><LoaderCircle className="spin" size={18} />正在加载 AI 配置…</div>;
  const keyPlaceholder = draft.maskedApiKey ? maskedKeyHint(draft) : '请输入 API Key';
  return <form className="ai-settings-form" onSubmit={save}><fieldset><legend>模型服务</legend><label>服务地址<input required type="url" value={draft.baseUrl} placeholder="https://api.example.com" onChange={event => update('baseUrl', event.target.value)} /></label><label>模型名称<input required value={draft.model} placeholder="例如 deepseek-chat" onChange={event => update('model', event.target.value)} /></label><label>API Key<input type="password" value={draft.apiKey} placeholder={keyPlaceholder} autoComplete="new-password" onChange={event => update('apiKey', event.target.value)} /><small>{draft.configured ? '留空将保留当前密钥。' : '首次保存时需要 API Key。'}</small></label></fieldset><fieldset><legend>请求设置</legend><label>请求超时（秒）<input required type="number" min="10" max="180" step="1" value={draft.requestTimeoutSeconds} onChange={event => update('requestTimeoutSeconds', Number(event.target.value))} /></label><label className="ai-enabled"><input type="checkbox" checked={draft.enabled} onChange={event => update('enabled', event.target.checked)} /><span>启用 AI 功能</span></label></fieldset><div className="ai-settings-actions"><button className="secondary" type="button" disabled={testBusy} onClick={testConnection}>{testBusy && <LoaderCircle className="spin" size={16} />}{testBusy ? '正在测试…' : '测试连接'}</button><button className="primary" type="submit" disabled={saveBusy}>{saveBusy && <LoaderCircle className="spin" size={16} />}{saveBusy ? '正在保存…' : '保存配置'}</button></div><div className="ai-settings-feedback" aria-live="polite">{testSuccess && <span><CheckCircle2 size={16} />{testSuccess}</span>}{saveSuccess && <span><CheckCircle2 size={16} />{saveSuccess}</span>}</div></form>;
}
