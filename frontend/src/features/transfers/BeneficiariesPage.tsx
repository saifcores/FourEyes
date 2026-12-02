import { useState } from 'react';

import { useBeneficiaries, useRegisterBeneficiary } from '@/app/queries';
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

export function BeneficiariesPage() {
  const beneficiaries = useBeneficiaries();
  const register = useRegisterBeneficiary();
  const [name, setName] = useState('');
  const [destination, setDestination] = useState('');
  const [channel, setChannel] = useState<'INTERNAL' | 'INTERBANK' | 'MOBILE_MONEY'>('INTERBANK');

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault();
    await register.mutateAsync({ name, destination, channel });
    setName('');
    setDestination('');
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Bénéficiaires"
        subtitle="Les bénéficiaires que vous pouvez créditer. Un nouveau bénéficiaire peut déclencher une revue conformité."
      />
      <div className="grid gap-6 lg:grid-cols-[1fr_320px]">
        <div>
          {beneficiaries.isLoading ? <LoadingBlock /> : null}
          <ProblemPanel error={beneficiaries.error} />
          {(beneficiaries.data ?? []).length === 0 && !beneficiaries.isLoading ? (
            <EmptyState>Aucun bénéficiaire enregistré.</EmptyState>
          ) : (
            <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
              <table className="min-w-full text-left text-sm">
                <thead className="bg-slate-50 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="px-4 py-3 font-medium">Nom</th>
                    <th className="px-4 py-3 font-medium">Destination</th>
                    <th className="px-4 py-3 font-medium">Canal</th>
                    <th className="px-4 py-3 font-medium">Enregistré</th>
                  </tr>
                </thead>
                <tbody>
                  {(beneficiaries.data ?? []).map((beneficiary) => (
                    <tr key={beneficiary.id} className="border-t border-slate-100">
                      <td className="px-4 py-3 font-medium">{beneficiary.name}</td>
                      <td className="px-4 py-3 font-mono text-xs">{beneficiary.destination}</td>
                      <td className="px-4 py-3">{beneficiary.channel}</td>
                      <td className="px-4 py-3 text-slate-500">
                        {new Date(beneficiary.registeredAt).toLocaleDateString('fr-SN')}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
        <Card>
          <h2 className="mb-4 font-semibold text-slate-900">Ajouter un bénéficiaire</h2>
          <form className="space-y-3" onSubmit={onSubmit}>
            <Field label="Nom" htmlFor="name">
              <input
                id="name"
                className={inputClassName()}
                value={name}
                required
                onChange={(event) => setName(event.target.value)}
              />
            </Field>
            <Field label="Destination" htmlFor="destination">
              <input
                id="destination"
                className={inputClassName()}
                value={destination}
                required
                onChange={(event) => setDestination(event.target.value)}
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
            <ProblemPanel error={register.error} />
            <Button type="submit" disabled={register.isPending}>
              Enregistrer
            </Button>
          </form>
        </Card>
      </div>
    </div>
  );
}
