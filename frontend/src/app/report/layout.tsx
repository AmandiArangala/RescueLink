import type { Metadata } from "next";
import { PublicShell } from "@/components/public-shell";

export const metadata: Metadata = {
  title: "Report an emergency",
};

export default function ReportLayout({ children }: LayoutProps<"/report">) {
  return <PublicShell>{children}</PublicShell>;
}
