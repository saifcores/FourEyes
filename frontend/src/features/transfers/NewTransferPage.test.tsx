import { render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('@/app/queries', () => ({
  useAccounts: () => ({
    isLoading: false,
    data: [
      {
        number: 'SN-KORA-000123',
        kycLevel: 'LEVEL_2',
        status: 'ACTIVE',
        bookBalanceXof: 50_000_000,
        heldXof: 0,
        availableBalanceXof: 50_000_000,
        dailyLimitXof: 20_000_000,
        consumedTodayXof: 0,
      },
    ],
  }),
  useBeneficiaries: () => ({
    isLoading: false,
    data: [
      {
        id: 'ben-1',
        name: 'Moustapha Fall',
        destination: 'SN-BICI-004211',
        channel: 'INTERBANK',
        registeredAt: '2026-01-01T00:00:00Z',
      },
    ],
  }),
  useCreateTransfer: () => ({
    isPending: false,
    error: null,
    mutateAsync: vi.fn(),
  }),
}));

import { NewTransferPage } from '@/features/transfers/NewTransferPage';

describe('NewTransferPage', () => {
  beforeEach(() => {
    vi.stubGlobal('crypto', { randomUUID: () => '11111111-2222-3333-4444-555555555555' });
  });

  it('keeps a stable idempotency key for the lifetime of the form', () => {
    const client = new QueryClient();
    const { rerender } = render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <NewTransferPage />
        </MemoryRouter>
      </QueryClientProvider>,
    );

    const first = screen.getByText(/Idempotency-Key/).textContent;
    rerender(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <NewTransferPage />
        </MemoryRouter>
      </QueryClientProvider>,
    );
    expect(screen.getByText(/Idempotency-Key/).textContent).toBe(first);
    expect(first).toContain('ui-11111111-2222-3333-4444-555555555555');
  });
});
