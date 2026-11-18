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
import type { EmergencyReport, ReportFormData, ReportFormErrors } from "@/types";

export default function ReportPage() {
  const [formData, setFormData] = useState<ReportFormData>(DEFAULT_REPORT_FORM);
  const [submittedReport, setSubmittedReport] = useState<EmergencyReport | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [errors, setErrors] = useState<ReportFormErrors>({});

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    // Validation and live API submission are implemented in Day 2 (Commits 13 & 21)
  };

  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
      <PageHeader
        title="Report an emergency"
        description="Submit immediate patient details, incident location, and callback number for priority ambulance dispatch."
        actions={
          <Badge
            variant="outline"
            className="gap-1.5 border-emergency/30 bg-emergency-soft text-emergency"
          >
            <span className="size-1.5 rounded-full bg-emergency animate-pulse" aria-hidden="true" />
            Priority Dispatch Channel
          </Badge>
        }
      />

      <div className="mt-8">
        {submittedReport ? (
          /* Confirmation View Slot (implemented in Day 2) */
          <div
            id="report-confirmation-container"
            className="rounded-xl border bg-card p-8 text-center"
          >
            <p className="text-sm text-muted-foreground">
              Confirmation details will render here upon successful submission.
            </p>
          </div>
        ) : (
          /* Main Reporting Form Layout */
          <div className="grid grid-cols-1 gap-8 lg:grid-cols-12">
            {/* Form Column */}
            <div className="lg:col-span-8">
              <Card className="border bg-card shadow-sm">
                <CardHeader>
                  <CardTitle className="text-xl">Incident Details</CardTitle>
                  <CardDescription>
                    Provide accurate information so the dispatch team can assign the nearest ready ambulance.
                  </CardDescription>
                </CardHeader>
                <CardContent>
                  <ReportForm
                    data={formData}
                    onChange={setFormData}
                    onSubmit={handleSubmit}
                    errors={errors}
                    isSubmitting={isSubmitting}
                  />
                </CardContent>
              </Card>
            </div>

            {/* Assistance Guidelines Sidebar */}
            <div className="space-y-6 lg:col-span-4">
              <Card className="border bg-secondary/40">
                <CardHeader>
                  <div className="flex items-center gap-2 text-foreground">
                    <ShieldAlert className="size-5 text-emergency" aria-hidden="true" />
                    <CardTitle className="text-base">While help is on the way</CardTitle>
                  </div>
                  <CardDescription>
                    Essential instructions after lodging an emergency report.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-4 text-sm text-muted-foreground">
                  <div className="flex items-start gap-3">
                    <PhoneCall className="mt-0.5 size-4 shrink-0 text-foreground" />
                    <div>
                      <p className="font-medium text-foreground">Keep your line open</p>
                      <p className="text-xs">Dispatchers or the ambulance crew may call to confirm access points.</p>
                    </div>
                  </div>

                  <div className="flex items-start gap-3">
                    <Clock className="mt-0.5 size-4 shrink-0 text-foreground" />
                    <div>
                      <p className="font-medium text-foreground">30-second target assignment</p>
                      <p className="text-xs">Available units at hospital are reserved and dispatched immediately.</p>
                    </div>
                  </div>

                  <div className="flex items-start gap-3">
                    <AlertTriangle className="mt-0.5 size-4 shrink-0 text-foreground" />
                    <div>
                      <p className="font-medium text-foreground">Stay safe</p>
                      <p className="text-xs">Do not put yourself in danger to move accident casualties unless there is imminent fire hazard.</p>
                    </div>
                  </div>
                </CardContent>
              </Card>

              {/* Direct Voice Helpline fallback */}
              <div className="rounded-xl border bg-card p-4 text-xs text-muted-foreground">
                <p className="font-medium text-foreground">Immediate Voice Dispatcher</p>
                <p className="mt-1">
                  For urgent verbal coordination, contact Hospital Dispatch Desk at{" "}
                  <strong className="text-foreground">+94 11 269 1111</strong>.
                </p>
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
