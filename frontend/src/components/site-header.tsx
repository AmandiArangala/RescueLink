import Link from "next/link";
import { Siren } from "lucide-react";
import { Logo } from "@/components/logo";
import { buttonVariants } from "@/components/ui/button";

/** Public site header. Staff consoles have their own shell; there is no staff sign-in here. */
export function SiteHeader() {
  return (
    <header className="sticky top-0 z-40 border-b border-border/70 bg-background/80 backdrop-blur-xl supports-backdrop-filter:bg-background/65">
      <div className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-4 px-4 sm:px-6">
        <Logo />
        <nav className="flex items-center gap-1 sm:gap-2" aria-label="Main">
          <Link
            href="/#how-it-works"
            className="hidden rounded-full px-3 py-2 text-sm font-medium text-muted-foreground transition-colors hover:text-foreground md:block"
          >
            How it works
          </Link>
          <Link
            href="/report/track"
            className="rounded-full px-3 py-2 text-sm font-medium text-muted-foreground transition-colors hover:text-foreground"
          >
            Track a report
          </Link>
          <Link
            href="/report"
            className={buttonVariants({ variant: "emergency", size: "lg", className: "ml-1 px-4" })}
          >
            <Siren aria-hidden />
            <span className="hidden sm:inline">Report emergency</span>
            <span className="sm:hidden">Report</span>
          </Link>
        </nav>
      </div>
    </header>
  );
}
