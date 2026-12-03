"use client";

import { useEffect } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { LogIn, LogOut } from "lucide-react";
import { Button, buttonVariants } from "@/components/ui/button";
import { signOut } from "@/lib/auth";
import { SESSION_EXPIRED_EVENT, useSession } from "@/lib/session";
import { ROLE_HOME } from "@/lib/session-token";
import { cn } from "@/lib/utils";

const ROLE_LABEL = { DISPATCHER: "Dispatcher", OPERATOR: "Operator" } as const;

/** Header links for staff: the signed-in user's dashboard and sign out, or a sign-in link. */
export function AccountNav() {
  const session = useSession();
  const router = useRouter();

  // When an API call finds the token expired, return to the login page and
  // come back here after signing in again.
  useEffect(() => {
    const onExpired = () => {
      const next = `${window.location.pathname}${window.location.search}`;
      router.replace(`/login?next=${encodeURIComponent(next)}&expired=1`);
    };
    window.addEventListener(SESSION_EXPIRED_EVENT, onExpired);
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, onExpired);
  }, [router]);

  if (!session) {
    return (
      <Link
        href="/login"
        className={cn(buttonVariants({ variant: "ghost", size: "lg" }), "text-muted-foreground")}
      >
        <LogIn aria-hidden />
        <span className="hidden sm:inline">Staff sign in</span>
      </Link>
    );
  }

  const unit = session.role === "OPERATOR" && session.ambulanceId ? ` · ${session.ambulanceId}` : "";

  return (
    <div className="flex items-center gap-1 sm:gap-2">
      <Link
        href={ROLE_HOME[session.role]}
        className="hidden rounded-md px-3 py-2 text-sm font-medium text-muted-foreground transition-colors hover:text-foreground sm:block"
      >
        {ROLE_LABEL[session.role]}
        {unit}
      </Link>
      <Button
        variant="ghost"
        size="lg"
        className="text-muted-foreground"
        title={`Signed in as ${session.username}`}
        onClick={() => {
          signOut();
          router.replace("/login");
        }}
      >
        <LogOut aria-hidden />
        <span className="hidden sm:inline">Sign out</span>
      </Button>
    </div>
  );
}
