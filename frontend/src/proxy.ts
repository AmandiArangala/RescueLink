import { NextResponse, type NextRequest } from "next/server";
import {
  decodeSession,
  ROLE_HOME,
  SESSION_COOKIE,
  type StaffRole,
} from "@/lib/session-token";

// Optimistic route guard: reads the login cookie only (no backend call).
// The backend still verifies the token signature on every API request.

const PROTECTED: { prefix: string; role: StaffRole }[] = [
  { prefix: "/dispatcher", role: "DISPATCHER" },
  { prefix: "/operator", role: "OPERATOR" },
];

export function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  const session = decodeSession(request.cookies.get(SESSION_COOKIE)?.value);

  if (pathname === "/login") {
    // Already signed in: skip the form.
    return session
      ? NextResponse.redirect(new URL(ROLE_HOME[session.role], request.url))
      : NextResponse.next();
  }

  const rule = PROTECTED.find(
    ({ prefix }) => pathname === prefix || pathname.startsWith(`${prefix}/`),
  );
  if (!rule) return NextResponse.next();

  if (!session) {
    const login = new URL("/login", request.url);
    login.searchParams.set("next", `${pathname}${search}`);
    return NextResponse.redirect(login);
  }
  if (session.role !== rule.role) {
    // Signed in, but this page belongs to the other role.
    return NextResponse.redirect(new URL(ROLE_HOME[session.role], request.url));
  }
  return NextResponse.next();
}

export const config = {
  matcher: ["/login", "/dispatcher/:path*", "/operator/:path*"],
};
