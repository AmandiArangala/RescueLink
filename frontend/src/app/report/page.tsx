import { PageHeader } from "@/components/page-header";

export default function ReportPage() {
  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
      <PageHeader title="Report an emergency" description="Submit the emergency type, location and a callback number." />
      <div className="mt-8 rounded-xl border border-dashed bg-card p-10 text-center text-sm text-muted-foreground">
        Member 1 builds this page.
      </div>
    </div>
  );
}
