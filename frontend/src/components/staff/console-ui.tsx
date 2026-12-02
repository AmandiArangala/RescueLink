import type { ReactNode } from "react";
import { CircleAlert, CircleCheck, type LucideIcon } from "lucide-react";
import { cn } from "@/lib/utils";

/** White surface with an optional header row, used for every console section. */
export function Panel({
  title,
  description,
  action,
  children,
  className,
  bodyClassName,
}: {
  title?: ReactNode;
  description?: ReactNode;
  action?: ReactNode;
  children: ReactNode;
  className?: string;
  bodyClassName?: string;
}) {
  return (
    <section className={cn("rounded-2xl bg-background shadow-xs ring-1 ring-border", className)}>
      {(title || action) && (
        <header className="flex items-start justify-between gap-4 border-b px-5 py-4">
          <div className="min-w-0">
            {title && <h2 className="text-[15px] font-semibold tracking-tight">{title}</h2>}
            {description && <p className="mt-0.5 text-sm text-muted-foreground">{description}</p>}
          </div>
          {action && <div className="flex shrink-0 items-center gap-2">{action}</div>}
        </header>
      )}
      <div className={cn("p-5", bodyClassName)}>{children}</div>
    </section>
  );
}

/** Headline number for the KPI strip. */
export function StatCard({
  label,
  value,
  hint,
  icon: Icon,
  tone = "neutral",
  loading = false,
}: {
  label: string;
  value: ReactNode;
  hint?: ReactNode;
  icon: LucideIcon;
  tone?: "neutral" | "critical" | "good" | "warning";
  loading?: boolean;
}) {
  return (
    <div className="flex items-start justify-between gap-3 rounded-2xl bg-background p-5 shadow-xs ring-1 ring-border">
      <div className="min-w-0">
        <p className="text-sm text-muted-foreground">{label}</p>
        {loading ? (
          <div className="mt-2 h-8 w-12 animate-pulse rounded-md bg-muted" />
        ) : (
          <p
            className={cn(
              "tabular mt-1 text-3xl font-semibold tracking-tight",
              tone === "critical" && "text-emergency",
            )}
          >
            {value}
          </p>
        )}
        {hint && <p className="mt-1 truncate text-xs text-muted-foreground">{hint}</p>}
      </div>
      <span
        className={cn(
          "flex size-10 shrink-0 items-center justify-center rounded-xl",
          tone === "critical" && "bg-emergency-soft text-emergency-soft-foreground",
          tone === "good" && "bg-[color-mix(in_oklch,var(--status-available)_14%,var(--background))] text-[color-mix(in_oklch,var(--status-available)_55%,var(--foreground))]",
          tone === "warning" && "bg-[color-mix(in_oklch,var(--status-pending)_16%,var(--background))] text-[color-mix(in_oklch,var(--status-pending)_60%,var(--foreground))]",
          tone === "neutral" && "bg-secondary text-foreground",
        )}
        aria-hidden
      >
        <Icon className="size-5" />
      </span>
    </div>
  );
}

export function EmptyState({
  icon: Icon,
  title,
  children,
  className,
}: {
  icon: LucideIcon;
  title: string;
  children?: ReactNode;
  className?: string;
}) {
  return (
    <div className={cn("flex flex-col items-center justify-center px-4 py-10 text-center", className)}>
      <span className="flex size-11 items-center justify-center rounded-full bg-secondary text-muted-foreground">
        <Icon className="size-5" aria-hidden />
      </span>
      <p className="mt-3 text-sm font-medium">{title}</p>
      {children && <p className="mt-1 max-w-xs text-sm text-muted-foreground">{children}</p>}
    </div>
  );
}

/** Inline result of an action (success or error). */
export function Notice({
  tone,
  children,
  className,
}: {
  tone: "success" | "error";
  children: ReactNode;
  className?: string;
}) {
  const Icon = tone === "success" ? CircleCheck : CircleAlert;
  return (
    <div
      role={tone === "error" ? "alert" : "status"}
      className={cn(
        "flex items-start gap-2.5 rounded-xl px-3.5 py-2.5 text-sm",
        tone === "success"
          ? "bg-[color-mix(in_oklch,var(--status-available)_12%,var(--background))] text-foreground ring-1 ring-status-available/30"
          : "bg-emergency-soft text-emergency-soft-foreground ring-1 ring-emergency/20",
        className,
      )}
    >
      <Icon
        className={cn("mt-0.5 size-4 shrink-0", tone === "success" && "text-status-available")}
        aria-hidden
      />
      <div className="min-w-0">{children}</div>
    </div>
  );
}

export function Skeleton({ className }: { className?: string }) {
  return <div className={cn("animate-pulse rounded-xl bg-muted", className)} />;
}

/** "Updated 4s ago" — tells staff the data is fresh without any spinner. */
export function UpdatedLabel({ updatedAt, now }: { updatedAt: number | null; now: number }) {
  if (!updatedAt) return <span className="text-xs text-muted-foreground">Loading…</span>;
  const seconds = Math.max(0, Math.round((now - updatedAt) / 1000));
  return (
    <span className="tabular text-xs text-muted-foreground">
      Updated {seconds < 3 ? "just now" : seconds < 60 ? `${seconds}s ago` : `${Math.floor(seconds / 60)}m ago`}
    </span>
  );
}
