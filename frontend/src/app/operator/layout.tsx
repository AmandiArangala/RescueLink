import type { Metadata } from "next";
import { StaffShell } from "@/components/staff/staff-shell";

export const metadata: Metadata = {
  title: "Crew console",
};

export default function OperatorLayout({ children }: LayoutProps<"/operator">) {
  return <StaffShell role="OPERATOR">{children}</StaffShell>;
}
