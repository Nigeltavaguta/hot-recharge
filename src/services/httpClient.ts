import { apiBaseUrl } from '@/config/api';
import { ApiError } from './hotApi';

function logRoute(path: string): string {
  return path.split('?', 1)[0]
    .replace(/\/(products|transactions|purchase-intents|vault\/tokens)\/[^/]+/g, '/$1/{id}')
    .replace(/\/transactions\/\{id\}\/verify/g, '/transactions/{id}/verify');
}

function diagnostic(event: Record<string, string | number | undefined>) {
  // Keep device logs useful without including request bodies, identifiers, or credentials.
  console.info(`[hot-api] ${JSON.stringify(event)}`);
}

export async function request<T>(path: string, options: { method?: 'GET' | 'POST'; body?: unknown; token?: string; key?: string } = {}): Promise<T> {
  const abort = new AbortController();
  const timer = setTimeout(() => abort.abort(), 30000);
  const started = Date.now();
  const method = options.method ?? 'GET';
  const route = logRoute(path);
  try {
    const response = await fetch(`${apiBaseUrl}/api${path}`, {
      method, signal: abort.signal,
      headers: { Accept: 'application/json', ...(options.body !== undefined ? { 'Content-Type': 'application/json' } : {}),
        ...(options.token ? { Authorization: `Bearer ${options.token}` } : {}), ...(options.key ? { 'Idempotency-Key': options.key } : {}) },
      body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    });
    if (response.status === 204) return undefined as T;
    const body = await response.json();
    const correlationId = typeof body.correlationId === 'string' && /^[A-Za-z0-9-]{1,80}$/.test(body.correlationId)
      ? body.correlationId : response.headers.get('X-Correlation-Id') ?? undefined;
    if (!response.ok) {
      const code = typeof body.code === 'string' ? body.code : 'HTTP_ERROR';
      diagnostic({ event: 'request_failed', method, route, status: response.status, code, correlationId, durationMs: Date.now() - started });
      throw new ApiError(typeof body.message === 'string' ? body.message : 'Backend request failed.', code, response.status, correlationId);
    }
    diagnostic({ event: 'request_succeeded', method, route, status: response.status, correlationId, durationMs: Date.now() - started });
    return body as T;
  } catch (error) {
    if (error instanceof ApiError) throw error;
    diagnostic({ event: 'request_transport_error', method, route, code: 'CONNECTION_UNKNOWN', durationMs: Date.now() - started });
    throw new ApiError('Connection interrupted. Check transaction status before making another purchase.', 'CONNECTION_UNKNOWN');
  } finally { clearTimeout(timer); }
}
