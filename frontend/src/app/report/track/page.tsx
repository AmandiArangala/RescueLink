"use client";

import { Suspense, useCallback, useEffect, useState } from "react";
import { useSearchParams } from "next/navigation";
import Link from "next/link";
import { Check, Loader2, MapPin, XCircle } from "lucide-react";
import { PageHeader } from "@/components/page-header";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { StatusBadge } from "@/components/status-badge";
import { buttonVariants } from "@/components/ui/button";
import { cn } from "@/lib/utils";
import { trackReport } from "@/lib/api";
import type { ReportStatus, ReportTracking } from "@/types";

const POLL_MS = 5000;
const STORAGE_KEY = "rescuelink:lastReport";

const STEPS: { status: ReportStatus; title: string; detail: string }[] = [
  { status: "PENDING", title: "Report received", detail: "Logged and queued for dispatch" },
  { status: "ASSIGNED", title: "Ambulance reserved", detail: "A unit is being dispatched" },
  { status: "IN_PROGRESS", title: "Crew responding", detail: "Paramedics are on the way" },
  { status: "RESOLVED", title: "Incident resolved", detail: "The mission is complete" },
];

function currentStep(status: ReportStatus): number {
  return STEPS.findIndex((step) => step.status === status);
}

function TrackView() {
  const searchParams = useSearchParams();
  const [token, setToken] = useState<string | null>(null);
  const [resolvedToken, setResolvedToken] = useState(false);
  const [data, setData] = useState<ReportTracking | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  // Resolve the token from the URL, or fall back to the reporter's last report.
  useEffect(() => {
    let next = searchParams.get("token");
    if (!next) {
      try {
        const saved = localStorage.getItem(STORAGE_KEY);
        if (saved) next = JSON.parse(saved).token ?? null;
      } catch {
        // ignore
      }
    }
    // Defer so the effect doesn't call setState synchronously.
    queueMicrotask(() => {
      setToken(next);
      setResolvedToken(true);
    });
  }, [searchParams]);

  const refresh = useCallback(async (value: string) => {
    try {
      setData(await trackReport(value));
      setError(null);
    } catch {
      setError("We couldn't find a report for this link. Check the link and try again.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!resolvedToken) return;
    if (!token) {
      queueMicrotask(() => setLoading(false));
      return;
    }
    queueMicrotask(() => void refresh(token));
    const id = setInterval(() => void refresh(token), POLL_MS);
    return () => clearInterval(id);
  }, [token, resolvedToken, refresh]);

  if (loading) {
    return (
      <div className="flex items-center justify-center py-16 text-sm text-muted-foreground">
        <Loader2 className="mr-2 size-4 animate-spin" aria-hidden="true" /> Loading your report…
      </div>
    );
  }

  if (!token) {
    return (
      <Card className="mt-2">
        <CardContent className="py-10 text-center text-sm text-muted-foreground">
          No report link found. Submit an emergency report first, then use its tracking link.
          <div className="mt-4">
            <Link href="/report" className={buttonVariants({ variant: "default", size: "sm" })}>
              Report an emergency
            </Link>
          </div>
        </CardContent>
      </Card>
    );
  }

  if (error || !data) {
    return (
      <Card className="mt-2">
        <CardContent className="py-10 text-center text-sm text-muted-foreground">
          {error ?? "Report not found."}
        </CardContent>
      </Card>
    );
  }

  const cancelled = data.status === "CANCELLED";
  const activeStep = currentStep(data.status);
  const updated = data.updatedAt ?? data.reportedAt;

  return (
    <Card className="mt-2">
      <CardHeader>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <CardTitle className="font-mono text-lg">{data.reference}</CardTitle>
          <StatusBadge status={data.status} />
        </div>
        <CardDescription className="flex items-center gap-1.5">
          <MapPin className="size-3.5" aria-hidden="true" /> {data.locationText} · {data.emergencyType}
        </CardDescription>
      </CardHeader>
      <CardContent className="space-y-6">
        {cancelled ? (
          <div className="flex items-center gap-3 rounded-lg border border-destructive/30 bg-destructive/5 p-4 text-sm">
            <XCircle className="size-5 shrink-0 text-destructive" aria-hidden="true" />
            <span>This report was cancelled. If you still need help, please submit a new report.</span>
          </div>
        ) : (
          <ol className="space-y-5">
            {STEPS.map((step, index) => {
              const done = index < activeStep;
              const active = index === activeStep;
              return (
                <li key={step.status} className="flex items-start gap-3">
                  <span
                    className={cn(
                      "mt-0.5 flex size-7 shrink-0 items-center justify-center rounded-full border text-xs font-semibold",
                      done && "border-primary bg-primary text-primary-foreground",
                      active && "border-primary bg-primary/10 text-primary",
                      !done && !active && "border-border bg-secondary text-muted-foreground",
                    )}
                  >
                    {done ? <Check className="size-4" aria-hidden="true" /> : index + 1}
                  </span>
                  <div className={cn(!done && !active && "opacity-60")}>
                    <p className="text-sm font-medium text-foreground">{step.title}</p>
                    <p className="text-xs text-muted-foreground">
                      {active ? (
                        <span className="inline-flex items-center gap-1 text-primary">
                          <span className="size-1.5 animate-pulse rounded-full bg-primary" aria-hidden="true" />
                          {step.detail}
                        </span>
                      ) : (
                        step.detail
                      )}
                    </p>
                  </div>
                </li>
              );
            })}
          </ol>
        )}

        <p className="border-t border-border/80 pt-4 text-xs text-muted-foreground">
          Updates automatically every few seconds · Last update{" "}
          {new Date(updated).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", second: "2-digit" })}
        </p>
      </CardContent>
    </Card>
  );
}

export default function TrackReportPage() {
  return (
    <div className="mx-auto max-w-2xl px-4 py-10 sm:px-6">
      <PageHeader
        title="Track your report"
        description="Live status of your emergency report — no sign-in needed."
      />
      <Suspense fallback={null}>
        <TrackView />
      </Suspense>
    </div>
  );
}
