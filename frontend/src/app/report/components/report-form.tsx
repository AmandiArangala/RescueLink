"use client";

import type { FormEvent } from "react";
import { EmergencyTypePicker } from "./emergency-type-picker";
import { LocationPicker } from "./location-picker";
import { PhoneInput } from "./phone-input";
import { DescriptionInput } from "./description-input";
import { SubmitButton } from "./submit-button";
import type { ReportFormData, ReportFormErrors } from "@/types";

interface ReportFormProps {
  data: ReportFormData;
  onChange: (data: ReportFormData) => void;
  onSubmit: (e: FormEvent) => void;
  errors: ReportFormErrors;
  isSubmitting?: boolean;
}

export function ReportForm({
  data,
  onChange,
  onSubmit,
  errors,
  isSubmitting = false,
}: ReportFormProps) {
  const handleFormSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (isSubmitting) return;
    onSubmit(e);
  };

  return (
    <form onSubmit={handleFormSubmit} noValidate aria-busy={isSubmitting}>
      <fieldset disabled={isSubmitting} className="space-y-6 sm:space-y-7 disabled:opacity-85">
        <EmergencyTypePicker
          value={data.emergencyType}
          onChange={(emergencyType) => onChange({ ...data, emergencyType })}
          error={errors.emergencyType}
          disabled={isSubmitting}
        />

        <div className="border-t border-border/80 pt-6">
          <LocationPicker
            value={data.locationText}
            onChange={(locationText) => onChange({ ...data, locationText })}
            error={errors.locationText}
            disabled={isSubmitting}
          />
        </div>

        <div className="border-t border-border/80 pt-6">
          <PhoneInput
            value={data.reporterPhone}
            onChange={(reporterPhone) => onChange({ ...data, reporterPhone })}
            error={errors.reporterPhone}
            disabled={isSubmitting}
          />
        </div>

        <div className="border-t border-border/80 pt-6">
          <DescriptionInput
            value={data.description}
            onChange={(description) => onChange({ ...data, description })}
            error={errors.description}
            disabled={isSubmitting}
          />
        </div>

        <div className="border-t border-border/80 pt-6 sm:pt-7">
          <SubmitButton isSubmitting={isSubmitting} />
        </div>
      </fieldset>
    </form>
  );
}
