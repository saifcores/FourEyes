import { Link } from 'react-router';

import { useAuth } from '@/app/auth';
import { useDashboard, useTransfers, type Dashboard } from '@/app/queries';
import { formatXof } from '@/shared/money';
import { transferLabel } from '@/shared/status';
import { Card, EmptyState, LoadingBlock, PageHeader, ProblemPanel, StatusBadge } from '@/shared/ui';

const percent = new Intl.NumberFormat('fr-FR', { style: 'percent', maximumFractionDigits: 1 });
const seconds = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 2 });

export type IndicatorVerdict = 'atteint' | 'manqué' | 'sans mesure';

export type IndicatorView = {
  label: string;
  value: string;
  target: string;
  verdict: IndicatorVerdict;
  detail?: string;
};

/** Compare les mesures du tableau de bord aux cibles de l'étude. */
export function indicatorViews(data: Dashboard): IndicatorView[] {
  return [
    {
      label: 'Transitions interdites',
      value: String(data.forbiddenTransitions),
      target: 'cible 0',
      verdict: data.forbiddenTransitions === 0 ? 'atteint' : 'manqué',
    },
    {
      label: "Approuvés par l'initiateur",
      value: String(data.selfApprovals),
      target: 'cible 0',
      verdict: data.selfApprovals === 0 ? 'atteint' : 'manqué',
      detail: `${data.refusedSelfApprovals} tentatives refusées`,
    },
    {
      label: 'Taux de traitement automatique',
      value: data.transfers === 0 ? '—' : percent.format(data.automaticRate),
      target: 'cible ≥ 80 %',
      verdict: data.transfers === 0 ? 'sans mesure' : data.automaticRate >= 0.8 ? 'atteint' : 'manqué',
    },
    {
      label: 'Délai médian',
      value:
        data.medianAutomaticSeconds == null ? '—' : `${seconds.format(data.medianAutomaticSeconds)} s`,
      target: 'cible < 5 s',
      verdict:
        data.medianAutomaticSeconds == null
          ? 'sans mesure'
          : data.medianAutomaticSeconds < 5
            ? 'atteint'
            : 'manqué',
    },
    {
      label: 'UNKNOWN résolus',
      value: data.unknownOrders === 0 ? '100 %' : `${data.unknownOrders} ouverts`,
      target: 'cible 100 %',
      verdict: data.unknownOrders === 0 ? 'atteint' : 'manqué',
    },
  ];
}

export function DashboardPage() {
  const { hasAnyRole } = useAuth();
  const dashboard = useDashboard();
  const transfers = useTransfers();
  const data = dashboard.data;

  return (
    <div>
      <PageHeader
        title="Tableau de bord"
        subtitle="Volumes et indicateurs lus dans chaque schéma, sans jointure entre modules."
      />
      {dashboard.isLoading ? <LoadingBlock /> : null}
      <ProblemPanel error={dashboard.error} />
      {data ? (
        <>
          <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-4">
            {data.volumesByStatus.map((volume) => (
              <Card key={volume.status}>
                <p className="text-xs uppercase tracking-wide text-slate-500">
                  {transferLabel(volume.status)}
                </p>
                <p className="mt-2 text-3xl font-semibold text-slate-900">{volume.count}</p>
              </Card>
            ))}
            {data.volumesByStatus.length === 0 ? (
              <Card>
                <p className="text-sm text-slate-500">Aucun virement pour l'instant.</p>
              </Card>
            ) : null}
          </div>

          <section aria-label="Indicateurs" className="mt-6 grid gap-4 md:grid-cols-2 xl:grid-cols-5">
            {indicatorViews(data).map((indicator) => (
              <Card key={indicator.label}>
                <p className="text-xs uppercase tracking-wide text-slate-500">{indicator.label}</p>
                <p className="mt-2 text-2xl font-semibold text-slate-900">{indicator.value}</p>
                <p className="mt-1 text-sm text-slate-500">{indicator.target}</p>
                <p
                  className={`mt-2 text-xs font-medium ${
                    indicator.verdict === 'atteint'
                      ? 'text-emerald-700'
                      : indicator.verdict === 'manqué'
                        ? 'text-rose-700'
                        : 'text-slate-500'
                  }`}
                >
                  {indicator.verdict}
                </p>
                {indicator.detail ? (
                  <p className="mt-1 text-xs text-slate-500">{indicator.detail}</p>
                ) : null}
              </Card>
            ))}
          </section>

          <div className="mt-6 grid gap-4 lg:grid-cols-3">
            {hasAnyRole('CHECKER_N1', 'CHECKER_N2') ? (
              <Card>
                <div className="flex items-center justify-between">
                  <h2 className="font-semibold text-slate-900">File d'approbation</h2>
                  <Link className="text-sm text-kora-700 hover:underline" to="/approvals">
                    Ouvrir
                  </Link>
                </div>
                <p className="mt-3 text-3xl font-semibold">{data.pendingApprovals}</p>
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
                <p className="mt-3 text-3xl font-semibold">{data.openAlerts}</p>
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
                <p className="mt-3 text-3xl font-semibold">{data.unknownOrders}</p>
                <p className="text-sm text-slate-500">
                  écart transit {formatXof(data.transitDifferenceXof)}
                </p>
              </Card>
            ) : null}
          </div>
        </>
      ) : null}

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
