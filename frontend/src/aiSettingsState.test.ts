import { describe, expect, it } from 'vitest';
import { acceptedAiSettingsResponse, buildAiSettingsPayload, canStartAiSettingsLoad, isCurrentAiSettingsRequest, maskedKeyHint, nextAiSettingsLoadState, toAiSettingsDraft } from './aiSettingsState';

describe('AI settings state', () => {
  it('maps a saved response to an editable draft without an API key', () => {
    expect(toAiSettingsDraft({
      configured: true,
      baseUrl: 'https://api.deepseek.com',
      model: 'deepseek-chat',
      maskedApiKey: 'sk-****9F3a',
      requestTimeoutSeconds: 75,
      enabled: false,
    })).toEqual({
      configured: true,
      baseUrl: 'https://api.deepseek.com',
      model: 'deepseek-chat',
      apiKey: '',
      maskedApiKey: 'sk-****9F3a',
      requestTimeoutSeconds: 75,
      enabled: false,
    });
  });

  it('omits a blank API key when updating a saved configuration', () => {
    expect(buildAiSettingsPayload({
      configured: true,
      baseUrl: ' https://api.deepseek.com ',
      model: ' deepseek-chat ',
      apiKey: '',
      requestTimeoutSeconds: 60,
      enabled: true,
    })).toEqual({
      baseUrl: 'https://api.deepseek.com',
      model: 'deepseek-chat',
      requestTimeoutSeconds: 60,
      enabled: true,
    });
  });

  it('requires an API key for a first-time save', () => {
    expect(() => buildAiSettingsPayload({
      configured: false,
      baseUrl: 'https://api.openai.com',
      model: 'gpt-test',
      apiKey: '',
      requestTimeoutSeconds: 60,
      enabled: true,
    })).toThrow('首次保存时请输入 API Key。');
  });

  it('keeps the timeout numeric in the outgoing payload', () => {
    expect(buildAiSettingsPayload({
      configured: false,
      baseUrl: 'https://api.openai.com',
      model: 'gpt-test',
      apiKey: 'sk-secret',
      requestTimeoutSeconds: 90,
      enabled: true,
    }).requestTimeoutSeconds).toBe(90);
  });

  it('uses only the server-provided API key mask as the hint', () => {
    expect(maskedKeyHint({ configured: true, maskedApiKey: 'sk-****9F3a' })).toBe('sk-****9F3a');
  });

  it('does not automatically retry a failed load', () => {
    const failed = nextAiSettingsLoadState({ status: 'loading' }, { type: 'failed', error: '网络错误' });

    expect(canStartAiSettingsLoad(failed, 'open')).toBe(false);
    expect(canStartAiSettingsLoad(failed, 'retry')).toBe(true);
  });

  it('rejects responses from an old user or session generation', () => {
    const request = { userId: 'user-a', generation: 3 };

    expect(isCurrentAiSettingsRequest(request, { userId: 'user-a', generation: 3 })).toBe(true);
    expect(isCurrentAiSettingsRequest(request, { userId: 'user-b', generation: 3 })).toBe(false);
    expect(isCurrentAiSettingsRequest(request, { userId: 'user-a', generation: 4 })).toBe(false);
  });

  it('does not return settings from a stale response for application', () => {
    const settings = { configured: true, model: 'stale-model' };

    expect(acceptedAiSettingsResponse(settings, { userId: 'user-a', generation: 3 }, { userId: 'user-a', generation: 4 })).toBeNull();
  });
});
