"use client";

import { CheckCircle2 } from "lucide-react";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { StatusBadge } from "@/components/status-badge";
import type { EmergencyReport } from "@/types";

interface ReportConfirmationProps {
  report: EmergencyReport;
  onReset: () => void;
}

export function ReportConfirmation({ report, onReset }: ReportConfirmationProps) {
  const formattedTime = new Date(report.reportedAt).toLocaleTimeString([], {
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
    hour12: true,
  });

  const formattedDate = new Date(report.reportedAt).toLocaleDateString([], {
    month: "short",
    day: "numeric",
    year: "numeric",
  });

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <Card className="border border-border bg-card shadow-sm">
        <CardHeader className="text-center pb-6 border-b border-border/80">
          <div className="mx-auto mb-3 flex size-14 items-center justify-center rounded-full bg-secondary border border-border text-foreground">
            <CheckCircle2 className="size-7 text-foreground" aria-hidden="true" />
          </div>

          <CardTitle className="text-2xl font-semibold tracking-tight text-foreground">
            Emergency Report Logged
          </CardTitle>

          <CardDescription className="text-sm text-muted-foreground mt-1">
            Incident Reference{" "}
            <span className="font-mono font-semibold text-foreground">
              #RPT-{String(report.id).padStart(4, "0")}
            </span>{" "}
            • Transmitted {formattedDate} at {formattedTime}
          </CardDescription>
        </CardHeader>

        <CardContent className="pt-6 space-y-6">
          {/* Status Badge Strip */}
          <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 rounded-xl border border-border bg-secondary/40 px-4 py-3">
            <div className="flex items-center gap-2.5">
              <span className="text-xs font-medium text-muted-foreground">Incident Status:</span>
              <StatusBadge status={report.status} />
            </div>
            <span className="text-xs text-muted-foreground flex items-center gap-1.5">
              <span className="size-1.5 rounded-full bg-emergency animate-pulse" aria-hidden="true" />
              Awaiting Ambulance Reservation
            </span>
          </div>

          {/* Slots for Details Grid , Notice  and Actions */}
          <div
            id="confirmation-details-slot"
            className="rounded-lg border border-dashed p-6 text-center text-xs text-muted-foreground"
          >
            Incident summary details, timeline notice, and actions will be mounted here.
          </div>
        </CardContent>
      </Card>
    </div>
  );
}
