import { useMemo, useState } from 'react';
import { Link } from 'react-router';

import { useTransfers, type Transfer } from '@/app/queries';
import { formatXof } from '@/shared/money';
import { transferLabel, type TransferStatus } from '@/shared/status';
import {
  Button,
  EmptyState,
  LoadingBlock,
  PageHeader,
  ProblemPanel,
  StatusBadge,
  inputClassName,
} from '@/shared/ui';

const ALL = 'ALL';

export function TransferListPage({
  title = 'Mes virements',
  subtitle = 'Les virements que vous avez initiés.',
  showCreate = true,
}: {
  title?: string;
  subtitle?: string;
  showCreate?: boolean;
}) {
  const transfers = useTransfers();
  const [status, setStatus] = useState<string>(ALL);

  const filtered = useMemo(() => {
    const rows = transfers.data ?? [];
    return status === ALL ? rows : rows.filter((transfer) => transfer.status === status);
  }, [transfers.data, status]);

  return (
    <div>
      <PageHeader
        title={title}
        subtitle={subtitle}
        actions={
          showCreate ? (
            <Link to="/transfers/new">
              <Button>Nouveau virement</Button>
            </Link>
          ) : undefined
        }
      />
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <label className="text-sm text-slate-600" htmlFor="status-filter">
          Filtrer par statut
        </label>
        <select
          id="status-filter"
          className={inputClassName('w-auto')}
          value={status}
          onChange={(event) => setStatus(event.target.value)}
        >
          <option value={ALL}>Tous</option>
          {(Object.keys(transferLabelMap()) as TransferStatus[]).map((value) => (
            <option key={value} value={value}>
              {transferLabel(value)}
            </option>
          ))}
        </select>
      </div>
      {transfers.isLoading ? <LoadingBlock /> : null}
      <ProblemPanel error={transfers.error} />
      {!transfers.isLoading && filtered.length === 0 ? (
        <EmptyState>Aucun virement pour ce filtre.</EmptyState>
      ) : (
        <TransferTable rows={filtered} />
      )}
    </div>
  );
}

function TransferTable({ rows }: { rows: Transfer[] }) {
  return (
    <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
      <table className="min-w-full text-left text-sm">
        <thead className="bg-slate-50 text-xs uppercase tracking-wide text-slate-500">
          <tr>
            <th className="px-4 py-3 font-medium">Bénéficiaire</th>
            <th className="px-4 py-3 font-medium">Compte</th>
            <th className="px-4 py-3 font-medium">Montant</th>
            <th className="px-4 py-3 font-medium">Canal</th>
            <th className="px-4 py-3 font-medium">Statut</th>
            <th className="px-4 py-3 font-medium">Mis à jour</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((transfer) => (
            <tr key={transfer.id} className="border-t border-slate-100">
              <td className="px-4 py-3">
                <Link
                  className="font-medium text-kora-700 hover:underline"
                  to={`/transfers/${transfer.id}`}
                >
                  {transfer.beneficiaryName}
                </Link>
              </td>
              <td className="px-4 py-3 font-mono text-xs">{transfer.debtorAccount}</td>
              <td className="px-4 py-3">{formatXof(transfer.amountXof)}</td>
              <td className="px-4 py-3">{transfer.channel}</td>
              <td className="px-4 py-3">
                <StatusBadge status={transfer.status} />
              </td>
              <td className="px-4 py-3 text-slate-500">
                {new Date(transfer.updatedAt).toLocaleString('fr-SN')}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function transferLabelMap(): Record<TransferStatus, string> {
  return {
    DRAFT: '',
    SUBMITTED: '',
    PENDING_APPROVAL: '',
    APPROVED: '',
    PROCESSING: '',
    SETTLED: '',
    FAILED: '',
    UNKNOWN: '',
    REJECTED: '',
    CANCELLED: '',
  };
}
