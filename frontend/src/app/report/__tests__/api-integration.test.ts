import { describe, it, beforeEach, afterEach } from "node:test";
import assert from "node:assert/strict";
import {
  getFormOptions,
  createEmergencyReport,
  createMockEmergencyReport,
} from "../../../lib/api.ts";
import type { CreateReportRequest, EmergencyReport } from "../../../types/index.ts";

describe("Frontend API Client Integration Tests", () => {
  const originalFetch = globalThis.fetch;

  afterEach(() => {
    globalThis.fetch = originalFetch;
  });

  const samplePayload: CreateReportRequest = {
    emergencyType: "ACCIDENT",
    locationText: "Main Gate, Galle Road",
    description: "Two cars collided",
    reporterPhone: "+94771234567",
  };

  it("createMockEmergencyReport creates a valid PENDING report envelope", () => {
    const mockReport = createMockEmergencyReport(samplePayload);
    assert.equal(mockReport.emergencyType, "ACCIDENT");
    assert.equal(mockReport.locationText, "Main Gate, Galle Road");
    assert.equal(mockReport.reporterPhone, "+94771234567");
    assert.equal(mockReport.status, "PENDING");
    assert.ok(mockReport.id > 0);
    assert.ok(mockReport.reportedAt);
  });

  it("getFormOptions returns parsed options when backend responds 200 OK", async () => {
    const mockResponse = {
      emergencyTypes: ["CARDIAC", "BREATHING", "ACCIDENT", "INJURY", "STROKE", "OTHER"],
      predefinedLocations: ["Main Gate, Galle Road", "University Medical Center"],
    };

    globalThis.fetch = (async () => {
      return new Response(JSON.stringify(mockResponse), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }) as typeof fetch;

    const result = await getFormOptions(false);
    assert.equal(result.emergencyTypes.length, 6);
    assert.equal(result.predefinedLocations.length, 2);
    assert.equal(result.predefinedLocations[0], "Main Gate, Galle Road");
  });

  it("getFormOptions falls back to predefined offline options when backend fails", async () => {
    globalThis.fetch = (async () => {
      throw new Error("Network connection refused");
    }) as typeof fetch;

    const result = await getFormOptions(true);
    assert.ok(result.emergencyTypes.includes("ACCIDENT"));
    assert.ok(result.predefinedLocations.includes("Main Gate, Galle Road"));
  });

  it("createEmergencyReport transmits payload and returns 201 Created report", async () => {
    const createdReport: EmergencyReport = {
      id: 42,
      emergencyType: "ACCIDENT",
      locationText: "Main Gate, Galle Road",
      description: "Two cars collided",
      reporterPhone: "+94771234567",
      status: "PENDING",
      reportedAt: "2026-11-23T06:00:00Z",
      updatedAt: "2026-11-23T06:00:00Z",
    };

    let capturedUrl = "";
    let capturedBody = "";

    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      capturedUrl = String(input);
      capturedBody = String(init?.body);
      return new Response(JSON.stringify(createdReport), {
        status: 201,
        headers: { "Content-Type": "application/json" },
      });
    }) as typeof fetch;

    const result = await createEmergencyReport(samplePayload, false);
    assert.ok(capturedUrl.endsWith("/reports"));
    const parsedBody = JSON.parse(capturedBody);
    assert.equal(parsedBody.emergencyType, "ACCIDENT");
    assert.equal(result.id, 42);
    assert.equal(result.status, "PENDING");
  });

  it("createEmergencyReport throws descriptive error when backend responds with 400 validation error", async () => {
    const errorResponse = {
      error: "VALIDATION_FAILED",
      message: "Validation failed for one or more fields",
      details: ["reporterPhone: Invalid phone number format"],
      timestamp: "2026-11-23T06:00:00Z",
    };

    globalThis.fetch = (async () => {
      return new Response(JSON.stringify(errorResponse), {
        status: 400,
        headers: { "Content-Type": "application/json" },
      });
    }) as typeof fetch;

    await assert.rejects(
      async () => {
        await createEmergencyReport(samplePayload, false);
      },
      (err: Error) => {
        return err.message.includes("Validation failed for one or more fields");
      }
    );
  });

  it("createEmergencyReport gracefully uses fallback simulation when backend is offline and fallback is enabled", async () => {
    globalThis.fetch = (async () => {
      throw new Error("ECONNREFUSED 127.0.0.1:8080");
    }) as typeof fetch;

    const result = await createEmergencyReport(samplePayload, true);
    assert.ok(result.id > 0);
    assert.equal(result.emergencyType, "ACCIDENT");
    assert.equal(result.status, "PENDING");
  });
});
