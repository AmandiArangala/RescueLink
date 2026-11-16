import { SystemStatus } from "@/components/system-status";

export function SiteFooter() {
  return (
    <footer className="border-t bg-card">
      <div className="mx-auto flex max-w-6xl flex-col gap-3 px-4 py-6 text-sm sm:px-6 md:flex-row md:items-center md:justify-between">
        <p className="text-muted-foreground">
          RescueLink is an educational prototype, not a live emergency service.{" "}
          <span className="font-medium text-foreground">In a real emergency, call 1990.</span>
        </p>
        <SystemStatus />
      </div>
    </footer>
  );
}
