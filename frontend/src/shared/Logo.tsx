type LogoMarkProps = {
  size?: 16 | 32;
  className?: string;
  labelled?: boolean;
};

export function LogoMark({
  size = 32,
  className = "",
  labelled = true,
}: LogoMarkProps) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 32 32"
      className={`shrink-0 text-kora-50 ${className}`}
      role={labelled ? "img" : undefined}
      aria-label={labelled ? "Banque Kora" : undefined}
      aria-hidden={labelled ? undefined : true}
    >
      <rect width="32" height="32" rx="7" fill="#134e4a" />
      <path
        fill="currentColor"
        d="M6 12.4c1.7-2.8 5.5-2.8 7.2 0-1.7 2.8-5.5 2.8-7.2 0z"
      />
      <path
        fill="currentColor"
        d="M18.8 12.4c1.7-2.8 5.5-2.8 7.2 0-1.7 2.8-5.5 2.8-7.2 0z"
      />
      <circle cx="11.5" cy="12.4" r="1.15" fill="#0f766e" />
      <circle cx="20.5" cy="12.4" r="1.15" fill="#0f766e" />
      <path
        d="M9 22.2h14"
        fill="none"
        stroke="currentColor"
        strokeWidth="2"
        strokeLinecap="round"
      />
      <circle cx="16" cy="22.2" r="2.05" fill="currentColor" />
    </svg>
  );
}

export function Logo({ className = "" }: { className?: string }) {
  return (
    <div className={`flex items-center gap-3 ${className}`}>
      <LogoMark labelled={false} />
      <div>
        <h1 className="whitespace-nowrap text-lg font-semibold leading-tight">
          Kora
        </h1>
        <p className="mt-0.5 whitespace-nowrap text-xs uppercase tracking-[0.2em] text-kora-100">
          Quatre yeux
        </p>
      </div>
    </div>
  );
}
