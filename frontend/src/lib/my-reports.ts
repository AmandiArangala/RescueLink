// Reports submitted from this browser, so an anonymous reporter can follow
// every report they made (not only the latest) without an account.
//
// Only the secret tracking token is needed to read a report's status; the
// other fields are a local summary so the list renders before it refreshes.
// Nothing here leaves the device.

const STORAGE_KEY = "rescuelink:myReports";
/** Older builds kept only the latest report under this key. */
const LEGACY_KEY = "rescuelink:lastReport";
const MAX_REPORTS = 20;

export type SavedReport = {
  token: string;
  reference: string;
  emergencyType?: string;
  locationText?: string;
  reportedAt?: string;
};

function read(): SavedReport[] {
  if (typeof window === "undefined") return [];
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    const list: SavedReport[] = raw ? JSON.parse(raw) : [];
    const valid = Array.isArray(list) ? list.filter((item) => typeof item?.token === "string") : [];

    // One-time move of the single report saved by older builds.
    const legacy = localStorage.getItem(LEGACY_KEY);
    if (legacy) {
      const parsed = JSON.parse(legacy);
      if (parsed?.token && !valid.some((item) => item.token === parsed.token)) {
        valid.push({ token: parsed.token, reference: parsed.reference ?? "Earlier report" });
      }
      localStorage.removeItem(LEGACY_KEY);
      localStorage.setItem(STORAGE_KEY, JSON.stringify(valid));
    }
    return valid;
  } catch {
    return [];
  }
}

function write(list: SavedReport[]) {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(list.slice(0, MAX_REPORTS)));
  } catch {
    // Storage full or disabled (private mode): tracking links still work.
  }
}

/** Saved reports, newest first. */
export function listMyReports(): SavedReport[] {
  return read();
}

/** Remember a report (newest first); updates the entry if the token is already saved. */
export function rememberReport(report: SavedReport): void {
  const rest = read().filter((item) => item.token !== report.token);
  write([report, ...rest]);
}

/** Remove a report from this device's list (the report itself is unaffected). */
export function forgetReport(token: string): void {
  write(read().filter((item) => item.token !== token));
}

/**
 * Pull a tracking token out of whatever the reporter pasted: a full tracking
 * link (…/report/track?token=abc) or the bare token.
 */
export function extractToken(input: string): string | null {
  const value = input.trim();
  if (!value) return null;
  try {
    const url = new URL(value);
    const token = url.searchParams.get("token");
    if (token) return token.trim();
  } catch {
    // Not a URL: treat it as the token itself.
  }
  return /^[A-Za-z0-9_-]{8,128}$/.test(value) ? value : null;
}
