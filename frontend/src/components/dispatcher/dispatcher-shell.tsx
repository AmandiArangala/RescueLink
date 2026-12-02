"use client";

import type { ReactNode } from "react";
import { LayoutDashboard, Network, Truck } from "lucide-react";
import { DispatcherDataProvider } from "@/components/dispatcher/dispatcher-data";
import { LiveNotifications } from "@/components/live-notifications";
import { StaffShell, type ShellNavItem } from "@/components/staff/staff-shell";
import { DISPATCHER_STREAM } from "@/lib/streams";

const NAV: ShellNavItem[] = [
  { href: "/dispatcher", label: "Overview", icon: LayoutDashboard },
  { href: "/dispatcher/fleet", label: "Fleet", icon: Truck },
  { href: "/dispatcher/network", label: "Network", icon: Network },
];

/** Dispatcher console: shell + one shared data layer for all its pages. */
export function DispatcherShell({ children }: { children: ReactNode }) {
  return (
    <StaffShell role="DISPATCHER" nav={NAV}>
      <DispatcherDataProvider>
        {children}
        <LiveNotifications stream={DISPATCHER_STREAM} role="DISPATCHER" />
      </DispatcherDataProvider>
    </StaffShell>
  );
}
