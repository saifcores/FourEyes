const formatter = new Intl.NumberFormat('fr-SN', {
  style: 'currency',
  currency: 'XOF',
  maximumFractionDigits: 0,
});

/** Affiche un montant entier XOF sans jamais passer par un flottant. */
export function formatXof(amountXof: number): string {
  return formatter.format(amountXof);
}
