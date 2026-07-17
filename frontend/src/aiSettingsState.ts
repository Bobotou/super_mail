import type { AiSettings, AiSettingsDraft, AiSettingsLoadState, AiSettingsLoadTrigger, AiSettingsRequestIdentity } from './types';

export type AiSettingsPayload = { baseUrl: string; model: string; apiKey?: string; requestTimeoutSeconds: number; enabled: boolean };
export type AiSettingsLoadAction = { type: 'started' } | { type: 'succeeded' } | { type: 'failed'; error: string } | { type: 'reset' };

export function nextAiSettingsLoadState(_state: AiSettingsLoadState, action: AiSettingsLoadAction): AiSettingsLoadState {
  if (action.type === 'started') return { status: 'loading' };
  if (action.type === 'succeeded') return { status: 'loaded' };
  if (action.type === 'failed') return { status: 'error', error: action.error };
  return { status: 'idle' };
}

export function canStartAiSettingsLoad(state: AiSettingsLoadState, trigger: AiSettingsLoadTrigger): boolean {
  return state.status === 'idle' || (state.status === 'error' && trigger === 'retry');
}

export function isCurrentAiSettingsRequest(request: AiSettingsRequestIdentity, current: AiSettingsRequestIdentity | null): boolean {
  return current !== null && request.userId === current.userId && request.generation === current.generation;
}

export function acceptedAiSettingsResponse(settings: AiSettings, request: AiSettingsRequestIdentity, current: AiSettingsRequestIdentity | null): AiSettings | null {
  return isCurrentAiSettingsRequest(request, current) ? settings : null;
}

export function toAiSettingsDraft(settings: AiSettings): AiSettingsDraft {
  return {
    configured: settings.configured,
    baseUrl: settings.baseUrl || '',
    model: settings.model || '',
    apiKey: '',
    maskedApiKey: settings.maskedApiKey,
    requestTimeoutSeconds: settings.requestTimeoutSeconds || 60,
    enabled: settings.enabled ?? true,
  };
}

export function buildAiSettingsPayload(draft: AiSettingsDraft): AiSettingsPayload {
  const baseUrl = draft.baseUrl.trim();
  const model = draft.model.trim();
  const apiKey = draft.apiKey.trim();

  if (!baseUrl) throw new Error('请输入服务地址。');
  try {
    const url = new URL(baseUrl);
    if (!['http:', 'https:'].includes(url.protocol)) throw new Error();
  } catch {
    throw new Error('服务地址必须以 http 或 https 开头。');
  }
  if (!model) throw new Error('请输入模型名称。');
  if (!draft.configured && !apiKey) throw new Error('首次保存时请输入 API Key。');
  if (!Number.isInteger(draft.requestTimeoutSeconds) || draft.requestTimeoutSeconds < 10 || draft.requestTimeoutSeconds > 180) {
    throw new Error('请求超时需为 10 到 180 秒之间的整数。');
  }

  return {
    baseUrl,
    model,
    ...(apiKey ? { apiKey } : {}),
    requestTimeoutSeconds: draft.requestTimeoutSeconds,
    enabled: draft.enabled,
  };
}

export function maskedKeyHint(settings: Pick<AiSettings, 'configured' | 'maskedApiKey'>): string {
  return settings.maskedApiKey || '未设置 API Key';
}
