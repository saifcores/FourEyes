import createClient, { type Middleware } from 'openapi-fetch';

import type { paths } from '@/app/api/schema';
import { isProblemDetail, problemMessage, type ProblemDetail } from '@/shared/problem';

const CREDENTIALS_KEY = 'kora.auth';

export type Credentials = {
  username: string;
  password: string;
};

export class ApiError extends Error {
  readonly status: number;
  readonly problem: ProblemDetail;

  constructor(status: number, problem: ProblemDetail) {
    super(problemMessage(problem));
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
  }
}

export function loadCredentials(): Credentials | null {
  const raw = sessionStorage.getItem(CREDENTIALS_KEY);
  if (!raw) {
    return null;
  }
  try {
    return JSON.parse(raw) as Credentials;
  } catch {
    return null;
  }
}

export function saveCredentials(credentials: Credentials): void {
  sessionStorage.setItem(CREDENTIALS_KEY, JSON.stringify(credentials));
}

export function clearCredentials(): void {
  sessionStorage.removeItem(CREDENTIALS_KEY);
}

function authHeader(credentials: Credentials | null): string | undefined {
  if (!credentials) {
    return undefined;
  }
  return `Basic ${btoa(`${credentials.username}:${credentials.password}`)}`;
}

const authMiddleware: Middleware = {
  async onRequest({ request }) {
    const header = authHeader(loadCredentials());
    if (header) {
      request.headers.set('Authorization', header);
    }
    return request;
  },
};

export const api = createClient<paths>({ baseUrl: '' });
api.use(authMiddleware);

export async function throwIfError<T>(
  result: { data?: T; error?: unknown; response: Response },
): Promise<T> {
  if (result.error !== undefined || !result.response.ok) {
    const problem = isProblemDetail(result.error)
      ? result.error
      : { title: result.response.statusText, status: result.response.status };
    throw new ApiError(result.response.status, problem);
  }
  return result.data as T;
}
