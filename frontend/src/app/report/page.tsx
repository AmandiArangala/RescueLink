"use client";

import { useState, type FormEvent } from "react";
import { PageHeader } from "@/components/page-header";
import { Badge } from "@/components/ui/badge";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { PhoneCall, ShieldAlert, Clock, AlertTriangle } from "lucide-react";
import { ReportForm } from "./components/report-form";
import { DEFAULT_REPORT_FORM } from "./constants";
import { validateReportForm } from "./validation";
import type { EmergencyReport, ReportFormData, ReportFormErrors } from "@/types";

export default function ReportPage() {
  const [formData, setFormData] = useState<ReportFormData>(DEFAULT_REPORT_FORM);
  const [submittedReport, setSubmittedReport] = useState<EmergencyReport | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [errors, setErrors] = useState<ReportFormErrors>({});

  const handleFormChange = (updatedData: ReportFormData) => {
    setFormData(updatedData);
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

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (isSubmitting) return;

    const result = validateReportForm(formData);
    setErrors(result.errors);

    if (!result.isValid) {
      return;
    }

    setIsSubmitting(true);
    // Temporary simulation for Commit 14 verification (live API is connected in Commit 21)
    setTimeout(() => {
      setIsSubmitting(false);
    }, 1500);
  };

  return (
    <div className="mx-auto max-w-6xl px-4 py-8 sm:py-12 sm:px-6">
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

      <div className="mt-8 sm:mt-10">
        {submittedReport ? (
          /* Confirmation View Slot (implemented in Day 2) */
          <div
            id="report-confirmation-container"
            className="rounded-xl border border-border bg-card p-8 sm:p-12 text-center"
          >
            <p className="text-sm text-muted-foreground">
              Confirmation details will render here upon successful submission.
            </p>
          </div>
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
                  <ReportForm
                    data={formData}
                    onChange={handleFormChange}
                    onSubmit={handleSubmit}
                    errors={errors}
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
