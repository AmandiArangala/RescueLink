"use client";

import { useEffect, type ReactNode } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { Ambulance, LogOut } from "lucide-react";
import { LiveIndicator } from "@/components/live-indicator";
import { Button } from "@/components/ui/button";
import { signOut } from "@/lib/auth";
import { useStreamStatus } from "@/lib/hooks";
import { SESSION_EXPIRED_EVENT, useSession } from "@/lib/session";
import { ROLE_HOME, ROLE_LOGIN, type Session, type StaffRole } from "@/lib/session-token";
import { DISPATCHER_STREAM, operatorStream } from "@/lib/streams";
import { cn } from "@/lib/utils";

export type ShellNavItem = { href: string; label: string; icon: typeof Ambulance };

const CONSOLE_NAME: Record<StaffRole, string> = {
  DISPATCHER: "Dispatch console",
  OPERATOR: "Crew console",
};

function streamFor(session: Session | null, role: StaffRole): string | null {
  if (!session || session.role !== role) return null;
  if (role === "DISPATCHER") return DISPATCHER_STREAM;
  return session.ambulanceId ? operatorStream(session.ambulanceId) : null;
}

function initials(session: Session): string {
  const source = session.displayName || session.username;
  const parts = source.split(/\s+/).filter(Boolean);
  return (parts.length > 1 ? parts[0][0] + parts[1][0] : source.slice(0, 2)).toUpperCase();
}

/**
 * App shell for the staff consoles: top bar with the console name, section
 * tabs, the live-connection state, the signed-in user and sign out. Replaces
 * the public site header, so staff pages never show public navigation.
 */
export function StaffShell({
  role,
  nav = [],
  children,
}: {
  role: StaffRole;
  nav?: ShellNavItem[];
  children: ReactNode;
}) {
  const session = useSession();
  const router = useRouter();
  const pathname = usePathname();
  const status = useStreamStatus(streamFor(session, role));

  // An API call found the token expired: back to this role's sign-in, then return here.
  useEffect(() => {
    const onExpired = () => {
      const next = `${window.location.pathname}${window.location.search}`;
      router.replace(`${ROLE_LOGIN[role]}?next=${encodeURIComponent(next)}&expired=1`);
    };
    window.addEventListener(SESSION_EXPIRED_EVENT, onExpired);
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, onExpired);
  }, [role, router]);

  const user = session !== null && session.role === role ? session : null;

  return (
    <div className="bg-console flex min-h-full flex-1 flex-col">
      <header className="sticky top-0 z-40 border-b bg-background/90 backdrop-blur-xl">
        <div className="mx-auto flex h-14 max-w-7xl items-center gap-3 px-4 sm:px-6">
          <Link href={ROLE_HOME[role]} className="flex items-center gap-2.5" aria-label="Console home">
            <span className="flex size-8 items-center justify-center rounded-lg bg-emergency text-emergency-foreground">
              <Ambulance className="size-4.5" aria-hidden />
            </span>
            <span className="hidden text-[15px] font-semibold tracking-tight sm:inline">RescueLink</span>
          </Link>
          <span className="hidden h-5 w-px bg-border sm:block" aria-hidden />
          <span className="truncate text-sm font-medium text-muted-foreground">
            {CONSOLE_NAME[role]}
          </span>

          <div className="ml-auto flex items-center gap-2 sm:gap-3">
            {user && <LiveIndicator status={status} />}
            {user && (
              <div className="flex items-center gap-2.5 rounded-full border bg-background py-1 pr-1 pl-1">
                <span className="flex size-7 items-center justify-center rounded-full bg-primary text-[11px] font-semibold text-primary-foreground">
                  {initials(user)}
                </span>
                <span className="hidden min-w-0 pr-1 leading-tight md:block">
                  <span className="block truncate text-xs font-medium">
                    {user.displayName || user.username}
                  </span>
                  <span className="block text-[11px] text-muted-foreground">
                    {role === "OPERATOR" ? `Crew · ${user.ambulanceId}` : "Hospital dispatcher"}
                  </span>
                </span>
                <Button
                  variant="ghost"
                  size="icon-sm"
                  className="text-muted-foreground"
                  title="Sign out"
                  aria-label="Sign out"
                  onClick={() => {
                    signOut();
                    router.replace(ROLE_LOGIN[role]);
                  }}
                >
                  <LogOut />
                </Button>
              </div>
            )}
          </div>
        </div>

        {nav.length > 0 && (
          <nav
            className="mx-auto flex max-w-7xl gap-1 overflow-x-auto px-4 sm:px-6"
            aria-label="Console sections"
          >
            {nav.map((item) => {
              const active =
                item.href === ROLE_HOME[role]
                  ? pathname === item.href
                  : pathname === item.href || pathname.startsWith(`${item.href}/`);
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  aria-current={active ? "page" : undefined}
                  className={cn(
                    "relative flex shrink-0 items-center gap-2 px-3 pt-1 pb-3 text-sm font-medium transition-colors",
                    active ? "text-foreground" : "text-muted-foreground hover:text-foreground",
                  )}
                >
                  <item.icon className="size-4" aria-hidden />
                  {item.label}
                  {active && (
                    <span className="absolute inset-x-2 bottom-0 h-0.5 rounded-full bg-foreground" aria-hidden />
                  )}
                </Link>
              );
            })}
          </nav>
        )}
      </header>

      {/* Always render the page: src/proxy.ts already keeps signed-out visitors
          and the other role away, and each page shows its own loading
          skeletons until its data arrives. Swapping the page for a skeleton
          here (the session is only known in the browser) made Next.js drop
          the page segment from the server render. */}
      <main className="flex-1">{children}</main>
    </div>
  );
}
