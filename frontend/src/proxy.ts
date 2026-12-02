import { NextResponse, type NextRequest } from "next/server";
import {
  decodeSession,
  ROLE_HOME,
  ROLE_LOGIN,
  SESSION_COOKIE,
  type StaffRole,
} from "@/lib/session-token";

// Optimistic route guard: reads the login cookie only (no backend call).
// The backend still verifies the token signature on every API request.

const PROTECTED: { prefix: string; role: StaffRole }[] = [
  { prefix: "/dispatcher", role: "DISPATCHER" },
  { prefix: "/operator", role: "OPERATOR" },
];

const under = (pathname: string, prefix: string) =>
  pathname === prefix || pathname.startsWith(`${prefix}/`);

export function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  const session = decodeSession(request.cookies.get(SESSION_COOKIE)?.value);

  if (under(pathname, "/login")) {
    // Already signed in: skip the sign-in pages.
    return session
      ? NextResponse.redirect(new URL(ROLE_HOME[session.role], request.url))
      : NextResponse.next();
  }

  const rule = PROTECTED.find(({ prefix }) => under(pathname, prefix));
  if (!rule) return NextResponse.next();

  if (!session) {
    // Send the visitor to the sign-in page of the console they tried to open.
    const login = new URL(ROLE_LOGIN[rule.role], request.url);
    login.searchParams.set("next", `${pathname}${search}`);
    return NextResponse.redirect(login);
  }
  if (session.role !== rule.role) {
    // Signed in, but this console belongs to the other role.
    return NextResponse.redirect(new URL(ROLE_HOME[session.role], request.url));
  }
  return NextResponse.next();
}

export const config = {
  matcher: ["/login", "/login/:path*", "/dispatcher/:path*", "/operator/:path*"],
};
