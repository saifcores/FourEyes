import { useMemo, useState } from 'react';

import { useAuth } from '@/app/auth';
import { useApprovals, useDecideApproval, type Approval } from '@/app/queries';
import { formatXof } from '@/shared/money';
import {
  Button,
  Card,
  EmptyState,
  Field,
  LoadingBlock,
  PageHeader,
  ProblemPanel,
  inputClassName,
} from '@/shared/ui';

export function ApprovalsPage() {
  const { hasAnyRole } = useAuth();
  const approvals = useApprovals('PENDING');
  const decide = useDecideApproval();
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [comment, setComment] = useState('');

  const mine = useMemo(() => {
    const rows = approvals.data ?? [];
    return rows.filter((request) => {
      if (request.nextLevel === 'N1') {
        return hasAnyRole('CHECKER_N1');
      }
      if (request.nextLevel === 'N2') {
        return hasAnyRole('CHECKER_N2');
      }
      return false;
    });
  }, [approvals.data, hasAnyRole]);

  const selected =
    mine.find((request) => request.transferId === selectedId) ?? mine[0] ?? null;

  async function decideOn(action: 'approve' | 'reject') {
    if (!selected) {
      return;
    }
    await decide.mutateAsync({
      transferId: selected.transferId,
      action,
      comment: comment || undefined,
    });
    setComment('');
    setSelectedId(null);
  }

  return (
    <div>
      <PageHeader
        title="File d'approbation"
        subtitle="Seules les demandes dont le prochain niveau correspond à vos rôles sont listées."
      />
      {approvals.isLoading ? <LoadingBlock /> : null}
      <ProblemPanel error={approvals.error ?? decide.error} />
      {mine.length === 0 && !approvals.isLoading ? (
        <EmptyState>Aucune demande en attente à votre niveau.</EmptyState>
      ) : (
        <div className="grid gap-6 lg:grid-cols-[1.2fr_1fr]">
          <div className="space-y-3">
            {mine.map((request) => (
              <button
                key={request.transferId}
                type="button"
                onClick={() => setSelectedId(request.transferId)}
                className={`w-full rounded-xl border px-4 py-3 text-left transition ${
                  selected?.transferId === request.transferId
                    ? 'border-kora-600 bg-kora-50'
                    : 'border-slate-200 bg-white hover:border-slate-300'
                }`}
              >
                <div className="flex items-center justify-between gap-3">
                  <p className="font-medium text-slate-900">{formatXof(request.amountXof)}</p>
                  <span className="rounded-full bg-amber-100 px-2 py-0.5 text-xs text-amber-900">
                    Niveau {request.nextLevel}
                  </span>
                </div>
                <p className="mt-1 font-mono text-xs text-slate-500">{request.transferId}</p>
                <p className="mt-1 text-sm text-slate-600">
                  Initiateur {request.makerId} · requis {request.requiredLevel}
                </p>
              </button>
            ))}
          </div>
          {selected ? <DecisionPanel request={selected} comment={comment} setComment={setComment} onDecide={decideOn} busy={decide.isPending} /> : null}
        </div>
      )}
    </div>
  );
}

function DecisionPanel({
  request,
  comment,
  setComment,
  onDecide,
  busy,
}: {
  request: Approval;
  comment: string;
  setComment: (value: string) => void;
  onDecide: (action: 'approve' | 'reject') => Promise<void>;
  busy: boolean;
}) {
  return (
    <Card className="space-y-4">
      <div>
        <h2 className="font-semibold text-slate-900">Décision</h2>
        <p className="mt-1 text-sm text-slate-600">
          Virement {request.transferId} · {formatXof(request.amountXof)} · prochain niveau{' '}
          {request.nextLevel}
        </p>
      </div>
      {(request.decisions ?? []).length > 0 ? (
        <div>
          <h3 className="text-sm font-medium text-slate-700">Décisions déjà prises</h3>
          <ul className="mt-2 space-y-2 text-sm">
            {request.decisions.map((decision, index) => (
              <li key={`${decision.approverId}-${index}`} className="rounded-lg bg-slate-50 px-3 py-2">
                {decision.level} · {decision.verdict} par {decision.approverId}
                {decision.comment ? ` — ${decision.comment}` : ''}
              </li>
            ))}
          </ul>
        </div>
      ) : null}
      <Field label="Commentaire" htmlFor="comment">
        <textarea
          id="comment"
          className={inputClassName('min-h-24')}
          value={comment}
          onChange={(event) => setComment(event.target.value)}
        />
      </Field>
      <div className="flex flex-wrap gap-2">
        <Button
          aria-label="Approuver la demande"
          disabled={busy}
          onClick={() => void onDecide('approve')}
        >
          Approuver
        </Button>
        <Button
          variant="danger"
          aria-label="Rejeter la demande"
          disabled={busy}
          onClick={() => void onDecide('reject')}
        >
          Rejeter
        </Button>
      </div>
    </Card>
  );
}
