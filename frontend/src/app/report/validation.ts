import type { ReportFormData, ReportFormErrors } from "@/types";

export interface ValidationResult {
  isValid: boolean;
  errors: ReportFormErrors;
}

/**
 * Validates the public emergency reporting form.
 * Ensures emergency nature is selected, location is non-empty, and callback phone is valid.
 */
export function validateReportForm(data: ReportFormData): ValidationResult {
  const errors: ReportFormErrors = {};

  // 1. Emergency Type validation (mandatory)
  if (!data.emergencyType) {
    errors.emergencyType = "Please select the nature of the emergency.";
  }

  // 2. Incident Location validation (mandatory, min 3 chars)
  const trimmedLocation = data.locationText.trim();
  if (!trimmedLocation) {
    errors.locationText = "Please provide an incident location or select a landmark.";
  } else if (trimmedLocation.length < 3) {
    errors.locationText = "Location description is too brief (minimum 3 characters).";
  }

  // 3. Callback Phone validation (mandatory, min 9 digits)
  const trimmedPhone = data.reporterPhone.trim();
  const digitsOnly = trimmedPhone.replace(/\D/g, "");
  const phonePattern = /^(\+?\d{1,4}[\s-]?)?\(?\d{2,4}\)?[\s.-]?\d{3,4}[\s.-]?\d{3,4}$/;

  if (!trimmedPhone) {
    errors.reporterPhone = "Please enter a callback phone number.";
  } else if (digitsOnly.length < 9 || digitsOnly.length > 15 || !phonePattern.test(trimmedPhone)) {
    errors.reporterPhone =
      "Please enter a valid phone number (e.g., +94 77 123 4567 or 0771234567).";
  }

  // 4. Description validation (optional, max 500 chars)
  if (data.description && data.description.length > 500) {
    errors.description = "Incident description cannot exceed 500 characters.";
  }

  return {
    isValid: Object.keys(errors).length === 0,
    errors,
  };
}
