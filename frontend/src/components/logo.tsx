import Link from "next/link";
import { Ambulance } from "lucide-react";

export function Logo() {
  return (
    <Link href="/" className="flex items-center gap-2.5" aria-label="RescueLink home">
      <span className="flex size-8 items-center justify-center rounded-lg bg-emergency text-emergency-foreground">
        <Ambulance className="size-4.5" aria-hidden />
      </span>
      <span className="text-lg font-semibold tracking-tight">
        RescueLink
      </span>
    </Link>
  );
}
