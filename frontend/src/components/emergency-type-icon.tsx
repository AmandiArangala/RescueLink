import { Bandage, Brain, CarFront, CircleAlert, HeartPulse, Wind } from "lucide-react";
import { TYPE_PRIORITY } from "@/lib/format";
import { cn } from "@/lib/utils";
import type { EmergencyType } from "@/types";

const ICONS: Record<EmergencyType, typeof HeartPulse> = {
  CARDIAC: HeartPulse,
  BREATHING: Wind,
  ACCIDENT: CarFront,
  INJURY: Bandage,
  STROKE: Brain,
  OTHER: CircleAlert,
};

const TILE: Record<"critical" | "high" | "standard", string> = {
  critical: "bg-emergency-soft text-emergency-soft-foreground ring-emergency/15",
  high: "bg-[color-mix(in_oklch,var(--status-pending)_16%,var(--background))] text-[color-mix(in_oklch,var(--status-pending)_60%,var(--foreground))] ring-status-pending/25",
  standard: "bg-secondary text-foreground ring-border",
};

/** Icon tile for an emergency type, tinted by clinical urgency. */
export function EmergencyTypeIcon({
  type,
  size = "md",
  className,
}: {
  type: EmergencyType;
  size?: "sm" | "md" | "lg";
  className?: string;
}) {
  const Icon = ICONS[type] ?? CircleAlert;
  const tone = TYPE_PRIORITY[type] ?? "standard";
  return (
    <span
      className={cn(
        "flex shrink-0 items-center justify-center rounded-xl ring-1 ring-inset",
        size === "sm" && "size-8 [&_svg]:size-4",
        size === "md" && "size-10 [&_svg]:size-5",
        size === "lg" && "size-12 [&_svg]:size-6",
        TILE[tone],
        className,
      )}
      aria-hidden
    >
      <Icon />
    </span>
  );
}
