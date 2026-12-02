import { useState } from 'react';

import { useComplianceCases, useReviewCase, type Case } from '@/app/queries';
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

export function CompliancePage() {
  const cases = useComplianceCases('IN_REVIEW');
  const review = useReviewCase();
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [comment, setComment] = useState('');
  const selected =
    (cases.data ?? []).find((entry) => entry.transferId === selectedId) ??
    cases.data?.[0] ??
    null;

  async function decide(action: 'clear' | 'reject') {
    if (!selected || !comment.trim()) {
      return;
    }
    await review.mutateAsync({
      transferId: selected.transferId,
      action,
      comment: comment.trim(),
    });
    setComment('');
    setSelectedId(null);
  }

  return (
    <div>
      <PageHeader
        title="Revue conformité"
        subtitle="Dossiers IN_REVIEW issus du filtrage sanctions ou d'un signal de fraude."
      />
      {cases.isLoading ? <LoadingBlock /> : null}
      <ProblemPanel error={cases.error ?? review.error} />
      {(cases.data ?? []).length === 0 && !cases.isLoading ? (
        <EmptyState>Aucun dossier en revue.</EmptyState>
      ) : (
        <div className="grid gap-6 lg:grid-cols-[1.2fr_1fr]">
          <div className="space-y-3">
            {(cases.data ?? []).map((entry) => (
              <button
                key={entry.transferId}
                type="button"
                onClick={() => setSelectedId(entry.transferId)}
                className={`w-full rounded-xl border px-4 py-3 text-left ${
                  selected?.transferId === entry.transferId
                    ? 'border-kora-600 bg-kora-50'
                    : 'border-slate-200 bg-white hover:border-slate-300'
                }`}
              >
                <p className="font-medium text-slate-900">{entry.beneficiaryName}</p>
                <p className="mt-1 text-sm text-slate-600">
                  {formatXof(entry.amountXof)} · {entry.debtorAccount}
                </p>
                <p className="mt-2 text-xs text-amber-900">{entry.alertDetails}</p>
              </button>
            ))}
          </div>
          {selected ? (
            <ReviewPanel
              screeningCase={selected}
              comment={comment}
              setComment={setComment}
              onDecide={decide}
              busy={review.isPending}
            />
          ) : null}
        </div>
      )}
    </div>
  );
}

function ReviewPanel({
  screeningCase,
  comment,
  setComment,
  onDecide,
  busy,
}: {
  screeningCase: Case;
  comment: string;
  setComment: (value: string) => void;
  onDecide: (action: 'clear' | 'reject') => Promise<void>;
  busy: boolean;
}) {
  return (
    <Card className="space-y-4">
      <div>
        <h2 className="font-semibold text-slate-900">{screeningCase.beneficiaryName}</h2>
        <p className="mt-1 text-sm text-slate-600">{screeningCase.alertDetails}</p>
      </div>
      <Field label="Commentaire obligatoire" htmlFor="review-comment">
        <textarea
          id="review-comment"
          className={inputClassName('min-h-28')}
          value={comment}
          required
          onChange={(event) => setComment(event.target.value)}
        />
      </Field>
      <div className="flex flex-wrap gap-2">
        <Button
          aria-label="Lever l'alerte"
          disabled={busy || !comment.trim()}
          onClick={() => void onDecide('clear')}
        >
          Lever l'alerte
        </Button>
        <Button
          variant="danger"
          aria-label="Confirmer l'alerte"
          disabled={busy || !comment.trim()}
          onClick={() => void onDecide('reject')}
        >
          Confirmer l'alerte
        </Button>
      </div>
    </Card>
  );
}
