import Link from "next/link";
import { Siren } from "lucide-react";
import { Logo } from "@/components/logo";
import { buttonVariants } from "@/components/ui/button";

const NAV = [
  { href: "/dispatcher", label: "Dispatcher" },
  { href: "/operator", label: "Operator" },
];

export function SiteHeader() {
  return (
    <header className="sticky top-0 z-40 border-b bg-background/85 backdrop-blur supports-[backdrop-filter]:bg-background/70">
      <div className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-4 px-4 sm:px-6">
        <Logo />
        <nav className="flex items-center gap-1 sm:gap-2">
          {NAV.map((item) => (
            <Link
              key={item.href}
              href={item.href}
              className="hidden rounded-md px-3 py-2 text-sm font-medium text-muted-foreground transition-colors hover:text-foreground sm:block"
            >
              {item.label}
            </Link>
          ))}
          <Link href="/report" className={buttonVariants({ variant: "emergency-soft", size: "lg" })}>
            <Siren aria-hidden />
            <span>Report emergency</span>
          </Link>
        </nav>
      </div>
    </header>
  );
}
