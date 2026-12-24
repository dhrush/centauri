import type { Box, MessageDetail, MessageSummary, Session } from './types';

const BASE_URL = import.meta.env.VITE_API_URL ?? 'http://localhost:8080';

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly fields: Record<string, string> = {},
  ) {
    super(message);
  }
}

interface RequestOptions {
  token?: string;
  body?: unknown;
  signal?: AbortSignal;
}

async function request<T>(path: string, { token, body, signal }: RequestOptions = {}): Promise<T> {
  const headers: Record<string, string> = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';

  let response: Response;
  try {
    response = await fetch(BASE_URL + path, {
      method: body === undefined ? 'GET' : 'POST',
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal,
      cache: 'no-store',
    });
  } catch (error) {
    if (signal?.aborted) throw error;
    throw new ApiError(0, 'Cannot reach the server. Check your connection and try again.');
  }

  if (!response.ok) {
    // A rejected token has an empty body.
    const problem: { message?: string; fields?: Record<string, string> } = await response
      .json()
      .catch(() => ({}));
    throw new ApiError(response.status, problem.message ?? 'Something went wrong.', problem.fields);
  }
  return (await response.json()) as T;
}

export const api = {
  login: (address: string, password: string) =>
    request<Session>('/auth/login', { body: { address, password } }),
  list: (token: string, box: Box, signal?: AbortSignal) =>
    request<MessageSummary[]>(`/messages?box=${box}`, { token, signal }),
  /** Fetching marks a message delivered for its recipient, so call this only when the user opens it. */
  message: (token: string, id: string, signal?: AbortSignal) =>
    request<MessageDetail>(`/messages/${encodeURIComponent(id)}`, { token, signal }),
  send: (token: string, message: { to: string; subject: string; body: string }) =>
    request<MessageDetail>('/messages', { token, body: message }),
};
