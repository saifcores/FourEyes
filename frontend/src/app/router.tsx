import { createBrowserRouter } from "react-router";

import { RequireAuth, RequireRole } from "@/app/auth";
import { AppLayout } from "@/app/layout";
import { ApprovalsPage } from "@/features/approvals/ApprovalsPage";
import { LoginPage } from "@/features/auth/LoginPage";
import { LaunchPage } from "@/features/launch/LaunchPage";
import { CompliancePage } from "@/features/compliance/CompliancePage";
import { DashboardPage } from "@/features/dashboard/DashboardPage";
import { OperationsPage } from "@/features/operations/OperationsPage";
import { BeneficiariesPage } from "@/features/transfers/BeneficiariesPage";
import { NewTransferPage } from "@/features/transfers/NewTransferPage";
import { TransferDetailPage } from "@/features/transfers/TransferDetailPage";
import { TransferListPage } from "@/features/transfers/TransferListPage";

export const router = createBrowserRouter([
  {
    path: "/",
    element: <LaunchPage />,
  },
  {
    path: "/login",
    element: <LoginPage />,
  },
  {
    element: (
      <RequireAuth>
        <AppLayout />
      </RequireAuth>
    ),
    children: [
      { path: "/dashboard", element: <DashboardPage /> },
      {
        path: "/transfers",
        element: (
          <RequireRole roles={["MAKER"]}>
            <TransferListPage />
          </RequireRole>
        ),
      },
      {
        path: "/transfers/new",
        element: (
          <RequireRole roles={["MAKER"]}>
            <NewTransferPage />
          </RequireRole>
        ),
      },
      {
        path: "/transfers/all",
        element: (
          <RequireRole roles={["OPERATIONS"]}>
            <TransferListPage
              title="Tous les virements"
              subtitle="Vue opérations sur l'ensemble des virements visibles."
              showCreate={false}
            />
          </RequireRole>
        ),
      },
      {
        path: "/transfers/:id",
        element: <TransferDetailPage />,
      },
      {
        path: "/beneficiaries",
        element: (
          <RequireRole roles={["MAKER"]}>
            <BeneficiariesPage />
          </RequireRole>
        ),
      },
      {
        path: "/approvals",
        element: (
          <RequireRole roles={["CHECKER_N1", "CHECKER_N2"]}>
            <ApprovalsPage />
          </RequireRole>
        ),
      },
      {
        path: "/compliance",
        element: (
          <RequireRole roles={["COMPLIANCE"]}>
            <CompliancePage />
          </RequireRole>
        ),
      },
      {
        path: "/operations",
        element: (
          <RequireRole roles={["OPERATIONS"]}>
            <OperationsPage />
          </RequireRole>
        ),
      },
    ],
  },
]);
