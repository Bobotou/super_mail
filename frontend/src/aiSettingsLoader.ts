import { useCallback, useEffect, useRef, useState } from 'react';
import { apiErrorMessage, request } from './api';
import { acceptedAiSettingsResponse, canStartAiSettingsLoad, isCurrentAiSettingsRequest, nextAiSettingsLoadState, type AiSettingsLoadAction } from './aiSettingsState';
import type { AiSettings, AiSettingsLoadState, AiSettingsLoadTrigger, AiSettingsRequestIdentity, AiSettingsSessionContext, ToastVariant } from './types';

type NoticeHandler = (message: string, variant: ToastVariant) => void;

export function useAiSettingsLoader(sessionContext: AiSettingsSessionContext | null, onNotice: NoticeHandler) {
  const [settings, setSettings] = useState<AiSettings | null>(null);
  const [loadState, setLoadState] = useState<AiSettingsLoadState>({ status: 'idle' });
  const loadStateRef = useRef<AiSettingsLoadState>({ status: 'idle' });
  const sessionContextRef = useRef(sessionContext);
  const onNoticeRef = useRef(onNotice);
  sessionContextRef.current = sessionContext;
  onNoticeRef.current = onNotice;

  const updateLoadState = useCallback((action: AiSettingsLoadAction) => {
    const next = nextAiSettingsLoadState(loadStateRef.current, action);
    loadStateRef.current = next;
    setLoadState(next);
  }, []);

  useEffect(() => {
    setSettings(null);
    updateLoadState({ type: 'reset' });
  }, [sessionContext?.generation, sessionContext?.userId, updateLoadState]);

  const load = useCallback((trigger: AiSettingsLoadTrigger = 'open') => {
    if (!canStartAiSettingsLoad(loadStateRef.current, trigger)) return;
    const context = sessionContextRef.current;
    if (!context) return;
    const requestIdentity: AiSettingsRequestIdentity = { userId: context.userId, generation: context.generation };
    updateLoadState({ type: 'started' });
    void request<AiSettings>('/api/v1/ai/settings', { signal: context.signal }).then(response => {
      const current = sessionContextRef.current;
      const currentIdentity = current ? { userId: current.userId, generation: current.generation } : null;
      const accepted = acceptedAiSettingsResponse(response, requestIdentity, currentIdentity);
      if (context.signal.aborted || !accepted) return;
      setSettings(accepted);
      updateLoadState({ type: 'succeeded' });
    }).catch(error => {
      const current = sessionContextRef.current;
      const currentIdentity = current ? { userId: current.userId, generation: current.generation } : null;
      if (context.signal.aborted || !isCurrentAiSettingsRequest(requestIdentity, currentIdentity)) return;
      const message = apiErrorMessage(error, '无法加载 AI 配置。');
      updateLoadState({ type: 'failed', error: message });
      onNoticeRef.current(message, 'error');
    });
  }, [updateLoadState]);

  const applySaved = useCallback((response: AiSettings, requestIdentity: AiSettingsRequestIdentity) => {
    const current = sessionContextRef.current;
    const currentIdentity = current ? { userId: current.userId, generation: current.generation } : null;
    const accepted = acceptedAiSettingsResponse(response, requestIdentity, currentIdentity);
    if (!accepted) return;
    setSettings(accepted);
    updateLoadState({ type: 'succeeded' });
  }, [updateLoadState]);

  return { settings, loadState, load, applySaved };
}
