import Link from "next/link";
import { Logo } from "@/components/logo";
import { SystemStatus } from "@/components/system-status";

export function SiteFooter() {
  return (
    <footer className="border-t bg-card">
      <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
        <div className="flex flex-col gap-8 md:flex-row md:items-start md:justify-between">
          <div className="max-w-sm space-y-3">
            <Logo />
            <p className="text-sm text-muted-foreground">
              Hospital ambulance dispatch: from the first report to the crew&apos;s return, in real
              time.
            </p>
          </div>
          <nav className="grid grid-cols-2 gap-x-12 gap-y-2 text-sm" aria-label="Footer">
            <p className="col-span-2 text-xs font-semibold uppercase tracking-wider text-muted-foreground sm:col-span-1">
              Public
            </p>
            <p className="hidden text-xs font-semibold uppercase tracking-wider text-muted-foreground sm:block">
              Hospital
            </p>
            <Link href="/report" className="text-foreground/80 hover:text-foreground">
              Report an emergency
            </Link>
            <Link href="/login" className="text-foreground/80 hover:text-foreground">
              Staff portal
            </Link>
            <Link href="/report/track" className="text-foreground/80 hover:text-foreground">
              Track a report
            </Link>
          </nav>
        </div>
        <div className="mt-10 flex flex-col gap-3 border-t pt-6 text-xs md:flex-row md:items-center md:justify-between">
          <p className="text-muted-foreground">
            An educational prototype, not a live emergency service.{" "}
            <span className="font-medium text-foreground">In a real emergency, call 1990.</span>
          </p>
          <SystemStatus />
        </div>
      </div>
    </footer>
  );
}
