import type { Metadata } from "next";
import { DispatcherShell } from "@/components/dispatcher/dispatcher-shell";

export const metadata: Metadata = {
  title: "Dispatch console",
};

export default function DispatcherLayout({ children }: LayoutProps<"/dispatcher">) {
  return <DispatcherShell>{children}</DispatcherShell>;
}
