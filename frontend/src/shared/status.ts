import type { components } from '@/app/api/schema';

export type TransferStatus = components['schemas']['TransferResponse']['status'];
export type OrderStatus = components['schemas']['OrderResponse']['status'];
export type CaseStatus = components['schemas']['CaseResponse']['status'];

const TRANSFER_LABELS: Record<TransferStatus, string> = {
  DRAFT: 'Brouillon',
  SUBMITTED: 'Soumis',
  PENDING_APPROVAL: 'En attente de validation',
  APPROVED: 'Approuvé',
  PROCESSING: 'En cours de règlement',
  SETTLED: 'Réglé',
  FAILED: 'Échec au règlement',
  UNKNOWN: 'Statut inconnu',
  REJECTED: 'Rejeté',
  CANCELLED: 'Annulé',
};

const TRANSFER_TONES: Record<TransferStatus, string> = {
  DRAFT: 'bg-slate-100 text-slate-700',
  SUBMITTED: 'bg-sky-100 text-sky-800',
  PENDING_APPROVAL: 'bg-amber-100 text-amber-900',
  APPROVED: 'bg-indigo-100 text-indigo-800',
  PROCESSING: 'bg-violet-100 text-violet-800',
  SETTLED: 'bg-emerald-100 text-emerald-800',
  FAILED: 'bg-rose-100 text-rose-800',
  UNKNOWN: 'bg-orange-100 text-orange-900',
  REJECTED: 'bg-rose-100 text-rose-800',
  CANCELLED: 'bg-slate-200 text-slate-600',
};

export const FINAL_TRANSFER_STATUSES = new Set<TransferStatus>([
  'SETTLED',
  'FAILED',
  'REJECTED',
  'CANCELLED',
]);

export function transferLabel(status: TransferStatus): string {
  return TRANSFER_LABELS[status];
}

export function transferTone(status: TransferStatus): string {
  return TRANSFER_TONES[status];
}

export function isFinalStatus(status: TransferStatus): boolean {
  return FINAL_TRANSFER_STATUSES.has(status);
}
