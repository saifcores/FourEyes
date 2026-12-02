import { Link } from 'react-router';

import { useAuth } from '@/app/auth';
import {
  useApprovals,
  useComplianceCases,
  useOrders,
  useTransfers,
} from '@/app/queries';
import { formatXof } from '@/shared/money';
import { transferLabel, type TransferStatus } from '@/shared/status';
import { Card, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '@/shared/ui';

export function DashboardPage() {
  const { hasAnyRole } = useAuth();
  const transfers = useTransfers();
  const approvals = useApprovals('PENDING');
  const cases = useComplianceCases('IN_REVIEW');
  const unknownOrders = useOrders('UNKNOWN');

  const byStatus = (transfers.data ?? []).reduce<Partial<Record<TransferStatus, number>>>(
    (acc, transfer) => {
      acc[transfer.status] = (acc[transfer.status] ?? 0) + 1;
      return acc;
    },
    {},
  );

  return (
    <div>
      <PageHeader
        title="Tableau de bord"
        subtitle="Compteurs calculés côté client à partir des listes de l'API."
      />
      {transfers.isLoading ? <LoadingBlock /> : null}
      {transfers.isError ? <EmptyState>Impossible de charger les virements.</EmptyState> : null}
      <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-4">
        {(Object.entries(byStatus) as Array<[TransferStatus, number]>).map(([status, count]) => (
          <Card key={status}>
            <p className="text-xs uppercase tracking-wide text-slate-500">{transferLabel(status)}</p>
            <p className="mt-2 text-3xl font-semibold text-slate-900">{count}</p>
          </Card>
        ))}
        {Object.keys(byStatus).length === 0 && !transfers.isLoading ? (
          <Card>
            <p className="text-sm text-slate-500">Aucun virement pour l'instant.</p>
          </Card>
        ) : null}
      </div>

      <div className="mt-6 grid gap-4 lg:grid-cols-3">
        {hasAnyRole('CHECKER_N1', 'CHECKER_N2') ? (
          <Card>
            <div className="flex items-center justify-between">
              <h2 className="font-semibold text-slate-900">File d'approbation</h2>
              <Link className="text-sm text-kora-700 hover:underline" to="/approvals">
                Ouvrir
              </Link>
            </div>
            <p className="mt-3 text-3xl font-semibold">{approvals.data?.length ?? '—'}</p>
            <p className="text-sm text-slate-500">demandes en attente</p>
          </Card>
        ) : null}
        {hasAnyRole('COMPLIANCE') ? (
          <Card>
            <div className="flex items-center justify-between">
              <h2 className="font-semibold text-slate-900">Revue conformité</h2>
              <Link className="text-sm text-kora-700 hover:underline" to="/compliance">
                Ouvrir
              </Link>
            </div>
            <p className="mt-3 text-3xl font-semibold">{cases.data?.length ?? '—'}</p>
            <p className="text-sm text-slate-500">dossiers en revue</p>
          </Card>
        ) : null}
        {hasAnyRole('OPERATIONS') ? (
          <Card>
            <div className="flex items-center justify-between">
              <h2 className="font-semibold text-slate-900">Ordres UNKNOWN</h2>
              <Link className="text-sm text-kora-700 hover:underline" to="/operations">
                Ouvrir
              </Link>
            </div>
            <p className="mt-3 text-3xl font-semibold">{unknownOrders.data?.length ?? '—'}</p>
            <p className="text-sm text-slate-500">à réconcilier</p>
          </Card>
        ) : null}
      </div>

      {hasAnyRole('MAKER', 'OPERATIONS') ? (
        <Card className="mt-6">
          <h2 className="mb-4 font-semibold text-slate-900">Derniers virements</h2>
          {(transfers.data ?? []).length === 0 ? (
            <EmptyState>Aucun virement.</EmptyState>
          ) : (
            <div className="overflow-x-auto">
              <table className="min-w-full text-left text-sm">
                <thead className="border-b border-slate-200 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="px-2 py-2 font-medium">Bénéficiaire</th>
                    <th className="px-2 py-2 font-medium">Montant</th>
                    <th className="px-2 py-2 font-medium">Statut</th>
                  </tr>
                </thead>
                <tbody>
                  {(transfers.data ?? []).slice(0, 8).map((transfer) => (
                    <tr key={transfer.id} className="border-b border-slate-100">
                      <td className="px-2 py-2">
                        <Link
                          className="font-medium text-kora-700 hover:underline"
                          to={`/transfers/${transfer.id}`}
                        >
                          {transfer.beneficiaryName}
                        </Link>
                      </td>
                      <td className="px-2 py-2">{formatXof(transfer.amountXof)}</td>
                      <td className="px-2 py-2">
                        <StatusBadge status={transfer.status} />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Card>
      ) : null}
    </div>
  );
}
