import type { ReactNode } from 'react';

import { ApiError } from '@/app/api/client';
import type { components } from '@/app/api/schema';
import { problemMessage } from '@/shared/problem';
import { transferLabel, transferTone, type TransferStatus } from '@/shared/status';

export function PageHeader({
  title,
  subtitle,
  actions,
}: {
  title: string;
  subtitle?: string;
  actions?: ReactNode;
}) {
  return (
    <header className="mb-6 flex flex-wrap items-start justify-between gap-3">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight text-slate-900">{title}</h1>
        {subtitle ? <p className="mt-1 text-sm text-slate-600">{subtitle}</p> : null}
      </div>
      {actions}
    </header>
  );
}

export function Card({ children, className = '' }: { children: ReactNode; className?: string }) {
  return (
    <section className={`rounded-xl border border-slate-200 bg-white p-5 shadow-sm ${className}`}>
      {children}
    </section>
  );
}

export function StatusBadge({ status }: { status: TransferStatus }) {
  return (
    <span
      className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ${transferTone(status)}`}
    >
      {transferLabel(status)}
    </span>
  );
}

export function ProblemPanel({ error }: { error: unknown }) {
  if (!error) {
    return null;
  }
  const message =
    error instanceof ApiError
      ? problemMessage(error.problem)
      : error instanceof Error
        ? error.message
        : 'Une erreur est survenue';
  const code = error instanceof ApiError ? error.problem.code : undefined;
  return (
    <div
      role="alert"
      className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-900"
    >
      {code ? <p className="font-semibold">{code}</p> : null}
      <p>{message}</p>
    </div>
  );
}

export function EmptyState({ children }: { children: ReactNode }) {
  return (
    <p className="rounded-xl border border-dashed border-slate-300 bg-white px-4 py-10 text-center text-sm text-slate-500">
      {children}
    </p>
  );
}

export function Button({
  children,
  variant = 'primary',
  type = 'button',
  disabled,
  onClick,
  'aria-label': ariaLabel,
}: {
  children: ReactNode;
  variant?: 'primary' | 'secondary' | 'danger' | 'ghost';
  type?: 'button' | 'submit';
  disabled?: boolean;
  onClick?: () => void;
  'aria-label'?: string;
}) {
  const styles = {
    primary: 'bg-kora-700 text-white hover:bg-kora-800',
    secondary: 'bg-white text-slate-800 ring-1 ring-slate-300 hover:bg-slate-50',
    danger: 'bg-rose-700 text-white hover:bg-rose-800',
    ghost: 'bg-transparent text-slate-700 hover:bg-slate-100',
  }[variant];
  return (
    <button
      type={type}
      disabled={disabled}
      onClick={onClick}
      aria-label={ariaLabel}
      className={`inline-flex items-center justify-center rounded-lg px-3.5 py-2 text-sm font-medium transition disabled:cursor-not-allowed disabled:opacity-50 ${styles}`}
    >
      {children}
    </button>
  );
}

export function Field({
  label,
  htmlFor,
  children,
  hint,
}: {
  label: string;
  htmlFor: string;
  children: ReactNode;
  hint?: string;
}) {
  return (
    <label className="block space-y-1.5" htmlFor={htmlFor}>
      <span className="text-sm font-medium text-slate-700">{label}</span>
      {children}
      {hint ? <span className="block text-xs text-slate-500">{hint}</span> : null}
    </label>
  );
}

export function inputClassName(extra = '') {
  return `w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 shadow-sm focus:border-kora-600 focus:outline-none focus:ring-2 focus:ring-kora-100 ${extra}`;
}

export function HistoryTimeline({
  history,
}: {
  history: components['schemas']['TransitionResponse'][];
}) {
  return (
    <ol className="space-y-3">
      {history.map((entry, index) => (
        <li key={`${entry.at}-${index}`} className="flex gap-3">
          <div className="mt-1 h-2 w-2 shrink-0 rounded-full bg-kora-600" />
          <div className="min-w-0">
            <p className="text-sm font-medium text-slate-900">
              {entry.from ? `${entry.from} → ${entry.to}` : entry.to}
              {!entry.accepted ? (
                <span className="ml-2 text-xs font-normal text-rose-700">(refusée)</span>
              ) : null}
            </p>
            <p className="text-xs text-slate-500">
              {entry.actor}
              {entry.reason ? ` · ${entry.reason}` : ''} ·{' '}
              {new Date(entry.at).toLocaleString('fr-SN')}
            </p>
          </div>
        </li>
      ))}
    </ol>
  );
}

export function LoadingBlock({ label = 'Chargement…' }: { label?: string }) {
  return <p className="text-sm text-slate-500">{label}</p>;
}
