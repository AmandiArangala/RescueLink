"use client";

import { Suspense, useState, type SubmitEvent } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Ambulance, Building2, Eye, EyeOff, Loader2, Lock, LogIn, User } from "lucide-react";
import { Button } from "@/components/ui/button";
import { signIn, signInErrorMessage, signOut } from "@/lib/auth";
import { landingPathFor, ROLE_LOGIN, type StaffRole } from "@/lib/session-token";
import { cn } from "@/lib/utils";

// Demo-account shortcuts with the PUBLIC default passwords (backend
// DEMO_DISPATCHER_PASSWORD / DEMO_OPERATOR_PASSWORD defaults), to make the
// prototype easy to try. Shown in development; hidden in production builds.
// Override with NEXT_PUBLIC_SHOW_DEMO_ACCOUNTS=true|false in .env.local, and
// set it to false once the demo passwords have been changed on the backend.
// (Resolved in next.config.ts.)
const SHOW_DEMO_ACCOUNTS = process.env.RESCUELINK_SHOW_DEMO_ACCOUNTS === "true";

// Built only when shown, so production bundles do not contain the passwords.
const DEMO_ACCOUNTS: Record<StaffRole, { username: string; password: string; label: string }[]> =
  SHOW_DEMO_ACCOUNTS
    ? {
        DISPATCHER: [{ username: "dispatcher", password: "dispatcher123", label: "Hospital dispatcher" }],
        OPERATOR: [
          { username: "amb01", password: "operator123", label: "Crew of AMB-01" },
          { username: "amb02", password: "operator123", label: "Crew of AMB-02" },
          { username: "amb03", password: "operator123", label: "Crew of AMB-03" },
        ],
      }
    : { DISPATCHER: [], OPERATOR: [] };

const COPY: Record<StaffRole, { title: string; subtitle: string; icon: typeof Ambulance; other: string }> = {
  DISPATCHER: {
    title: "Dispatcher sign in",
    subtitle: "Sign in to the hospital dispatch console.",
    icon: Building2,
    other: "Ambulance crew? Use the crew sign in",
  },
  OPERATOR: {
    title: "Crew sign in",
    subtitle: "Sign in to your ambulance's crew console.",
    icon: Ambulance,
    other: "Hospital dispatcher? Use the dispatcher sign in",
  },
};

const INPUT_CLASS =
  "w-full rounded-xl border border-input bg-background py-3 pl-10 text-sm text-foreground transition-colors placeholder:text-muted-foreground hover:border-foreground/30 focus-visible:border-foreground focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/15 disabled:cursor-not-allowed disabled:opacity-60";

export function StaffLoginForm({ role }: { role: StaffRole }) {
  return (
    <Suspense fallback={<div className="h-96" aria-busy="true" />}>
      <LoginForm role={role} />
    </Suspense>
  );
}

function LoginForm({ role }: { role: StaffRole }) {
  const router = useRouter();
  const searchParams = useSearchParams();
  const next = searchParams.get("next");
  const expired = searchParams.get("expired") === "1";
  const copy = COPY[role];
  const otherRole: StaffRole = role === "DISPATCHER" ? "OPERATOR" : "DISPATCHER";

  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!username.trim() || !password) {
      setError("Enter your username and password.");
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const session = await signIn(username, password);
      if (session.role !== role) {
        // Right password, wrong console: don't keep a session from this page.
        signOut();
        setError(
          role === "DISPATCHER"
            ? "This is a crew account. Sign in on the crew page instead."
            : "This is a dispatcher account. Sign in on the dispatcher page instead.",
        );
        return;
      }
      // Next.js keeps this page's state after navigating away (Cache
      // Components), so reset the form now; otherwise it would show
      // "Signing in..." and the old password after signing out.
      setPassword("");
      setShowPassword(false);
      router.replace(landingPathFor(session.role, next));
    } catch (caught) {
      setError(signInErrorMessage(caught));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div>
      <span className="flex size-12 items-center justify-center rounded-2xl bg-secondary">
        <copy.icon className="size-5" aria-hidden />
      </span>
      <h1 className="mt-6 text-3xl font-semibold tracking-tight">{copy.title}</h1>
      <p className="mt-2 text-muted-foreground">{copy.subtitle}</p>

      {expired && !error && (
        <p role="status" className="mt-6 rounded-xl bg-secondary px-4 py-3 text-sm text-muted-foreground">
          Your session ended. Sign in again to continue.
        </p>
      )}

      <form onSubmit={handleSubmit} className="mt-8 space-y-5" noValidate>
        <div className="space-y-2">
          <label htmlFor="login-username" className="text-sm font-medium">
            Username
          </label>
          <div className="relative">
            <User
              className="pointer-events-none absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-muted-foreground"
              aria-hidden
            />
            <input
              id="login-username"
              name="username"
              autoComplete="username"
              autoCapitalize="none"
              spellCheck={false}
              value={username}
              onChange={(event) => setUsername(event.target.value)}
              disabled={submitting}
              placeholder={role === "DISPATCHER" ? "dispatcher" : "e.g. amb01"}
              className={cn(INPUT_CLASS, "pr-4")}
              aria-invalid={Boolean(error)}
              autoFocus
            />
          </div>
        </div>

        <div className="space-y-2">
          <label htmlFor="login-password" className="text-sm font-medium">
            Password
          </label>
          <div className="relative">
            <Lock
              className="pointer-events-none absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-muted-foreground"
              aria-hidden
            />
            <input
              id="login-password"
              name="password"
              type={showPassword ? "text" : "password"}
              autoComplete="current-password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              disabled={submitting}
              className={cn(INPUT_CLASS, "pr-11")}
              aria-invalid={Boolean(error)}
              aria-describedby={error ? "login-error" : undefined}
            />
            <button
              type="button"
              onClick={() => setShowPassword((value) => !value)}
              className="absolute top-1/2 right-2 flex size-8 -translate-y-1/2 items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
              aria-label={showPassword ? "Hide password" : "Show password"}
            >
              {showPassword ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
            </button>
          </div>
        </div>

        {error && (
          <p
            id="login-error"
            role="alert"
            className="rounded-xl bg-emergency-soft px-4 py-3 text-sm text-emergency-soft-foreground ring-1 ring-emergency/15"
          >
            {error}
          </p>
        )}

        <Button type="submit" size="xl" className="h-12 w-full" disabled={submitting}>
          {submitting ? <Loader2 className="animate-spin" aria-hidden /> : <LogIn aria-hidden />}
          {submitting ? "Signing in…" : "Sign in"}
        </Button>
      </form>

      {SHOW_DEMO_ACCOUNTS && (
      <div className="mt-8 rounded-2xl border border-dashed p-4">
        <p className="text-xs font-semibold tracking-wider text-muted-foreground uppercase">
          Demo accounts
        </p>
        <div className="mt-3 flex flex-wrap gap-2">
          {DEMO_ACCOUNTS[role].map((account) => (
            <button
              key={account.username}
              type="button"
              onClick={() => {
                setUsername(account.username);
                setPassword(account.password);
                setError(null);
              }}
              className="rounded-full border bg-background px-3 py-1.5 text-left text-xs transition-colors hover:border-foreground/40"
              title={account.label}
            >
              <span className="font-medium">{account.username}</span>
              <span className="text-muted-foreground"> · {account.label}</span>
            </button>
          ))}
        </div>
      </div>
      )}

      <p className="mt-8 text-sm text-muted-foreground">
        <Link href={ROLE_LOGIN[otherRole]} className="font-medium text-foreground underline-offset-4 hover:underline">
          {copy.other}
        </Link>
      </p>
    </div>
  );
}
