import { ApiError, apiFetch } from "@/lib/api";
import { clearSession, saveSession } from "@/lib/session";
import type { Session } from "@/lib/session-token";

type LoginResponse = {
  token: string;
  expiresAt: string;
  username: string;
  displayName: string;
  role: string;
  ambulanceId: string | null;
};

/** POST /auth/login; stores the token in the session cookie on success. */
export async function signIn(username: string, password: string): Promise<Session> {
  const response = await apiFetch<LoginResponse>("/auth/login", {
    method: "POST",
    body: JSON.stringify({ username: username.trim(), password }),
  });
  const session = saveSession(response.token);
  if (!session) {
    throw new Error("The server returned an unusable login token.");
  }
  return session;
}

/** Forget the token. Tokens are stateless, so there is no server call. */
export function signOut(): void {
  clearSession();
}

/** A friendly message for a failed sign-in. */
export function signInErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 401) return "Incorrect username or password.";
    if (error.status === 400) return "Enter your username and password.";
    return error.message;
  }
  return "Could not reach the RescueLink backend. Is it running on port 8080?";
}
