import { render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";

const get = vi.fn();

vi.mock("@/app/api/client", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/app/api/client")>();
  return {
    ...actual,
    api: {
      GET: (...args: unknown[]) => get(...args),
      POST: vi.fn(),
      use: vi.fn(),
    },
    loadCredentials: () => ({ username: "moussa", password: "kora" }),
    saveCredentials: vi.fn(),
    clearCredentials: vi.fn(),
  };
});

import { AuthProvider, RequireRole } from "@/app/auth";

function renderWithRoles(roles: string[]) {
  get.mockResolvedValue({
    data: { username: "moussa", displayName: "Moussa Ba", roles },
    response: { ok: true, status: 200 },
  });
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={["/secret"]}>
        <Routes>
          <Route path="/dashboard" element={<p>tableau de bord</p>} />
          <Route
            path="/secret"
            element={
              <RequireRole roles={["CHECKER_N1"]}>
                <p>autorisé</p>
              </RequireRole>
            }
          />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
}

describe("RequireRole", () => {
  beforeEach(() => {
    get.mockReset();
  });

  it("affiche le contenu quand le rôle est présent", async () => {
    renderWithRoles(["CHECKER_N1"]);
    await waitFor(() =>
      expect(screen.getByText("autorisé")).toBeInTheDocument(),
    );
  });

  it("redirige vers le tableau de bord sinon", async () => {
    renderWithRoles(["MAKER"]);
    await waitFor(() =>
      expect(screen.getByText("tableau de bord")).toBeInTheDocument(),
    );
  });
});
