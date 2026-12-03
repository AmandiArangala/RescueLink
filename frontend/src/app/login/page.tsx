import Link from "next/link";
import { Ambulance, Building2, ChevronRight } from "lucide-react";

/** Staff portal: choose which console to sign in to. */
export default function StaffPortalPage() {
  return (
    <div>
      <h1 className="text-3xl font-semibold tracking-tight">Staff portal</h1>
      <p className="mt-2 text-muted-foreground">Choose your console to sign in.</p>

      <div className="mt-8 space-y-3">
        <PortalLink
          href="/login/dispatcher"
          icon={Building2}
          title="Hospital dispatcher"
          text="Triage reports, dispatch units and monitor the fleet."
        />
        <PortalLink
          href="/login/operator"
          icon={Ambulance}
          title="Ambulance crew"
          text="Respond to assignments and update your vehicle status."
        />
      </div>

      <p className="mt-10 text-sm text-muted-foreground">
        Reporting an emergency? No account is needed.{" "}
        <Link href="/report" className="font-medium text-emergency underline-offset-4 hover:underline">
          Report now
        </Link>
      </p>
    </div>
  );
}

function PortalLink({
  href,
  icon: Icon,
  title,
  text,
}: {
  href: string;
  icon: typeof Ambulance;
  title: string;
  text: string;
}) {
  return (
    <Link
      href={href}
      className="group flex items-center gap-4 rounded-2xl border p-5 transition-all hover:border-foreground/30 hover:shadow-sm"
    >
      <span className="flex size-12 shrink-0 items-center justify-center rounded-xl bg-secondary transition-colors group-hover:bg-primary group-hover:text-primary-foreground">
        <Icon className="size-5" aria-hidden />
      </span>
      <span className="min-w-0 flex-1">
        <span className="block font-semibold">{title}</span>
        <span className="block text-sm text-muted-foreground">{text}</span>
      </span>
      <ChevronRight
        className="size-5 text-muted-foreground transition-transform group-hover:translate-x-0.5"
        aria-hidden
      />
    </Link>
  );
}
