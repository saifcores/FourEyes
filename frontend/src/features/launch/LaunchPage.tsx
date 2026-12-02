import { Link, useLocation } from "react-router";

import { useAuth } from "@/app/auth";
import { Logo } from "@/shared/Logo";
import { Card } from "@/shared/ui";

type Entry = {
  to: string;
  label: string;
  state?: { from: string };
};

function entryLink(signedIn: boolean, from: string | undefined): Entry {
  if (signedIn) {
    return { to: "/dashboard", label: "Ouvrir le tableau de bord" };
  }
  if (from && from !== "/" && from !== "/login") {
    return {
      to: "/login",
      label: "Entrer dans le back-office",
      state: { from },
    };
  }
  return { to: "/login", label: "Entrer dans le back-office" };
}

const RULES = [
  {
    title: "Aucun virement sans contrôle",
    text: "Chaque opération suit une machine à états. Une transition absente du schéma est refusée et journalisée.",
  },
  {
    title: "Le validateur n'est jamais l'initiateur",
    text: "Au-delà d'un seuil, une autre personne regarde le même virement. Une même personne ne décide pas deux fois.",
  },
  {
    title: "Aucun double débit",
    text: "La clé d'idempotence et la réservation des fonds tiennent quand la même demande revient, ou quand le rail ne répond pas.",
  },
];

const STEPS = [
  {
    title: "Saisie",
    text: "Le maker soumet le virement. La clé d'idempotence empêche qu'un double envoi crée deux opérations.",
  },
  {
    title: "Contrôle",
    text: "Sous 500 000 XOF, le passage est automatique. Jusqu’à 5 000 000 XOF, ou pour un nouveau bénéficiaire, un checker suffit. Au-delà, deux checkers se succèdent. Une alerte sanctions ou fraude part en conformité.",
  },
  {
    title: "Règlement",
    text: "Un hold réserve les fonds, le montant passe par le compte de transit, et le rail ne reçoit l'ordre qu'une fois.",
  },
];

const PROOF = [
  { value: "0", label: "Auto-approbation" },
  { value: "84,9 %", label: "Traitement automatique" },
  { value: "0,87 s", label: "Délai médian" },
];

export function LaunchPage() {
  const { user, loading } = useAuth();
  const location = useLocation();
  const requested = (location.state as { from?: string } | null)?.from;
  const entry = entryLink(Boolean(user), requested);

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <header className="bg-kora-800 text-white">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center justify-between gap-4 px-6 py-5">
          <Logo />
          {loading ? null : (
            <Link
              to={entry.to}
              state={entry.state}
              className="inline-flex shrink-0 items-center justify-center rounded-lg bg-white px-3.5 py-2 text-sm font-medium text-kora-800 hover:bg-kora-50"
            >
              {entry.label}
            </Link>
          )}
        </div>
      </header>
      <main className="mx-auto max-w-5xl px-6 py-12">
        <section className="max-w-2xl">
          <p className="text-sm font-medium uppercase tracking-[0.2em] text-kora-700">
            Banque Kora
          </p>
          <h1 className="mt-3 text-4xl font-semibold tracking-tight text-slate-900">
            Quatre yeux sur chaque virement.
          </h1>
          <p className="mt-4 text-lg text-slate-600">
            Au-delà d’un seuil, le validateur n’est pas l’initiateur. Les fonds
            sont réservés, puis réglés une seule fois.
          </p>
          {loading ? null : (
            <Link
              to={entry.to}
              state={entry.state}
              className="mt-6 inline-flex items-center justify-center rounded-lg bg-kora-700 px-3.5 py-2 text-sm font-medium text-white hover:bg-kora-800"
            >
              {entry.label}
            </Link>
          )}
          <p className="mt-4 text-sm text-slate-500">
            Banque fictive de la zone UEMOA. Montants en XOF. Projet de
            démonstration.
          </p>
        </section>

        <section className="mt-14" aria-labelledby="rules-title">
          <h2 id="rules-title" className="text-xl font-semibold text-slate-900">
            Trois règles
          </h2>
          <div className="mt-4 grid gap-4 md:grid-cols-3">
            {RULES.map((rule) => (
              <Card key={rule.title}>
                <h3 className="font-semibold text-slate-900">{rule.title}</h3>
                <p className="mt-2 text-sm text-slate-600">{rule.text}</p>
              </Card>
            ))}
          </div>
        </section>

        <section className="mt-14" aria-labelledby="flow-title">
          <h2 id="flow-title" className="text-xl font-semibold text-slate-900">
            Le circuit
          </h2>
          <ol className="mt-4 grid gap-4 md:grid-cols-3">
            {STEPS.map((step, index) => (
              <li key={step.title}>
                <Card>
                  <p className="text-xs font-medium uppercase tracking-[0.16em] text-kora-700">
                    {index + 1}
                  </p>
                  <h3 className="mt-2 font-semibold text-slate-900">
                    {step.title}
                  </h3>
                  <p className="mt-2 text-sm text-slate-600">{step.text}</p>
                </Card>
              </li>
            ))}
          </ol>
        </section>

        <section className="mt-14" aria-labelledby="proof-title">
          <h2 id="proof-title" className="text-xl font-semibold text-slate-900">
            Ce que dix mille virements ont montré
          </h2>
          <p className="mt-2 max-w-2xl text-sm text-slate-600">
            Run de simulation, pas les chiffres du tableau de bord en direct.
          </p>
          <div className="mt-4 grid gap-4 sm:grid-cols-3">
            {PROOF.map((item) => (
              <Card key={item.label}>
                <p className="text-3xl font-semibold text-slate-900">
                  {item.value}
                </p>
                <p className="mt-1 text-sm text-slate-600">{item.label}</p>
              </Card>
            ))}
          </div>
        </section>
      </main>
    </div>
  );
}
