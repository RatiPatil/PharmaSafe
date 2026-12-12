import { validateInputPayload, passwordPolicy } from './inputValidation';
/**
 * PharmaSafe Centralized API and CSRF Configuration
 * Supports decoupled frontend/backend hosting (e.g. Render Static Site + Render Web Service)
 * as well as local development with Vite dev server proxy.
 */

// Base API URL from environment variable or production fallback
const envApiUrl = (import.meta.env.VITE_API_URL || '').replace(/\/+$/, '');
export const API_BASE_URL: string = envApiUrl || (
  typeof window !== 'undefined' && window.location?.hostname?.includes('pharmasafe-frontend.onrender.com')
    ? 'https://pharmasafe-qjm1.onrender.com'
    : ''
);

// Bounded timeout (75 seconds) designed to safely accommodate Render free-tier cold starts
// where the Java 17 Spring Boot JVM, Docker container, and Flyway migrations may take 30-50 seconds.
export const AUTH_REQUEST_TIMEOUT_MS = 75_000;

/** Bound authentication requests so an unavailable backend cannot trap the UI. */
export async function fetchWithTimeout(url: string, options: RequestInit = {}): Promise<Response> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), AUTH_REQUEST_TIMEOUT_MS);
  try {
    return await fetch(url, { ...options, signal: controller.signal });
  } finally {
    clearTimeout(timer);
  }
}

/** Bound both response headers and JSON body reads, and honor caller cancellation. */
export async function fetchJsonWithTimeout<T>(url: string, options: RequestInit = {}): Promise<{ response: Response; data: T | null }> {
  const controller = new AbortController();
  const callerAbort = () => controller.abort();
  let rejectAbort: (reason: Error) => void = () => {};
  const cancelled = new Promise<never>((_resolve, reject) => { rejectAbort = reject; });
  const onAbort = () => rejectAbort(new DOMException('Request cancelled or timed out', 'AbortError'));
  controller.signal.addEventListener('abort', onAbort, { once: true });
  options.signal?.addEventListener('abort', callerAbort, { once: true });
  if (options.signal?.aborted) controller.abort();
  const timer = setTimeout(() => controller.abort(), AUTH_REQUEST_TIMEOUT_MS);
  try {
    const operation = (async () => {
      const response = await fetch(url, { ...options, signal: controller.signal });
      const contentType = response.headers?.get?.('content-type');
      if (response.ok && response.status !== 204 && contentType && !contentType.includes('application/json')) throw new ApiError('The server did not return a JSON response.', 502);
      const data = typeof response.json === 'function' ? await response.json().catch(() => null) as T | null : null;
      if (response.ok && response.status !== 204 && data === null) throw new ApiError('The server returned an invalid JSON response.', 502);
      return { response, data };
    })();
    return await Promise.race([operation, cancelled]);
  } finally {
    clearTimeout(timer);
    options.signal?.removeEventListener('abort', callerAbort);
    controller.signal.removeEventListener('abort', onAbort);
  }
}

/**
 * Returns full URL for an API path.
 * In development / tests without VITE_API_URL, returns the relative path (e.g. "/api/cases").
 * In production with VITE_API_URL set, returns "https://pharmasafe-qjm1.onrender.com/api/cases".
 */
export function getApiUrl(path: string): string {
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  return API_BASE_URL ? `${API_BASE_URL}${normalizedPath}` : normalizedPath;
}

// In-memory storage for CSRF token (required for cross-origin decoupled deployments
// where frontend JavaScript cannot read HttpOnly/cross-site cookies via document.cookie)
let csrfTokenMemory: string | null = null;
let sessionGeneration = 0;

/** Ignore responses from requests started before an authentication transition. */
export function invalidateSessionRequests(): void {
  sessionGeneration += 1;
  csrfTokenMemory = null;
}

export function setCsrfToken(token: string | null): void {
  csrfTokenMemory = token;
}

/**
 * Retrieves the current CSRF token from memory or document cookie.
 */
export function getCsrfToken(): string | null {
  if (csrfTokenMemory) {
    return csrfTokenMemory;
  }
  if (typeof document !== 'undefined' && document.cookie) {
    const match = document.cookie.match(/(?:^|; )\s*XSRF-TOKEN=([^;]+)/);
    if (match) {
      return decodeURIComponent(match[1]);
    }
  }
  return null;
}

/**
 * Fetches fresh CSRF token from the backend /api/auth/csrf endpoint and stores it in memory.
 */
export async function refreshCsrfToken(signal?: AbortSignal): Promise<string | null> {
  const generation = sessionGeneration;
  try {
    const { response, data } = await fetchJsonWithTimeout<{ token?: string }>(getApiUrl('/api/auth/csrf'), {
      signal,
      method: 'GET',
      credentials: 'include',
      headers: {
        'Accept': 'application/json'
      }
    });

    if (signal?.aborted || generation !== sessionGeneration) return null;
    if (response.status === 401 && typeof window !== 'undefined') {
      window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT));
      return null;
    }
    if (response.ok) {
      if (data && data.token) {
        setCsrfToken(data.token);
        return data.token;
      }
    }
  } catch {
    // Non-blocking in offline or mock environments
  }
  return null;
}

