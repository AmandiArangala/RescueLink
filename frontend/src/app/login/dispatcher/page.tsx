import type { Metadata } from "next";
import { StaffLoginForm } from "@/components/staff/staff-login-form";

export const metadata: Metadata = {
  title: "Dispatcher sign in",
};

export default function DispatcherLoginPage() {
  return <StaffLoginForm role="DISPATCHER" />;
}
