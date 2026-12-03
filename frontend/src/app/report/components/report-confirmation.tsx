"use client";

import Link from "next/link";
import { CopyLinkButton } from "@/components/copy-link-button";
import {
  CheckCircle2,
  MapPin,
  Phone,
  FileText,
  AlertCircle,
  Radio,
  Ambulance,
  Check,
  RotateCcw,
  Home,
} from "lucide-react";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Button, buttonVariants } from "@/components/ui/button";
import { StatusBadge } from "@/components/status-badge";
import { EMERGENCY_TYPE_OPTIONS } from "../constants";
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

  const typeOption = EMERGENCY_TYPE_OPTIONS.find((opt) => opt.type === report.emergencyType);
  const TypeIcon = typeOption?.icon ?? AlertCircle;
  const typeLabel = typeOption?.label ?? report.emergencyType;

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

          {/* Track-your-report link (public, no login) */}
          {report.trackingToken && (
            <div className="flex flex-col gap-3 rounded-xl border border-primary/30 bg-primary/5 p-4 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex items-start gap-3">
                <Radio className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden="true" />
                <div>
                  <p className="text-sm font-semibold text-foreground">Track this report live</p>
                  <p className="text-xs text-muted-foreground">
                    Saved on this device under Track a report. Copy the link to follow it on
                    another phone.
                  </p>
                </div>
              </div>
              <div className="flex shrink-0 gap-2">
              <CopyLinkButton
                path={`/report/track?token=${encodeURIComponent(report.trackingToken)}`}
                className="flex-1 rounded-full sm:flex-none"
              />
              <Link
                href={`/report/track?token=${encodeURIComponent(report.trackingToken)}`}
                className={buttonVariants({
                  variant: "default",
                  size: "sm",
                  className: "flex-1 rounded-full sm:flex-none",
                })}
              >
                Track status
              </Link>
              </div>
            </div>
          )}

          {/* 3-Step Live Dispatch Timeline */}
          <div className="rounded-xl border border-border bg-card p-4">
            <p className="text-xs font-semibold uppercase tracking-wider text-muted-foreground mb-4">
              Dispatch Progression
            </p>
            <div className="relative grid grid-cols-1 gap-4 sm:grid-cols-3">
              {/* Step 1: Complete */}
              <div className="flex items-center sm:flex-col sm:items-start gap-3">
                <div className="flex size-7 shrink-0 items-center justify-center rounded-full bg-primary text-primary-foreground text-xs font-semibold">
                  <Check className="size-4 text-primary-foreground" aria-hidden="true" />
                </div>
                <div>
                  <p className="text-xs font-semibold text-foreground">1. Report Received</p>
                  <p className="text-[11px] text-muted-foreground">Incident logged into system</p>
                </div>
              </div>

              {/* Step 2: Active */}
              <div className="flex items-center sm:flex-col sm:items-start gap-3">
                <div className="flex size-7 shrink-0 items-center justify-center rounded-full border border-emergency/40 bg-emergency-soft text-emergency text-xs font-semibold">
                  <span className="size-2 rounded-full bg-emergency animate-ping" aria-hidden="true" />
                </div>
                <div>
                  <p className="text-xs font-semibold text-foreground">2. Unit Reservation</p>
                  <p className="text-[11px] text-muted-foreground">Matching nearest ambulance</p>
                </div>
              </div>

              {/* Step 3: Upcoming */}
              <div className="flex items-center sm:flex-col sm:items-start gap-3 opacity-60">
                <div className="flex size-7 shrink-0 items-center justify-center rounded-full border border-border bg-secondary text-xs text-muted-foreground">
                  <Ambulance className="size-3.5 text-muted-foreground" aria-hidden="true" />
                </div>
                <div>
                  <p className="text-xs font-medium text-foreground">3. Crew En-Route</p>
                  <p className="text-[11px] text-muted-foreground">Paramedic mission active</p>
                </div>
              </div>
            </div>
          </div>

          {/* Submitted Incident Details Grid */}
          <div className="space-y-2">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
              Incident Summary
            </h3>
            <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-2">
              {/* Emergency Type */}
              <div className="flex min-w-0 items-start gap-3 rounded-xl border border-border bg-card p-3.5 shadow-2xs">
                <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-secondary text-foreground">
                  <TypeIcon className="size-5" aria-hidden="true" />
                </div>
                <div className="min-w-0 flex-1">
                  <p className="text-xs font-medium text-muted-foreground">Emergency Nature</p>
                  <p className="text-sm font-semibold text-foreground leading-snug break-words">{typeLabel}</p>
                  <p className="text-[11px] font-mono text-muted-foreground">{report.emergencyType}</p>
                </div>
              </div>

              {/* Location */}
              <div className="flex min-w-0 items-start gap-3 rounded-xl border border-border bg-card p-3.5 shadow-2xs">
                <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-secondary text-foreground">
                  <MapPin className="size-5" aria-hidden="true" />
                </div>
                <div className="min-w-0 flex-1">
                  <p className="text-xs font-medium text-muted-foreground">Incident Location</p>
                  <p className="text-sm font-semibold text-foreground leading-snug break-words">{report.locationText}</p>
                </div>
              </div>

              {/* Callback Phone */}
              <div className="flex min-w-0 items-start gap-3 rounded-xl border border-border bg-card p-3.5 shadow-2xs">
                <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-secondary text-foreground">
                  <Phone className="size-5" aria-hidden="true" />
                </div>
                <div className="min-w-0 flex-1">
                  <p className="text-xs font-medium text-muted-foreground">Callback Phone</p>
                  <a
                    href={`tel:${report.reporterPhone}`}
                    className="text-sm font-semibold text-foreground underline-offset-4 hover:underline leading-snug break-all sm:break-normal"
                  >
                    {report.reporterPhone}
                  </a>
                </div>
              </div>

              {/* Description */}
              <div className="flex min-w-0 items-start gap-3 rounded-xl border border-border bg-card p-3.5 shadow-2xs">
                <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-secondary text-foreground">
                  <FileText className="size-5" aria-hidden="true" />
                </div>
                <div className="min-w-0 flex-1">
                  <p className="text-xs font-medium text-muted-foreground">Additional Notes</p>
                  <p className="text-sm text-foreground leading-snug break-words">
                    {report.description ? (
                      report.description
                    ) : (
                      <span className="text-muted-foreground italic">None provided</span>
                    )}
                  </p>
                </div>
              </div>
            </div>
          </div>

          {/* Reassurance Public Notice Banner */}
          <div className="rounded-xl border border-border bg-secondary/50 p-4">
            <div className="flex items-start gap-3">
              <Radio className="mt-0.5 size-4 text-emergency shrink-0" aria-hidden="true" />
              <div className="space-y-1">
                <p className="text-xs font-semibold text-foreground">
                  Direct Hospital Dispatch Connection Active
                </p>
                <p className="text-xs text-muted-foreground leading-relaxed">
                  Your report is actively queued at the Colombo Central Dispatch Desk. Keep line{" "}
                  <strong className="text-foreground">{report.reporterPhone}</strong> accessible.
                  Paramedic crews may call for route confirmation upon approach.
                </p>
              </div>
            </div>
          </div>

          {/* Action Triggers: Reset / Submit Another & Return to Home */}
          <div className="flex flex-col-reverse sm:flex-row items-center justify-between gap-3 border-t border-border/80 pt-6">
            <Link
              href="/"
              className={buttonVariants({
                variant: "outline",
                size: "lg",
                className: "w-full sm:w-auto rounded-full gap-2",
              })}
            >
              <Home className="size-4" aria-hidden="true" />
              <span>Return to Home</span>
            </Link>

            <Button
              type="button"
              onClick={onReset}
              variant="default"
              size="lg"
              className="w-full sm:w-auto rounded-full gap-2 font-medium"
            >
              <RotateCcw className="size-4" aria-hidden="true" />
              <span>Submit Another Report</span>
            </Button>
          </div>
        </CardContent>
      </Card>
    </div>
  );
}
