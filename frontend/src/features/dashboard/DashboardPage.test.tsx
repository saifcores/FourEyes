import { render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router";
import { describe, expect, it, vi } from "vitest";

import type { Dashboard } from "@/app/queries";

const fixture: Dashboard = {
  volumesByStatus: [
    { status: "SETTLED", count: 8 },
    { status: "REJECTED", count: 2 },
  ],
  transfers: 10,
  automaticTransfers: 9,
  automaticRate: 0.9,
  medianAutomaticSeconds: 0.87,
  forbiddenTransitions: 0,
  pendingApprovals: 3,
  selfApprovals: 0,
  refusedSelfApprovals: 21,
  openAlerts: 1,
  unknownOrders: 0,
  transitBalanceXof: 0,
  openOrdersTotalXof: 0,
  transitDifferenceXof: 0,
};

vi.mock("@/app/auth", () => ({
  useAuth: () => ({
    hasAnyRole: () => true,
  }),
}));

vi.mock("@/app/queries", async () => {
  const actual =
    await vi.importActual<typeof import("@/app/queries")>("@/app/queries");
  return {
    ...actual,
    useDashboard: () => ({ isLoading: false, error: null, data: fixture }),
    useTransfers: () => ({
      isLoading: false,
      data: [
        {
          id: "tr-1",
          beneficiaryName: "Awa Diop",
          amountXof: 100_000,
          status: "SETTLED",
        },
      ],
    }),
  };
});

import { DashboardPage } from "@/features/dashboard/DashboardPage";

describe("DashboardPage", () => {
  it("renders volumes and indicator targets from the dashboard payload", () => {
    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
          <DashboardPage />
        </MemoryRouter>
      </QueryClientProvider>,
    );

    expect(screen.getAllByText("Réglé").length).toBeGreaterThan(0);
    expect(screen.getByText("8")).toBeInTheDocument();
    expect(
      screen.getByText((text) => text.replace(/\u00a0/g, " ") === "90 %"),
    ).toBeInTheDocument();
    expect(screen.getByText("0,87 s")).toBeInTheDocument();
    expect(screen.getByText("21 tentatives refusées")).toBeInTheDocument();
    expect(screen.getByText("100 %")).toBeInTheDocument();
    expect(screen.getAllByText("atteint").length).toBeGreaterThanOrEqual(4);
    expect(screen.getByText("Awa Diop")).toBeInTheDocument();
    expect(screen.getAllByRole("link", { name: "Ouvrir" })).toHaveLength(3);
  });
});
