import { useSyncExternalStore } from "react";
import { decodeSession, SESSION_COOKIE, type Session } from "@/lib/session-token";

// The token lives in a cookie (not localStorage) so src/proxy.ts can redirect
// signed-out visitors before a protected page renders.

const CHANGE_EVENT = "rescuelink:session-change";

/** Fired when the backend rejects the stored token (expired or invalid). */
export const SESSION_EXPIRED_EVENT = "rescuelink:session-expired";

function readCookie(): string | null {
  if (typeof document === "undefined") return null;
  const prefix = `${SESSION_COOKIE}=`;
  const entry = document.cookie.split("; ").find((part) => part.startsWith(prefix));
  return entry ? decodeURIComponent(entry.slice(prefix.length)) : null;
}

/** The signed-in staff member, or null. */
export function readSession(): Session | null {
  return decodeSession(readCookie());
}

export function saveSession(token: string): Session | null {
  const session = decodeSession(token);
  if (!session) return null;
  const maxAge = Math.max(0, Math.floor((session.expiresAt - Date.now()) / 1000));
  const secure = window.location.protocol === "https:" ? "; Secure" : "";
  document.cookie =
    `${SESSION_COOKIE}=${encodeURIComponent(token)}; Path=/; Max-Age=${maxAge}; SameSite=Lax${secure}`;
  window.dispatchEvent(new Event(CHANGE_EVENT));
  return session;
}

export function clearSession(): void {
  if (typeof document === "undefined") return;
  document.cookie = `${SESSION_COOKIE}=; Path=/; Max-Age=0; SameSite=Lax`;
  window.dispatchEvent(new Event(CHANGE_EVENT));
}

// useSyncExternalStore needs a stable snapshot: re-decode only when the cookie changes.
let cachedToken: string | null = null;
let cachedSession: Session | null = null;

function snapshot(): Session | null {
  const token = readCookie();
  if (token !== cachedToken) {
    cachedToken = token;
    cachedSession = decodeSession(token);
  }
  return cachedSession;
}

function subscribe(onChange: () => void): () => void {
  window.addEventListener(CHANGE_EVENT, onChange);
  window.addEventListener("focus", onChange);
  return () => {
    window.removeEventListener(CHANGE_EVENT, onChange);
    window.removeEventListener("focus", onChange);
  };
}

/** Current session for client components; null on the server and when signed out. */
export function useSession(): Session | null {
  return useSyncExternalStore(subscribe, snapshot, () => null);
}
