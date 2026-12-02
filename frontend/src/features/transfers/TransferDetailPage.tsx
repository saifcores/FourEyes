import { Link, useParams } from 'react-router';

import { useCancelTransfer, useSubmitTransfer, useTransfer } from '@/app/queries';
import { formatXof } from '@/shared/money';
import {
  Button,
  Card,
  EmptyState,
  HistoryTimeline,
  LoadingBlock,
  PageHeader,
  ProblemPanel,
  StatusBadge,
} from '@/shared/ui';

export function TransferDetailPage() {
  const { id } = useParams();
  const details = useTransfer(id);
  const cancel = useCancelTransfer();
  const submit = useSubmitTransfer();
  const transfer = details.data?.transfer;
  const history = details.data?.history ?? [];

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <PageHeader
        title={transfer?.beneficiaryName ?? 'Détail du virement'}
        subtitle={transfer ? transfer.id : id}
        actions={
          <Link to="/transfers" className="text-sm text-kora-700 hover:underline">
            Retour à la liste
          </Link>
        }
      />
      {details.isLoading ? <LoadingBlock /> : null}
      <ProblemPanel error={details.error ?? cancel.error ?? submit.error} />
      {!details.isLoading && !transfer ? <EmptyState>Virement introuvable.</EmptyState> : null}
      {transfer ? (
        <>
          <Card className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <StatusBadge status={transfer.status} />
              <p className="text-2xl font-semibold">{formatXof(transfer.amountXof)}</p>
            </div>
            <dl className="grid gap-3 sm:grid-cols-2 text-sm">
              <div>
                <dt className="text-slate-500">Compte débiteur</dt>
                <dd className="font-mono">{transfer.debtorAccount}</dd>
              </div>
              <div>
                <dt className="text-slate-500">Canal</dt>
                <dd>{transfer.channel}</dd>
              </div>
              <div>
                <dt className="text-slate-500">Initiateur</dt>
                <dd>{transfer.makerId}</dd>
              </div>
              <div>
                <dt className="text-slate-500">Motif de rejet</dt>
                <dd>{transfer.rejectionReason ?? '—'}</dd>
              </div>
            </dl>
            <div className="flex flex-wrap gap-2 pt-2">
              {transfer.status === 'DRAFT' ? (
                <Button
                  onClick={() => submit.mutate(transfer.id)}
                  disabled={submit.isPending}
                  aria-label="Soumettre le virement"
                >
                  Soumettre
                </Button>
              ) : null}
              {transfer.status === 'DRAFT' ||
              transfer.status === 'SUBMITTED' ||
              transfer.status === 'PENDING_APPROVAL' ? (
                <Button
                  variant="danger"
                  onClick={() => cancel.mutate(transfer.id)}
                  disabled={cancel.isPending}
                  aria-label="Annuler le virement"
                >
                  Annuler
                </Button>
              ) : null}
            </div>
          </Card>
          <Card>
            <h2 className="mb-4 font-semibold text-slate-900">Historique</h2>
            <HistoryTimeline history={history} />
          </Card>
        </>
      ) : null}
    </div>
  );
}
