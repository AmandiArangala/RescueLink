import type { Metadata } from "next";
import { StaffLoginForm } from "@/components/staff/staff-login-form";

export const metadata: Metadata = {
  title: "Crew sign in",
};

export default function OperatorLoginPage() {
  return <StaffLoginForm role="OPERATOR" />;
}
