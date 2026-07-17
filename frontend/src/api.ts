type ApiErrorBody = { code?: string; message?: string };

const AI_ERROR_MESSAGES: Record<string, string> = {
  AI_NOT_CONFIGURED: '请先保存并启用 AI 配置',
  AI_UNAUTHORIZED: 'API Key 无效或服务无权限',
  AI_MODEL_NOT_FOUND: '服务地址或模型不存在',
  AI_RATE_LIMITED: '模型服务请求过于频繁，请稍后重试',
  AI_TIMEOUT: '模型响应超时，请稍后重试或调整超时设置',
  AI_CONNECTION_FAILED: '无法连接模型服务，请检查服务地址和网络',
  AI_RESPONSE_INVALID: '模型返回格式无法识别，请重试或更换模型',
};

export class ApiRequestError extends Error {
  constructor(public readonly code: string, message: string, public readonly status: number) {
    super(message);
    this.name = 'ApiRequestError';
  }
}

async function responseError(response: Response, fallback: string): Promise<ApiRequestError> {
  let body: ApiErrorBody = {};
  try { body = await response.json() as ApiErrorBody; } catch { /* Non-JSON errors use the HTTP fallback. */ }
  return new ApiRequestError(body.code || `HTTP_${response.status}`, body.message || response.statusText || fallback, response.status);
}

export function apiErrorMessage(error: unknown, fallback: string): string {
  if (error instanceof ApiRequestError) return AI_ERROR_MESSAGES[error.code] || error.message;
  return error instanceof Error ? error.message : fallback;
}

export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const response = await fetch(path, { credentials: 'include', ...init });
  if (!response.ok) throw await responseError(response, '请求失败，请检查填写内容后重试。');
  return response.status === 204 ? (undefined as T) : response.json() as Promise<T>;
}

export async function requestText(path: string, init: RequestInit = {}): Promise<string> {
  const response = await fetch(path, { credentials: 'include', ...init });
  if (!response.ok) throw await responseError(response, '请求失败，请稍后重试。');
  return response.text();
}
