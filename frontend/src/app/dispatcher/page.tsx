import { PageHeader } from "@/components/page-header";

export default function DispatcherPage() {
  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
      <PageHeader title="Dispatcher dashboard" description="Pending reports, available ambulances and live assignment progress." />
      <div className="mt-8 rounded-xl border border-dashed bg-card p-10 text-center text-sm text-muted-foreground">
        Member 2 builds this page.
      </div>
    </div>
  );
}
