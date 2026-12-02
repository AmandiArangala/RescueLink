"use client";

import Link from "next/link";
import { useEffect, useState, type FormEvent } from "react";
import { PageHeader } from "@/components/page-header";
import { Badge } from "@/components/ui/badge";
import { buttonVariants } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import {
  PhoneCall,
  ShieldAlert,
  Clock,
  AlertTriangle,
  AlertCircle,
  Radio,
} from "lucide-react";
import { ReportForm } from "./components/report-form";
import { ReportConfirmation } from "./components/report-confirmation";
import { DEFAULT_REPORT_FORM } from "./constants";
import { validateReportForm } from "./validation";
import { ApiError, createEmergencyReport, getFormOptions } from "@/lib/api";
import { listMyReports, rememberReport, type SavedReport } from "@/lib/my-reports";
import type {
  EmergencyReport,
  EmergencyType,
  FormOptionsResponse,
  CreateReportRequest,
  ReportFormData,
  ReportFormErrors,
} from "@/types";

export default function ReportPage() {
  const [formData, setFormData] = useState<ReportFormData>(DEFAULT_REPORT_FORM);
  const [formOptions, setFormOptions] = useState<FormOptionsResponse | null>(null);
  const [submittedReport, setSubmittedReport] = useState<EmergencyReport | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [errors, setErrors] = useState<ReportFormErrors>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [savedReports, setSavedReports] = useState<SavedReport[]>([]);

  // Surface the reports made from this device (saved on submit) so the
  // reporter can reopen their live tracking when they come back.
  useEffect(() => {
    const value = listMyReports();
    queueMicrotask(() => setSavedReports(value));
  }, [submittedReport]);

  useEffect(() => {
    let cancelled = false;
    getFormOptions(true)
      .then((options) => {
        if (!cancelled) {
          setFormOptions(options);
        }
      })
      .catch(() => {
        // Fallback constants inside the picker components remain active.
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const handleReset = () => {
    setFormData(DEFAULT_REPORT_FORM);
    setSubmittedReport(null);
    setErrors({});
    setSubmitError(null);
    setIsSubmitting(false);
  };

  const handleFormChange = (updatedData: ReportFormData) => {
    setFormData(updatedData);
    if (submitError) setSubmitError(null);

    // Real-time error dismissal when user corrects the field
    setErrors((prev) => {
      if (Object.keys(prev).length === 0) return prev;
      const next = { ...prev };
      if (updatedData.emergencyType && next.emergencyType) delete next.emergencyType;
      if (updatedData.locationText.trim() && next.locationText) delete next.locationText;
      if (updatedData.reporterPhone.trim() && next.reporterPhone) delete next.reporterPhone;
      if (updatedData.description.length <= 500 && next.description) delete next.description;
      return next;
    });
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (isSubmitting) return;

    const result = validateReportForm(formData);
    setErrors(result.errors);

    if (!result.isValid) {
      return;
    }

    setIsSubmitting(true);
    setSubmitError(null);

    try {
      const payload: CreateReportRequest = {
        emergencyType: formData.emergencyType as EmergencyType,
        locationText: formData.locationText.trim(),
        description: formData.description.trim() || undefined,
        reporterPhone: formData.reporterPhone.trim(),
      };

      const newReport = await createEmergencyReport(payload, false);
      // Remember every report's tracking token on this device, so a reporter
      // who sends several reports can follow all of them later.
      if (newReport.trackingToken) {
        rememberReport({
          token: newReport.trackingToken,
          reference: `RPT-${String(newReport.id).padStart(4, "0")}`,
          emergencyType: newReport.emergencyType,
          locationText: newReport.locationText,
          reportedAt: newReport.reportedAt,
        });
      }
      setSubmittedReport(newReport);
    } catch (err: unknown) {
      let message = "Failed to transmit emergency report. Please try again.";
      if (err instanceof ApiError && err.body && typeof err.body === "object") {
        const record = err.body as Record<string, unknown>;
        if (Array.isArray(record.details) && record.details.length > 0) {
          message = record.details.map(String).join(" · ");
        } else if (typeof record.message === "string") {
          message = record.message;
        }
      } else if (err instanceof Error) {
        message = err.message;
      }
      setSubmitError(message);
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="mx-auto max-w-6xl px-3.5 py-6 sm:px-6 sm:py-12">
      <PageHeader
        title="Report an emergency"
        description="Submit immediate patient details, incident location, and callback number for priority ambulance dispatch."
        actions={
          <Badge
            variant="outline"
            className="gap-1.5 border-emergency/25 bg-emergency-soft text-emergency dark:border-emergency/30"
          >
            <span className="size-1.5 rounded-full bg-emergency animate-pulse" aria-hidden="true" />
            Priority Dispatch Channel
          </Badge>
        }
      />

      {!submittedReport && savedReports.length > 0 && (
        <div className="mt-6 flex flex-col gap-3 rounded-xl border border-primary/30 bg-primary/5 p-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-center gap-3">
            <Radio className="size-4 shrink-0 text-primary" aria-hidden="true" />
            <p className="text-sm text-foreground">
              {savedReports.length === 1 ? (
                <>
                  You have a recent report{" "}
                  <span className="font-mono font-semibold">{savedReports[0].reference}</span>. Track its
                  live status.
                </>
              ) : (
                <>
                  You have <span className="font-semibold">{savedReports.length} reports</span> from
                  this device. Track their live status.
                </>
              )}
            </p>
          </div>
          <Link
            href={
              savedReports.length === 1
                ? `/report/track?token=${encodeURIComponent(savedReports[0].token)}`
                : "/report/track"
            }
            className={buttonVariants({ variant: "default", size: "sm", className: "shrink-0 rounded-full" })}
          >
            Track status
          </Link>
        </div>
      )}

      <div className="mt-6 sm:mt-10">
        {submittedReport ? (
          <ReportConfirmation report={submittedReport} onReset={handleReset} />
        ) : (
          /* Main Reporting Form Layout */
          <div className="grid grid-cols-1 gap-8 lg:grid-cols-12 lg:gap-10">
            {/* Form Column */}
            <div className="lg:col-span-8">
              <Card className="border border-border bg-card shadow-xs">
                <CardHeader className="pb-4">
                  <CardTitle className="text-xl font-semibold tracking-tight">
                    Incident Details
                  </CardTitle>
                  <CardDescription className="text-muted-foreground">
                    Provide accurate information so the dispatch team can assign the nearest ready ambulance.
                  </CardDescription>
                </CardHeader>
                <CardContent className="pt-2">
                  {submitError && (
                    <div
                      className="mb-6 flex items-start gap-3 rounded-xl border border-destructive/30 bg-destructive/10 p-4 text-xs font-medium text-destructive"
                      role="alert"
                    >
                      <AlertCircle className="size-4 shrink-0 mt-0.5" aria-hidden="true" />
                      <div>
                        <p className="font-semibold">Transmission Failed</p>
                        <p className="mt-0.5">{submitError}</p>
                      </div>
                    </div>
                  )}

                  <ReportForm
                    data={formData}
                    onChange={handleFormChange}
                    onSubmit={handleSubmit}
                    errors={errors}
                    availableTypes={formOptions?.emergencyTypes}
                    predefinedLocations={formOptions?.predefinedLocations}
                    isSubmitting={isSubmitting}
                  />
                </CardContent>
              </Card>
            </div>

            {/* Assistance Guidelines Sidebar */}
            <div className="space-y-6 lg:col-span-4">
              <Card className="border border-border bg-secondary/50 shadow-none">
                <CardHeader className="pb-3">
                  <div className="flex items-center gap-2 text-foreground">
                    <ShieldAlert className="size-5 text-emergency shrink-0" aria-hidden="true" />
                    <CardTitle className="text-base font-medium">While help is on the way</CardTitle>
                  </div>
                  <CardDescription className="text-muted-foreground text-xs">
                    Essential guidelines once your emergency report is transmitted.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-4 text-sm text-muted-foreground">
                  <div className="flex items-start gap-3">
                    <PhoneCall className="mt-0.5 size-4 shrink-0 text-foreground" aria-hidden="true" />
                    <div>
                      <p className="font-medium text-foreground text-xs sm:text-sm">Keep your line open</p>
                      <p className="text-xs text-muted-foreground leading-relaxed">
                        Dispatchers or ambulance crew may call to confirm specific entry gates.
                      </p>
                    </div>
                  </div>

                  <div className="flex items-start gap-3">
                    <Clock className="mt-0.5 size-4 shrink-0 text-foreground" aria-hidden="true" />
                    <div>
                      <p className="font-medium text-foreground text-xs sm:text-sm">30-second target assignment</p>
                      <p className="text-xs text-muted-foreground leading-relaxed">
                        Ready units at hospital are reserved and dispatched immediately.
                      </p>
                    </div>
                  </div>

                  <div className="flex items-start gap-3">
                    <AlertTriangle className="mt-0.5 size-4 shrink-0 text-foreground" aria-hidden="true" />
                    <div>
                      <p className="font-medium text-foreground text-xs sm:text-sm">Stay safe</p>
                      <p className="text-xs text-muted-foreground leading-relaxed">
                        Do not move accident casualties unless there is imminent fire or hazard.
                      </p>
                    </div>
                  </div>
                </CardContent>
              </Card>

              {/* Direct Voice Helpline fallback */}
              <div className="rounded-xl border border-border bg-card p-4 text-xs text-muted-foreground">
                <p className="font-medium text-foreground">Immediate Voice Dispatch Desk</p>
                <p className="mt-1 leading-relaxed">
                  For urgent verbal coordination, contact Hospital Emergency Desk at{" "}
                  <strong className="text-foreground font-semibold">+94 11 269 1111</strong>.
                </p>
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
