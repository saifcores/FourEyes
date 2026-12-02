import { expect, test, type Page } from '@playwright/test';

async function login(page: Page, username: string) {
  await page.goto('/login');
  await page.getByLabel('Identifiant').fill(username);
  await page.getByLabel('Mot de passe').fill('kora');
  await page.getByRole('button', { name: 'Se connecter' }).click();
  await expect(page.getByText(new RegExp(`^${username} ·`))).toBeVisible();
}

test('approbation N1 jusqu’à SETTLED, puis refus SELF_APPROVAL', async ({ page, request }) => {
  await login(page, 'aissatou');
  await page.getByRole('link', { name: 'Nouveau virement' }).click();
  await page.getByLabel('Montant (XOF entier)').fill('2000000');
  await page.getByRole('button', { name: 'Créer et soumettre' }).click();
  await expect(page.getByText('En attente de validation')).toBeVisible({ timeout: 20_000 });
  const transferUrl = page.url();
  const transferId = transferUrl.split('/').at(-1)!;

  await page.getByRole('button', { name: 'Se déconnecter' }).click();
  await login(page, 'moussa');
  await page.getByRole('link', { name: 'Approbations' }).click();
  await page.getByText(transferId).click();
  await Promise.all([
    page.waitForResponse(
      (response) =>
        response.url().includes(`/api/approvals/${transferId}/approve`) && response.ok(),
    ),
    page.getByRole('button', { name: 'Approuver la demande' }).click(),
  ]);

  await page.goto(`/transfers/${transferId}`);
  await expect(page.getByText('Réglé')).toBeVisible({ timeout: 30_000 });

  await page.getByRole('button', { name: 'Se déconnecter' }).click();
  await login(page, 'aissatou');
  await page.getByRole('link', { name: 'Nouveau virement' }).click();
  await page.getByLabel('Montant (XOF entier)').fill('2000000');
  await page.getByRole('button', { name: 'Créer et soumettre' }).click();
  await expect(page.getByText('En attente de validation')).toBeVisible({ timeout: 20_000 });
  const secondId = page.url().split('/').at(-1)!;

  const refused = await request.post(`http://localhost:8080/api/approvals/${secondId}/approve`, {
    headers: {
      Authorization: `Basic ${Buffer.from('aissatou:kora').toString('base64')}`,
      'Content-Type': 'application/json',
    },
    data: { comment: 'Je valide moi-même' },
  });
  expect(refused.status()).toBe(403);
  expect(await refused.json()).toMatchObject({ code: 'SELF_APPROVAL' });
});
