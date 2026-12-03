"use client";

import { Suspense, useState, type SubmitEvent } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Ambulance, Building2, Eye, EyeOff, Loader2, Lock, LogIn, Siren, User } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { signIn, signInErrorMessage } from "@/lib/auth";
import { landingPathFor } from "@/lib/session-token";
import { cn } from "@/lib/utils";

// Demo passwords mirror backend/.env defaults (DEMO_DISPATCHER_PASSWORD /
// DEMO_OPERATOR_PASSWORD). Prefilled only to make the prototype easy to try.
const DEMO_ACCOUNTS = [
  { username: "dispatcher", password: "dispatcher123", label: "Hospital dispatcher", icon: Building2 },
  { username: "amb01", password: "operator123", label: "Operator, AMB-01", icon: Ambulance },
  { username: "amb02", password: "operator123", label: "Operator, AMB-02", icon: Ambulance },
  { username: "amb03", password: "operator123", label: "Operator, AMB-03", icon: Ambulance },
] as const;

const INPUT_CLASS =
  "w-full rounded-xl border border-border bg-background py-2.5 pl-10 text-sm text-foreground transition-all duration-150 placeholder:text-muted-foreground hover:border-foreground/30 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-foreground focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-60";

export default function LoginPage() {
  return (
    <Suspense fallback={<div className="mx-auto max-w-md px-4 py-16">Loading sign-in...</div>}>
      <LoginForm />
    </Suspense>
  );
}

function LoginForm() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const next = searchParams.get("next");
  const expired = searchParams.get("expired") === "1";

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
      // Next.js keeps this page's state after navigating away (Cache
      // Components), so reset the form now; otherwise the page shows
      // "Signing in..." and the old password when the user signs out.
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
    <div className="mx-auto grid max-w-5xl gap-8 px-4 py-12 sm:px-6 md:py-16 lg:grid-cols-[1fr_340px]">
      <Card className="border-0 shadow-sm ring-1 ring-black/5">
        <CardHeader className="border-b">
          <span className="flex size-11 items-center justify-center rounded-xl bg-secondary text-primary">
            <Lock className="size-5" aria-hidden />
          </span>
          <CardTitle className="mt-4 text-2xl">Staff sign in</CardTitle>
          <CardDescription>
            Hospital dispatchers and ambulance operators sign in to open their dashboard.
          </CardDescription>
        </CardHeader>
        <CardContent className="py-6">
          {expired && !error && (
            <p
              role="status"
              className="mb-5 rounded-lg border border-dashed bg-secondary/60 px-4 py-3 text-sm text-muted-foreground"
            >
              Your session ended. Sign in again to continue.
            </p>
          )}

          <form onSubmit={handleSubmit} className="space-y-5" noValidate>
            <div className="space-y-2">
              <label htmlFor="login-username" className="text-sm font-medium">
                Username
              </label>
              <div className="relative">
                <User
                  className="pointer-events-none absolute left-3.5 top-1/2 size-4 -translate-y-1/2 text-muted-foreground"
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
                  placeholder="e.g. dispatcher or amb01"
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
                  className="pointer-events-none absolute left-3.5 top-1/2 size-4 -translate-y-1/2 text-muted-foreground"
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
                  className="absolute right-2 top-1/2 flex size-8 -translate-y-1/2 items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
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
                className="border-l-4 border-status-critical bg-emergency-soft px-4 py-3 text-sm text-emergency-soft-foreground"
              >
                {error}
              </p>
            )}

            <Button type="submit" size="lg" className="w-full" disabled={submitting}>
              {submitting ? <Loader2 className="animate-spin" aria-hidden /> : <LogIn aria-hidden />}
              {submitting ? "Signing in..." : "Sign in"}
            </Button>
          </form>
        </CardContent>
      </Card>

      <div className="space-y-6">
        <Card className="border-0 bg-secondary/60 ring-1 ring-foreground/10">
          <CardHeader>
            <CardTitle className="text-base">Demo accounts</CardTitle>
            <CardDescription>
              Pick an account to fill in the username and password, then press Sign in.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-2">
            {DEMO_ACCOUNTS.map((account) => (
              <button
                key={account.username}
                type="button"
                onClick={() => {
                  setUsername(account.username);
                  setPassword(account.password);
                  setError(null);
                }}
                className="flex w-full items-center gap-3 rounded-lg border bg-background px-3 py-2.5 text-left transition-colors hover:border-foreground/30"
              >
                <span className="flex size-8 items-center justify-center rounded-md bg-secondary text-primary">
                  <account.icon className="size-4" aria-hidden />
                </span>
                <span className="min-w-0">
                  <span className="block text-sm font-medium">{account.username}</span>
                  <span className="block text-xs text-muted-foreground">{account.label}</span>
                </span>
              </button>
            ))}
          </CardContent>
        </Card>

        <div className="flex items-start gap-3 rounded-lg border border-emergency/15 bg-emergency-soft px-4 py-3 text-sm text-emergency-soft-foreground">
          <Siren className="mt-0.5 size-4 shrink-0" aria-hidden />
          <p>
            Reporting an emergency? No account needed.{" "}
            <Link href="/report" className="font-medium underline underline-offset-4">
              Report now
            </Link>
          </p>
        </div>
      </div>
    </div>
  );
}
