import { describe, expect, it } from 'vitest';
import { initialMailSummaryState, mailSummaryReducer, sourceTruncatedNotice } from './mailSummaryState';

const emptyResponse = {
  generated: false,
  overview: null,
  keyPoints: [],
  actionItems: [],
  importantFacts: [],
  risks: [],
  sourceTruncated: null,
  model: null,
  generatedAt: null,
};

const summaryResponse = (overview: string) => ({
  generated: true,
  overview,
  keyPoints: ['完成发布检查'],
  actionItems: [{ task: '确认回滚方案', owner: '小林', deadline: '周四' }],
  importantFacts: ['发布时间：周五 20:00'],
  risks: ['回滚窗口较短'],
  sourceTruncated: false,
  model: 'deepseek-chat',
  generatedAt: '2026-07-16T10:00:00Z',
});

const cachedResponse = summaryResponse('项目将在周五上线。');
const failure = { code: 'AI_TIMEOUT', message: '模型响应超时' };

describe('mail summary state', () => {
  it('moves from closed through cache loading and explicit generation to ready', () => {
    const selected = mailSummaryReducer(initialMailSummaryState, { type: 'selected', messageId: 'message-a' });
    const loading = mailSummaryReducer(selected, { type: 'opened', messageId: 'message-a', requestId: 1 });
    const empty = mailSummaryReducer(loading, { type: 'cache-loaded', messageId: 'message-a', requestId: 1, response: emptyResponse });
    const generating = mailSummaryReducer(empty, { type: 'generation-started', messageId: 'message-a', requestId: 2, regenerate: false });
    const ready = mailSummaryReducer(generating, { type: 'generation-succeeded', messageId: 'message-a', requestId: 2, response: cachedResponse });

    expect(loading).toMatchObject({ status: 'loading-cache', messageId: 'message-a', requestId: 1, summary: null });
    expect(empty).toMatchObject({ status: 'empty', messageId: 'message-a', requestId: null, summary: null });
    expect(generating).toMatchObject({ status: 'generating', messageId: 'message-a', requestId: 2, summary: null });
    expect(ready).toMatchObject({ status: 'ready', messageId: 'message-a', requestId: null, summary: cachedResponse, error: null });
  });

  it('shows a cached response immediately after the matching GET completes', () => {
    const selected = mailSummaryReducer(initialMailSummaryState, { type: 'selected', messageId: 'message-a' });
    const loading = mailSummaryReducer(selected, { type: 'opened', messageId: 'message-a', requestId: 3 });

    expect(mailSummaryReducer(loading, { type: 'cache-loaded', messageId: 'message-a', requestId: 3, response: cachedResponse }))
      .toMatchObject({ status: 'ready', requestId: null, summary: cachedResponse });
  });

  it('retains the cached summary when the current regeneration fails', () => {
    const ready = { messageId: 'message-a', requestId: null, status: 'ready' as const, summary: cachedResponse, error: null };
    const regenerating = mailSummaryReducer(ready, { type: 'generation-started', messageId: 'message-a', requestId: 4, regenerate: true });
    const failed = mailSummaryReducer(regenerating, { type: 'generation-failed', messageId: 'message-a', requestId: 4, error: failure });

    expect(regenerating).toMatchObject({ status: 'regenerating', requestId: 4, summary: cachedResponse });
    expect(failed).toEqual({ messageId: 'message-a', requestId: null, status: 'ready', summary: cachedResponse, error: failure });
  });

  it('resets the operation identity when another message is selected', () => {
    const loading = { messageId: 'message-a', requestId: 5, status: 'loading-cache' as const, summary: null, error: null };

    expect(mailSummaryReducer(loading, { type: 'selected', messageId: 'message-b' })).toEqual({
      messageId: 'message-b',
      requestId: null,
      status: 'closed',
      summary: null,
      error: null,
    });
  });

  it('ignores a response belonging to the previously selected message', () => {
    const current = { messageId: 'message-b', requestId: 6, status: 'loading-cache' as const, summary: null, error: null };

    expect(mailSummaryReducer(current, { type: 'cache-loaded', messageId: 'message-a', requestId: 5, response: cachedResponse })).toBe(current);
  });

  it('does not reopen a panel after an in-flight response arrives following close', () => {
    const loading = { messageId: 'message-a', requestId: 7, status: 'loading-cache' as const, summary: null, error: null };
    const closed = mailSummaryReducer(loading, { type: 'closed', messageId: 'message-a' });

    expect(mailSummaryReducer(closed, { type: 'cache-loaded', messageId: 'message-a', requestId: 7, response: cachedResponse })).toBe(closed);
  });

  it('accepts only GET2 after the same message closes and reopens, regardless of GET1 success or failure order', () => {
    const selected = mailSummaryReducer(initialMailSummaryState, { type: 'selected', messageId: 'message-a' });
    const loading1 = mailSummaryReducer(selected, { type: 'opened', messageId: 'message-a', requestId: 10 });
    const closed = mailSummaryReducer(loading1, { type: 'closed', messageId: 'message-a' });
    const loading2 = mailSummaryReducer(closed, { type: 'opened', messageId: 'message-a', requestId: 11 });

    expect(mailSummaryReducer(loading2, { type: 'cache-loaded', messageId: 'message-a', requestId: 10, response: summaryResponse('GET1 旧结果') })).toBe(loading2);
    expect(mailSummaryReducer(loading2, { type: 'cache-failed', messageId: 'message-a', requestId: 10, error: failure })).toBe(loading2);
    expect(mailSummaryReducer(loading2, { type: 'cache-loaded', messageId: 'message-a', requestId: 11, response: summaryResponse('GET2 新结果') }))
      .toMatchObject({ status: 'ready', requestId: null, summary: { overview: 'GET2 新结果' } });
  });

  it('accepts only the new generate POST after close and reopen, ignoring the old POST success and failure', () => {
    const empty1 = { messageId: 'message-a', requestId: null, status: 'empty' as const, summary: null, error: null };
    const generating1 = mailSummaryReducer(empty1, { type: 'generation-started', messageId: 'message-a', requestId: 20, regenerate: false });
    const closed = mailSummaryReducer(generating1, { type: 'closed', messageId: 'message-a' });
    const loading2 = mailSummaryReducer(closed, { type: 'opened', messageId: 'message-a', requestId: 21 });
    const empty2 = mailSummaryReducer(loading2, { type: 'cache-loaded', messageId: 'message-a', requestId: 21, response: emptyResponse });
    const generating2 = mailSummaryReducer(empty2, { type: 'generation-started', messageId: 'message-a', requestId: 22, regenerate: false });

    expect(mailSummaryReducer(generating2, { type: 'generation-succeeded', messageId: 'message-a', requestId: 20, response: summaryResponse('POST1 旧结果') })).toBe(generating2);
    expect(mailSummaryReducer(generating2, { type: 'generation-failed', messageId: 'message-a', requestId: 20, error: failure })).toBe(generating2);
    expect(mailSummaryReducer(generating2, { type: 'generation-succeeded', messageId: 'message-a', requestId: 22, response: summaryResponse('POST2 新结果') }))
      .toMatchObject({ status: 'ready', requestId: null, summary: { overview: 'POST2 新结果' } });
  });

  it('accepts only the new regenerate POST after close and reopen, ignoring the old POST success and failure', () => {
    const ready1 = { messageId: 'message-a', requestId: null, status: 'ready' as const, summary: cachedResponse, error: null };
    const regenerating1 = mailSummaryReducer(ready1, { type: 'generation-started', messageId: 'message-a', requestId: 30, regenerate: true });
    const closed = mailSummaryReducer(regenerating1, { type: 'closed', messageId: 'message-a' });
    const loading2 = mailSummaryReducer(closed, { type: 'opened', messageId: 'message-a', requestId: 31 });
    const ready2 = mailSummaryReducer(loading2, { type: 'cache-loaded', messageId: 'message-a', requestId: 31, response: summaryResponse('重开缓存') });
    const regenerating2 = mailSummaryReducer(ready2, { type: 'generation-started', messageId: 'message-a', requestId: 32, regenerate: true });

    expect(mailSummaryReducer(regenerating2, { type: 'generation-succeeded', messageId: 'message-a', requestId: 30, response: summaryResponse('旧重新生成') })).toBe(regenerating2);
    expect(mailSummaryReducer(regenerating2, { type: 'generation-failed', messageId: 'message-a', requestId: 30, error: failure })).toBe(regenerating2);
    expect(mailSummaryReducer(regenerating2, { type: 'generation-succeeded', messageId: 'message-a', requestId: 32, response: summaryResponse('新重新生成') }))
      .toMatchObject({ status: 'ready', requestId: null, summary: { overview: '新重新生成' } });
  });

  it('derives the partial-body label only for truncated sources', () => {
    expect(sourceTruncatedNotice({ ...cachedResponse, sourceTruncated: true })).toBe('基于部分正文生成');
    expect(sourceTruncatedNotice(cachedResponse)).toBeNull();
    expect(sourceTruncatedNotice(emptyResponse)).toBeNull();
  });
});
