// Pure helpers for the login token. No browser APIs, so both the browser and
// src/proxy.ts can use them. The backend verifies the signature on every
// request; here we only read the claims for routing and display.

export const SESSION_COOKIE = "rl_session";

export type StaffRole = "DISPATCHER" | "OPERATOR";

export type Session = {
  token: string;
  username: string;
  displayName: string;
  role: StaffRole;
  /** Set for operators only, e.g. "AMB-02". */
  ambulanceId: string | null;
  /** Expiry in epoch milliseconds. */
  expiresAt: number;
};

/** Where each role lands after signing in. */
export const ROLE_HOME: Record<StaffRole, string> = {
  DISPATCHER: "/dispatcher",
  OPERATOR: "/operator",
};

/** Each role has its own sign-in page; /login itself is the staff portal chooser. */
export const ROLE_LOGIN: Record<StaffRole, string> = {
  DISPATCHER: "/login/dispatcher",
  OPERATOR: "/login/operator",
};

/** Read the claims of a token; null if it is malformed or expired. */
export function decodeSession(token: string | undefined | null, now = Date.now()): Session | null {
  if (!token) return null;
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  try {
    const base64 = parts[1].replace(/-/g, "+").replace(/_/g, "/");
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), "=");
    const bytes = Uint8Array.from(atob(padded), (char) => char.charCodeAt(0));
    const claims = JSON.parse(new TextDecoder().decode(bytes)) as Record<string, unknown>;

    const role = claims.role;
    const exp = typeof claims.exp === "number" ? claims.exp * 1000 : 0;
    if ((role !== "DISPATCHER" && role !== "OPERATOR") || exp <= now) return null;

    return {
      token,
      username: typeof claims.sub === "string" ? claims.sub : "",
      displayName: typeof claims.name === "string" ? claims.name : "",
      role,
      ambulanceId: typeof claims.ambulanceId === "string" ? claims.ambulanceId : null,
      expiresAt: exp,
    };
  } catch {
    return null;
  }
}

/**
 * A safe post-login destination: a local path the role may open, otherwise
 * the role's home page. Prevents open redirects via ?next=.
 */
export function landingPathFor(role: StaffRole, next: string | null | undefined): string {
  const home = ROLE_HOME[role];
  if (!next || !next.startsWith("/") || next.startsWith("//") || next.startsWith("/\\")) {
    return home;
  }
  return next === home || next.startsWith(`${home}/`) || next.startsWith(`${home}?`) ? next : home;
}
