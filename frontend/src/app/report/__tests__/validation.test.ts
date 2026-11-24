import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { validateReportForm } from "../validation.ts";
import type { ReportFormData } from "../../../types";

describe("Emergency Report Validation Tests", () => {
  const validReport: ReportFormData = {
    emergencyType: "ACCIDENT",
    locationText: "Main Gate, Galle Road",
    description: "Two-vehicle collision with minor injuries",
    reporterPhone: "+94 77 123 4567",
  };

  it("should pass validation for a completely valid report", () => {
    const result = validateReportForm(validReport);
    assert.equal(result.isValid, true);
    assert.equal(Object.keys(result.errors).length, 0);
  });

  it("should fail validation when emergencyType is missing", () => {
    const invalidReport: ReportFormData = {
      ...validReport,
      emergencyType: "",
    };
    const result = validateReportForm(invalidReport);
    assert.equal(result.isValid, false);
    assert.equal(
      result.errors.emergencyType,
      "Please select the nature of the emergency."
    );
  });

  it("should fail validation when locationText is empty or whitespace", () => {
    const invalidReport: ReportFormData = {
      ...validReport,
      locationText: "   ",
    };
    const result = validateReportForm(invalidReport);
    assert.equal(result.isValid, false);
    assert.equal(
      result.errors.locationText,
      "Please provide an incident location or select a landmark."
    );
  });

  it("should fail validation when locationText is too short", () => {
    const invalidReport: ReportFormData = {
      ...validReport,
      locationText: "ab",
    };
    const result = validateReportForm(invalidReport);
    assert.equal(result.isValid, false);
    assert.equal(
      result.errors.locationText,
      "Location description is too brief (minimum 3 characters)."
    );
  });

  it("should fail validation when reporterPhone is empty", () => {
    const invalidReport: ReportFormData = {
      ...validReport,
      reporterPhone: "",
    };
    const result = validateReportForm(invalidReport);
    assert.equal(result.isValid, false);
    assert.equal(
      result.errors.reporterPhone,
      "Please enter a callback phone number."
    );
  });

  it("should fail validation when reporterPhone has insufficient digits", () => {
    const invalidReport: ReportFormData = {
      ...validReport,
      reporterPhone: "12345",
    };
    const result = validateReportForm(invalidReport);
    assert.equal(result.isValid, false);
    assert.match(result.errors.reporterPhone ?? "", /Please enter a valid phone number/);
  });

  it("should accept valid Sri Lankan local phone format (0771234567)", () => {
    const reportWithLocalPhone: ReportFormData = {
      ...validReport,
      reporterPhone: "0771234567",
    };
    const result = validateReportForm(reportWithLocalPhone);
    assert.equal(result.isValid, true);
    assert.equal(result.errors.reporterPhone, undefined);
  });

  it("should accept valid international phone format (+94771234567)", () => {
    const reportWithIntlPhone: ReportFormData = {
      ...validReport,
      reporterPhone: "+94771234567",
    };
    const result = validateReportForm(reportWithIntlPhone);
    assert.equal(result.isValid, true);
    assert.equal(result.errors.reporterPhone, undefined);
  });

  it("should pass validation when optional description is empty", () => {
    const reportWithoutDesc: ReportFormData = {
      ...validReport,
      description: "",
    };
    const result = validateReportForm(reportWithoutDesc);
    assert.equal(result.isValid, true);
    assert.equal(result.errors.description, undefined);
  });

  it("should fail validation when description exceeds 500 characters", () => {
    const longDesc = "a".repeat(501);
    const reportWithLongDesc: ReportFormData = {
      ...validReport,
      description: longDesc,
    };
    const result = validateReportForm(reportWithLongDesc);
    assert.equal(result.isValid, false);
    assert.equal(
      result.errors.description,
      "Incident description cannot exceed 500 characters."
    );
  });
});
