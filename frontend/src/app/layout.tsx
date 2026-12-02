import { NavLink, Outlet } from 'react-router';

import { useAuth, type Role } from '@/app/auth';
import { Button } from '@/shared/ui';

type NavItem = {
  to: string;
  label: string;
  roles?: Role[];
};

const NAV: NavItem[] = [
  { to: '/', label: 'Tableau de bord' },
  { to: '/transfers', label: 'Mes virements', roles: ['MAKER'] },
  { to: '/transfers/new', label: 'Nouveau virement', roles: ['MAKER'] },
  { to: '/beneficiaries', label: 'Bénéficiaires', roles: ['MAKER'] },
  { to: '/approvals', label: 'Approbations', roles: ['CHECKER_N1', 'CHECKER_N2'] },
  { to: '/compliance', label: 'Conformité', roles: ['COMPLIANCE'] },
  { to: '/operations', label: 'Opérations', roles: ['OPERATIONS'] },
  { to: '/transfers/all', label: 'Tous les virements', roles: ['OPERATIONS'] },
];

export function AppLayout() {
  const { user, logout, hasAnyRole } = useAuth();
  const items = NAV.filter((item) => !item.roles || hasAnyRole(...item.roles));

  return (
    <div className="min-h-screen lg:grid lg:grid-cols-[240px_1fr]">
      <aside className="border-b border-slate-200 bg-kora-800 text-white lg:border-b-0 lg:border-r">
        <div className="px-5 py-6">
          <p className="text-xs uppercase tracking-[0.2em] text-kora-100">Banque Kora</p>
          <h1 className="mt-1 text-lg font-semibold">Back-office</h1>
        </div>
        <nav aria-label="Navigation principale" className="space-y-1 px-3 pb-6">
          {items.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === '/' || item.to === '/transfers'}
              className={({ isActive }) =>
                `block rounded-lg px-3 py-2 text-sm ${
                  isActive ? 'bg-white/15 font-medium' : 'text-kora-100 hover:bg-white/10'
                }`
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>
      </aside>
      <div className="flex min-w-0 flex-col">
        <header className="flex items-center justify-between border-b border-slate-200 bg-white px-6 py-3">
          <div>
            <p className="text-sm font-medium text-slate-900">{user?.displayName}</p>
            <p className="text-xs text-slate-500">
              {user?.username} · {(user?.roles ?? []).join(', ')}
            </p>
          </div>
          <Button variant="secondary" onClick={logout}>
            Se déconnecter
          </Button>
        </header>
        <main className="flex-1 px-6 py-6">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
