import { useState } from 'react';
import { Link } from 'react-router';

import { useOrders, useReconcile } from '@/app/queries';
import { formatXof } from '@/shared/money';
import {
  Button,
  Card,
  EmptyState,
  LoadingBlock,
  PageHeader,
  ProblemPanel,
} from '@/shared/ui';

export function OperationsPage() {
  const unknown = useOrders('UNKNOWN');
  const sent = useOrders('SENT');
  const reconcile = useReconcile();
  const [report, setReport] = useState<Awaited<ReturnType<typeof reconcile.mutateAsync>> | null>(
    null,
  );

  async function runReconciliation() {
    setReport(await reconcile.mutateAsync());
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Opérations"
        subtitle="Ordres encore ouverts et réconciliation avec le rail."
        actions={
          <Button onClick={() => void runReconciliation()} disabled={reconcile.isPending}>
            {reconcile.isPending ? 'Réconciliation…' : 'Lancer la réconciliation'}
          </Button>
        }
      />
      <ProblemPanel error={unknown.error ?? sent.error ?? reconcile.error} />
      {report ? (
        <Card>
          <h2 className="font-semibold text-slate-900">Dernier rapport</h2>
          <dl className="mt-3 grid gap-3 sm:grid-cols-2 lg:grid-cols-4 text-sm">
            <Metric label="Vérifiés" value={String(report.checked)} />
            <Metric label="Réglés" value={String(report.settled)} />
            <Metric label="Échoués" value={String(report.failed)} />
            <Metric label="Toujours ouverts" value={String(report.stillOpen)} />
            <Metric label="Transit" value={formatXof(report.transitBalanceXof)} />
            <Metric label="Ordres ouverts" value={formatXof(report.openOrdersTotalXof)} />
            <Metric label="Écart" value={formatXof(report.differenceXof)} />
          </dl>
        </Card>
      ) : null}
      <OrderSection title="Ordres UNKNOWN" query={unknown} />
      <OrderSection title="Ordres SENT" query={sent} />
    </div>
  );
}

function Metric({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <dt className="text-slate-500">{label}</dt>
      <dd className="font-semibold text-slate-900">{value}</dd>
    </div>
  );
}

function OrderSection({
  title,
  query,
}: {
  title: string;
  query: ReturnType<typeof useOrders>;
}) {
  return (
    <section>
      <h2 className="mb-3 text-lg font-semibold text-slate-900">{title}</h2>
      {query.isLoading ? <LoadingBlock /> : null}
      {(query.data ?? []).length === 0 && !query.isLoading ? (
        <EmptyState>Aucun ordre.</EmptyState>
      ) : (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500">
              <tr>
                <th className="px-4 py-3 font-medium">Virement</th>
                <th className="px-4 py-3 font-medium">Montant</th>
                <th className="px-4 py-3 font-medium">Canal</th>
                <th className="px-4 py-3 font-medium">Statut</th>
                <th className="px-4 py-3 font-medium">Envoyé</th>
              </tr>
            </thead>
            <tbody>
              {(query.data ?? []).map((order) => (
                <tr key={order.orderId} className="border-t border-slate-100">
                  <td className="px-4 py-3">
                    <Link
                      className="font-medium text-kora-700 hover:underline"
                      to={`/transfers/${order.transferId}`}
                    >
                      {order.transferId.slice(0, 8)}…
                    </Link>
                  </td>
                  <td className="px-4 py-3">{formatXof(order.amountXof)}</td>
                  <td className="px-4 py-3">{order.channel}</td>
                  <td className="px-4 py-3">{order.status}</td>
                  <td className="px-4 py-3 text-slate-500">
                    {new Date(order.sentAt).toLocaleString('fr-SN')}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
