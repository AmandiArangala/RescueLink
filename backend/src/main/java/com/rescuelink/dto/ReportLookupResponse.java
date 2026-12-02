package com.rescuelink.dto;

/** The tracking token for a report found by reference + phone number. */
public record ReportLookupResponse(String reference, String trackingToken) {
}
