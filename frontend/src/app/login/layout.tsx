import type { Metadata } from "next";
import type { ReactNode } from "react";
import Link from "next/link";
import { ArrowLeft, Ambulance, Lock, Radio, ShieldCheck } from "lucide-react";

export const metadata: Metadata = {
  title: "Staff sign in",
};

/** Split-panel shell for the staff sign-in pages. No public navigation. */
export default function LoginLayout({ children }: LayoutProps<"/login">) {
  return (
    <div className="grid min-h-full flex-1 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.05fr)]">
      {/* Brand panel */}
      <aside className="relative hidden overflow-hidden bg-[oklch(0.17_0.01_270)] text-white lg:flex lg:flex-col">
        <div className="bg-grid-light mask-radial absolute inset-0" aria-hidden />
        <div
          className="absolute -top-32 -left-32 size-[28rem] rounded-full bg-emergency/30 blur-3xl"
          aria-hidden
        />
        <div className="relative flex flex-1 flex-col justify-between p-12">
          <Link href="/" className="flex items-center gap-2.5" aria-label="RescueLink home">
            <span className="flex size-9 items-center justify-center rounded-xl bg-emergency">
              <Ambulance className="size-5" aria-hidden />
            </span>
            <span className="text-lg font-semibold tracking-tight">RescueLink</span>
          </Link>

          <div className="max-w-md">
            <p className="text-sm font-medium tracking-wider text-white/60 uppercase">Staff portal</p>
            <h2 className="mt-3 text-4xl font-semibold tracking-tight text-balance">
              The control room for every emergency.
            </h2>
            <ul className="mt-10 space-y-5 text-sm text-white/75">
              <Feature icon={Radio} title="Live by default">
                Reports, assignments and fleet health stream in as they happen.
              </Feature>
              <Feature icon={Lock} title="Secure dispatch">
                Assignments reach the ambulance over an encrypted TLS channel.
              </Feature>
              <Feature icon={ShieldCheck} title="Role-based access">
                Dispatchers and crews each see only their own console.
              </Feature>
            </ul>
          </div>

          <p className="text-xs text-white/45">Educational prototype · not a live emergency service</p>
        </div>
      </aside>

      {/* Form side */}
      <div className="flex flex-col bg-background">
        <div className="flex h-16 items-center justify-between px-6 sm:px-10">
          <Link
            href="/"
            className="inline-flex items-center gap-1.5 text-sm font-medium text-muted-foreground transition-colors hover:text-foreground"
          >
            <ArrowLeft className="size-4" aria-hidden />
            Back to site
          </Link>
          <Link href="/" className="flex items-center gap-2 lg:hidden" aria-label="RescueLink home">
            <span className="flex size-8 items-center justify-center rounded-lg bg-emergency text-emergency-foreground">
              <Ambulance className="size-4.5" aria-hidden />
            </span>
          </Link>
        </div>
        <main className="flex flex-1 items-center justify-center px-6 py-10 sm:px-10">
          <div className="w-full max-w-md">{children}</div>
        </main>
      </div>
    </div>
  );
}

function Feature({
  icon: Icon,
  title,
  children,
}: {
  icon: typeof Radio;
  title: string;
  children: ReactNode;
}) {
  return (
    <li className="flex gap-4">
      <span className="flex size-9 shrink-0 items-center justify-center rounded-xl bg-white/10 ring-1 ring-white/15">
        <Icon className="size-4" aria-hidden />
      </span>
      <span>
        <span className="block font-medium text-white">{title}</span>
        {children}
      </span>
    </li>
  );
}
