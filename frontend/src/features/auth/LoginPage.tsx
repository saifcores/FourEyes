import { useState } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router';

import { DEMO_USERS, useAuth } from '@/app/auth';
import { Button, Card, Field, ProblemPanel, inputClassName } from '@/shared/ui';

export function LoginPage() {
  const { user, loading, login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from ?? '/dashboard';
  const [username, setUsername] = useState('aissatou');
  const [password, setPassword] = useState('kora');
  const [error, setError] = useState<unknown>(null);
  const [submitting, setSubmitting] = useState(false);

  if (!loading && user) {
    return <Navigate to={from} replace />;
  }

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await login({ username, password });
      navigate(from, { replace: true });
    } catch (err) {
      setError(err);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="mx-auto flex min-h-screen max-w-lg flex-col justify-center gap-6 px-4 py-10">
      <div>
        <p className="text-sm font-medium uppercase tracking-[0.2em] text-kora-700">Banque Kora</p>
        <h1 className="mt-2 text-3xl font-semibold text-slate-900">Connexion au back-office</h1>
        <p className="mt-2 text-sm text-slate-600">
          Authentification HTTP Basic, comme l'API. Les six utilisateurs de démonstration ont le mot
          de passe <code>kora</code>.
        </p>
      </div>
      <Card>
        <form className="space-y-4" onSubmit={onSubmit}>
          <Field label="Identifiant" htmlFor="username">
            <input
              id="username"
              className={inputClassName()}
              value={username}
              autoComplete="username"
              onChange={(event) => setUsername(event.target.value)}
            />
          </Field>
          <Field label="Mot de passe" htmlFor="password">
            <input
              id="password"
              type="password"
              className={inputClassName()}
              value={password}
              autoComplete="current-password"
              onChange={(event) => setPassword(event.target.value)}
            />
          </Field>
          <ProblemPanel error={error} />
          <Button type="submit" disabled={submitting}>
            {submitting ? 'Connexion…' : 'Se connecter'}
          </Button>
        </form>
      </Card>
      <Card>
        <h2 className="text-sm font-semibold text-slate-900">Utilisateurs de démonstration</h2>
        <ul className="mt-3 divide-y divide-slate-100">
          {DEMO_USERS.map((demo) => (
            <li key={demo.username} className="flex items-center justify-between gap-3 py-2">
              <div>
                <p className="text-sm font-medium text-slate-800">{demo.label}</p>
                <p className="text-xs text-slate-500">
                  {demo.username} · {demo.roles.join(', ')}
                </p>
              </div>
              <Button
                variant="ghost"
                onClick={() => {
                  setUsername(demo.username);
                  setPassword(demo.password);
                }}
              >
                Choisir
              </Button>
            </li>
          ))}
        </ul>
      </Card>
    </div>
  );
}