export const SESSION_EXPIRED_EVENT = 'pharmasafe:session-expired';
export class ApiError extends Error {
  status: number;
  constructor(message: string, status: number) { super(message); this.name = 'ApiError'; this.status = status; }
}
/** JSON requests share session expiry handling. Failed writes are never automatically replayed. */
export async function apiRequest<T>(path: string, method = 'GET', body?: unknown, signal?: AbortSignal): Promise<T> {
  const generation = sessionGeneration;
  if (signal?.aborted) throw new DOMException('Request cancelled', 'AbortError');
  if (method !== 'GET' && body !== undefined) {
    const errors=validateInputPayload(path,body);
    const values=body as Record<string,unknown>;
    const newPassword=path==='/api/auth/register'||path==='/api/auth/reset-password'||(path==='/api/admin/users'||path==='/api/processing-teams/teams'||path.startsWith('/api/administration/assignments/')&&!path.endsWith('/release'))&&method==='POST'?values.password:path.endsWith('/reset-password')?values.newPassword:undefined;
    if(typeof newPassword==='string'){const error=passwordPolicy(newPassword);if(error)errors.password=error;}
    if(Object.keys(errors).length)throw new ApiError(Object.values(errors)[0],400);
  }
  if (method !== 'GET') {
    const token = await refreshCsrfToken(signal);
    if (signal?.aborted || generation !== sessionGeneration) throw new DOMException('Request cancelled', 'AbortError');
    if (!token) throw new ApiError('Could not verify request security. Refresh and try again.', 403);
  }
  try {
    const {response, data} = await fetchJsonWithTimeout<T & {errors?: Record<string, string>; message?: string}>(getApiUrl(path), {
      method, credentials: 'include', signal,
      headers: { Accept: 'application/json', ...(body === undefined ? {} : { 'Content-Type':'application/json' }),
        ...(method === 'GET' ? {} : { 'X-XSRF-TOKEN': getCsrfToken() || '' }) },
      ...(body === undefined ? {} : { body: JSON.stringify(body) })
    });
    if (signal?.aborted || generation !== sessionGeneration) throw new DOMException('Request cancelled', 'AbortError');
    if (response.status === 401) {
      if (typeof window !== 'undefined') window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT));
      throw new ApiError('Your session expired. Sign in again to continue.', 401);
    }
    if (!response.ok) throw new ApiError((data?.errors ? Object.values(data.errors).join("; ") : data?.message) || (response.status === 403 ? 'You do not have permission for this action.' : `Request failed (${response.status}).`), response.status);
    return data as T;
  } catch (error) {
    if (error instanceof ApiError || signal?.aborted || generation !== sessionGeneration) throw error;
    throw new ApiError(error instanceof DOMException && error.name === 'AbortError' ? 'The server did not respond in time. Try again.' : 'Could not reach the server. Check your connection and try again.', 0);
  }
}

/** Download a session-authorized PDF without exposing a public document URL. */
export async function downloadPdf(path: string, fileName: string, body?: unknown): Promise<void> {
  const generation = sessionGeneration;
  const token=body===undefined?null:await refreshCsrfToken();
  if(generation!==sessionGeneration)throw new ApiError('Account access changed. Request cancelled.', 401);
  if(body!==undefined&&!token)throw new ApiError('Could not verify request security. Refresh and try again.',403);
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), body===undefined?AUTH_REQUEST_TIMEOUT_MS:180_000);
  try {
    const response = await fetch(getApiUrl(path), { credentials: 'include', signal: controller.signal, headers: { Accept: 'application/pdf', ...(body===undefined?{}:{'Content-Type':'application/json','X-XSRF-TOKEN':token!}) }, ...(body===undefined?{}:{method:'POST',body:JSON.stringify(body),cache:'no-store'}) });
    if(generation!==sessionGeneration)throw new ApiError('Account access changed. Request cancelled.', 401);
    if (response.status === 401) {
      window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT));
      throw new ApiError('Your session expired. Sign in again to download the document.', 401);
    }
    if (!response.ok) { const error = await response.json().catch(() => null); throw new ApiError(error?.message || `PDF download failed (${response.status}).`, response.status); }
    if (!response.headers.get('content-type')?.includes('application/pdf')) throw new ApiError('The server did not return a PDF document.', 502);
    const blob = await response.blob();
    if(generation!==sessionGeneration)throw new ApiError('Account access changed. Request cancelled.', 401);
    const url = URL.createObjectURL(blob);const anchor = document.createElement('a');anchor.href = url;anchor.download = fileName;document.body.appendChild(anchor);anchor.click();anchor.remove();setTimeout(() => URL.revokeObjectURL(url), 1000);
  } catch (e) {
    if (e instanceof ApiError) throw e;
    throw new ApiError(body!==undefined ? 'Credential download could not be confirmed. Refresh the student list before deciding whether to reset credentials.' : controller.signal.aborted ? 'The PDF download timed out. Download the archived copy again.' : 'Could not download the PDF. Check your connection and retry from the archive.', 0);
  } finally { clearTimeout(timer); }
}
