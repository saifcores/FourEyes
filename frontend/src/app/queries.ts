import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { api, throwIfError } from '@/app/api/client';
import type { components } from '@/app/api/schema';
import { isFinalStatus } from '@/shared/status';

export type Transfer = components['schemas']['TransferResponse'];
export type Approval = components['schemas']['ApprovalResponse'];
export type Case = components['schemas']['CaseResponse'];
export type Order = components['schemas']['OrderResponse'];
export type Account = components['schemas']['AccountResponse'];
export type Beneficiary = components['schemas']['BeneficiaryResponse'];
export type Dashboard = components['schemas']['DashboardResponse'];

export function useDashboard() {
  return useQuery({
    queryKey: ['dashboard'],
    queryFn: async () => throwIfError(await api.GET('/api/dashboard')),
    refetchInterval: 5_000,
  });
}

export function useTransfers(limit = 200) {
  return useQuery({
    queryKey: ['transfers', limit],
    queryFn: async () => throwIfError(await api.GET('/api/transfers', { params: { query: { limit } } })),
    refetchInterval: (query) =>
      (query.state.data ?? []).some((transfer) => !isFinalStatus(transfer.status)) ? 2_000 : false,
  });
}

export function useTransfer(id: string | undefined) {
  return useQuery({
    queryKey: ['transfer', id],
    enabled: Boolean(id),
    queryFn: async () =>
      throwIfError(await api.GET('/api/transfers/{id}', { params: { path: { id: id! } } })),
    refetchInterval: (query) => {
      const status = query.state.data?.transfer.status;
      return status && !isFinalStatus(status) ? 2_000 : false;
    },
  });
}

export function useAccounts() {
  return useQuery({
    queryKey: ['accounts'],
    queryFn: async () => throwIfError(await api.GET('/api/accounts', { params: { query: { limit: 200 } } })),
  });
}

export function useBeneficiaries() {
  return useQuery({
    queryKey: ['beneficiaries'],
    queryFn: async () => throwIfError(await api.GET('/api/beneficiaries')),
  });
}

export function useApprovals(status: components['schemas']['ApprovalResponse']['status'] = 'PENDING') {
  return useQuery({
    queryKey: ['approvals', status],
    queryFn: async () =>
      throwIfError(await api.GET('/api/approvals', { params: { query: { status, limit: 200 } } })),
    refetchInterval: status === 'PENDING' ? 2_000 : false,
  });
}

export function useComplianceCases(
  status: components['schemas']['CaseResponse']['status'] = 'IN_REVIEW',
) {
  return useQuery({
    queryKey: ['compliance', status],
    queryFn: async () =>
      throwIfError(
        await api.GET('/api/compliance/cases', { params: { query: { status, limit: 200 } } }),
      ),
    refetchInterval: status === 'IN_REVIEW' ? 2_000 : false,
  });
}

export function useOrders(status?: components['schemas']['OrderResponse']['status']) {
  return useQuery({
    queryKey: ['orders', status ?? 'ALL'],
    queryFn: async () =>
      throwIfError(
        await api.GET('/api/settlement/orders', {
          params: { query: status ? { status, limit: 200 } : { limit: 200 } },
        }),
      ),
    refetchInterval: 2_000,
  });
}

export function useCreateTransfer() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: async (input: {
      body: components['schemas']['CreateTransferRequest'];
      idempotencyKey: string;
    }) =>
      throwIfError(
        await api.POST('/api/transfers', {
          body: input.body,
          params: { header: { 'Idempotency-Key': input.idempotencyKey } },
        }),
      ),
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ['transfers'] });
      await client.invalidateQueries({ queryKey: ['accounts'] });
    },
  });
}

export function useCancelTransfer() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: async (id: string) =>
      throwIfError(await api.POST('/api/transfers/{id}/cancel', { params: { path: { id } } })),
    onSuccess: async (_data, id) => {
      await client.invalidateQueries({ queryKey: ['transfers'] });
      await client.invalidateQueries({ queryKey: ['transfer', id] });
      await client.invalidateQueries({ queryKey: ['accounts'] });
    },
  });
}

export function useSubmitTransfer() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: async (id: string) =>
      throwIfError(await api.POST('/api/transfers/{id}/submit', { params: { path: { id } } })),
    onSuccess: async (_data, id) => {
      await client.invalidateQueries({ queryKey: ['transfers'] });
      await client.invalidateQueries({ queryKey: ['transfer', id] });
    },
  });
}

export function useRegisterBeneficiary() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: async (body: components['schemas']['RegisterBeneficiaryRequest']) =>
      throwIfError(await api.POST('/api/beneficiaries', { body })),
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ['beneficiaries'] });
    },
  });
}

export function useDecideApproval() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: async (input: {
      transferId: string;
      action: 'approve' | 'reject';
      comment?: string;
    }) => {
      const path =
        input.action === 'approve'
          ? '/api/approvals/{transferId}/approve'
          : '/api/approvals/{transferId}/reject';
      return throwIfError(
        await api.POST(path, {
          params: { path: { transferId: input.transferId } },
          body: { comment: input.comment },
        }),
      );
    },
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ['approvals'] });
      await client.invalidateQueries({ queryKey: ['transfers'] });
    },
  });
}

export function useReviewCase() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: async (input: {
      transferId: string;
      action: 'clear' | 'reject';
      comment: string;
    }) => {
      const path =
        input.action === 'clear'
          ? '/api/compliance/cases/{transferId}/clear'
          : '/api/compliance/cases/{transferId}/reject';
      return throwIfError(
        await api.POST(path, {
          params: { path: { transferId: input.transferId } },
          body: { comment: input.comment },
        }),
      );
    },
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ['compliance'] });
      await client.invalidateQueries({ queryKey: ['transfers'] });
    },
  });
}

export function useReconcile() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: async () => throwIfError(await api.POST('/api/settlement/reconciliation')),
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ['orders'] });
      await client.invalidateQueries({ queryKey: ['transfers'] });
    },
  });
}
