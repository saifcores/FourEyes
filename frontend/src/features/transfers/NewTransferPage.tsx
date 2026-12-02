import { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router';

import {
  useAccounts,
  useBeneficiaries,
  useCreateTransfer,
} from '@/app/queries';
import { formatXof } from '@/shared/money';
import {
  Button,
  Card,
  Field,
  LoadingBlock,
  PageHeader,
  ProblemPanel,
  inputClassName,
} from '@/shared/ui';

function newIdempotencyKey(): string {
  return `ui-${crypto.randomUUID()}`;
}

export function NewTransferPage() {
  const navigate = useNavigate();
  const accounts = useAccounts();
  const beneficiaries = useBeneficiaries();
  const create = useCreateTransfer();
  const [idempotencyKey] = useState(newIdempotencyKey);
  const [debtorAccount, setDebtorAccount] = useState('');
  const [beneficiaryId, setBeneficiaryId] = useState('');
  const [amountXof, setAmountXof] = useState('150000');
  const [channel, setChannel] = useState<'INTERNAL' | 'INTERBANK' | 'MOBILE_MONEY'>('INTERBANK');
  const [submitNow, setSubmitNow] = useState(true);

  useEffect(() => {
    if (!debtorAccount && accounts.data?.[0]) {
      setDebtorAccount(accounts.data[0].number);
    }
  }, [accounts.data, debtorAccount]);

  useEffect(() => {
    if (!beneficiaryId && beneficiaries.data?.[0]) {
      setBeneficiaryId(beneficiaries.data[0].id);
    }
  }, [beneficiaries.data, beneficiaryId]);

  const selectedAccount = useMemo(
    () => (accounts.data ?? []).find((account) => account.number === debtorAccount),
    [accounts.data, debtorAccount],
  );
  const selectedBeneficiary = useMemo(
    () => (beneficiaries.data ?? []).find((beneficiary) => beneficiary.id === beneficiaryId),
    [beneficiaries.data, beneficiaryId],
  );

  useEffect(() => {
    if (selectedBeneficiary) {
      setChannel(selectedBeneficiary.channel);
    }
  }, [selectedBeneficiary]);

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault();
    const amount = Number.parseInt(amountXof.replace(/\s/g, ''), 10);
    const transfer = await create.mutateAsync({
      idempotencyKey,
      body: {
        debtorAccount,
        beneficiaryId,
        amountXof: amount,
        channel,
        submit: submitNow,
      },
    });
    navigate(`/transfers/${transfer.id}`);
  }

  return (
    <div className="mx-auto max-w-2xl">
      <PageHeader
        title="Nouveau virement"
        subtitle="La clé d'idempotence est figée pour ce formulaire : un double-clic ne crée pas deux virements."
      />
      {accounts.isLoading || beneficiaries.isLoading ? <LoadingBlock /> : null}
      <Card>
        <form className="space-y-4" onSubmit={onSubmit}>
          <Field
            label="Compte débiteur"
            htmlFor="debtorAccount"
            hint={
              selectedAccount
                ? `Disponible ${formatXof(selectedAccount.availableBalanceXof)} · plafond du jour ${formatXof(selectedAccount.consumedTodayXof)} / ${formatXof(selectedAccount.dailyLimitXof)} · ${selectedAccount.kycLevel}`
                : undefined
            }
          >
            <select
              id="debtorAccount"
              className={inputClassName()}
              value={debtorAccount}
              required
              onChange={(event) => setDebtorAccount(event.target.value)}
            >
              {(accounts.data ?? []).map((account) => (
                <option key={account.number} value={account.number}>
                  {account.number} — {formatXof(account.availableBalanceXof)} disponible
                </option>
              ))}
            </select>
          </Field>
          <Field label="Bénéficiaire" htmlFor="beneficiaryId">
            <select
              id="beneficiaryId"
              className={inputClassName()}
              value={beneficiaryId}
              required
              onChange={(event) => {
                const next = event.target.value;
                setBeneficiaryId(next);
                const match = (beneficiaries.data ?? []).find((beneficiary) => beneficiary.id === next);
                if (match) {
                  setChannel(match.channel);
                }
              }}
            >
              {(beneficiaries.data ?? []).map((beneficiary) => (
                <option key={beneficiary.id} value={beneficiary.id}>
                  {beneficiary.name} ({beneficiary.channel})
                </option>
              ))}
            </select>
          </Field>
          <Field label="Montant (XOF entier)" htmlFor="amountXof">
            <input
              id="amountXof"
              className={inputClassName()}
              inputMode="numeric"
              pattern="[0-9]+"
              value={amountXof}
              required
              onChange={(event) => setAmountXof(event.target.value)}
            />
          </Field>
          <Field label="Canal" htmlFor="channel">
            <select
              id="channel"
              className={inputClassName()}
              value={channel}
              onChange={(event) =>
                setChannel(event.target.value as 'INTERNAL' | 'INTERBANK' | 'MOBILE_MONEY')
              }
            >
              <option value="INTERBANK">Interbancaire</option>
              <option value="MOBILE_MONEY">Mobile money</option>
              <option value="INTERNAL">Interne</option>
            </select>
          </Field>
          <label className="flex items-center gap-2 text-sm text-slate-700">
            <input
              type="checkbox"
              checked={submitNow}
              onChange={(event) => setSubmitNow(event.target.checked)}
            />
            Soumettre immédiatement (sinon brouillon)
          </label>
          <p className="rounded-lg bg-slate-50 px-3 py-2 font-mono text-xs text-slate-500">
            Idempotency-Key : {idempotencyKey}
          </p>
          <ProblemPanel error={create.error} />
          <div className="flex gap-3">
            <Button type="submit" disabled={create.isPending || !debtorAccount || !beneficiaryId}>
              {create.isPending ? 'Envoi…' : submitNow ? 'Créer et soumettre' : 'Enregistrer le brouillon'}
            </Button>
          </div>
        </form>
      </Card>
    </div>
  );
}
