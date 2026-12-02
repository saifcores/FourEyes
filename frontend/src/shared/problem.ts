export type ProblemDetail = {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  code?: string;
};

export function isProblemDetail(value: unknown): value is ProblemDetail {
  return typeof value === 'object' && value !== null && ('detail' in value || 'title' in value || 'code' in value);
}

export function problemMessage(problem: ProblemDetail): string {
  const parts = [problem.code, problem.detail ?? problem.title].filter(Boolean);
  return parts.join(' — ') || 'Une erreur est survenue';
}
