import type { MailSummaryResponse } from './types';

export type MailSummaryError = { code: string; message: string };
export type MailSummaryRequestIdentity = { messageId: string; requestId: number };

export type MailSummaryState = {
  messageId: string | null;
  requestId: number | null;
  status: 'closed' | 'loading-cache' | 'empty' | 'generating' | 'ready' | 'regenerating' | 'error';
  summary: MailSummaryResponse | null;
  error: MailSummaryError | null;
};

export type MailSummaryAction =
  | { type: 'selected'; messageId: string | null }
  | { type: 'opened'; messageId: string; requestId: number }
  | { type: 'closed'; messageId: string }
  | { type: 'cache-loaded'; messageId: string; requestId: number; response: MailSummaryResponse }
  | { type: 'cache-failed'; messageId: string; requestId: number; error: MailSummaryError }
  | { type: 'generation-started'; messageId: string; requestId: number; regenerate: boolean }
  | { type: 'generation-succeeded'; messageId: string; requestId: number; response: MailSummaryResponse }
  | { type: 'generation-failed'; messageId: string; requestId: number; error: MailSummaryError };

export const initialMailSummaryState: MailSummaryState = {
  messageId: null,
  requestId: null,
  status: 'closed',
  summary: null,
  error: null,
};

function belongsToCurrentMessage(state: MailSummaryState, messageId: string) {
  return state.messageId === messageId;
}

export function isCurrentMailSummaryRequest(current: MailSummaryRequestIdentity | null, candidate: MailSummaryRequestIdentity) {
  return current?.messageId === candidate.messageId && current.requestId === candidate.requestId;
}

function actionMatchesCurrentRequest(state: MailSummaryState, action: MailSummaryRequestIdentity) {
  return state.messageId === action.messageId && state.requestId === action.requestId;
}

export function mailSummaryReducer(state: MailSummaryState, action: MailSummaryAction): MailSummaryState {
  if (action.type === 'selected') {
    if (state.messageId === action.messageId && state.status === 'closed') return state;
    return { ...initialMailSummaryState, messageId: action.messageId };
  }
  if (!belongsToCurrentMessage(state, action.messageId)) return state;

  switch (action.type) {
    case 'opened':
      return { messageId: action.messageId, requestId: action.requestId, status: 'loading-cache', summary: null, error: null };
    case 'closed':
      return { ...initialMailSummaryState, messageId: action.messageId };
    case 'cache-loaded':
      if (state.status !== 'loading-cache' || !actionMatchesCurrentRequest(state, action)) return state;
      return action.response.generated
        ? { messageId: action.messageId, requestId: null, status: 'ready', summary: action.response, error: null }
        : { messageId: action.messageId, requestId: null, status: 'empty', summary: null, error: null };
    case 'cache-failed':
      if (state.status !== 'loading-cache' || !actionMatchesCurrentRequest(state, action)) return state;
      return { messageId: action.messageId, requestId: null, status: 'error', summary: null, error: action.error };
    case 'generation-started':
      if (action.regenerate && state.summary) {
        return { messageId: action.messageId, requestId: action.requestId, status: 'regenerating', summary: state.summary, error: null };
      }
      return { messageId: action.messageId, requestId: action.requestId, status: 'generating', summary: null, error: null };
    case 'generation-succeeded':
      if ((state.status !== 'generating' && state.status !== 'regenerating') || !actionMatchesCurrentRequest(state, action)) return state;
      return action.response.generated
        ? { messageId: action.messageId, requestId: null, status: 'ready', summary: action.response, error: null }
        : { messageId: action.messageId, requestId: null, status: 'empty', summary: null, error: null };
    case 'generation-failed':
      if ((state.status !== 'generating' && state.status !== 'regenerating') || !actionMatchesCurrentRequest(state, action)) return state;
      if (state.summary) {
        return { messageId: action.messageId, requestId: null, status: 'ready', summary: state.summary, error: action.error };
      }
      return { messageId: action.messageId, requestId: null, status: 'empty', summary: null, error: action.error };
  }
}

export function sourceTruncatedNotice(summary: Pick<MailSummaryResponse, 'sourceTruncated'>): string | null {
  return summary.sourceTruncated === true ? '基于部分正文生成' : null;
}
