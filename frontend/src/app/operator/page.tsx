import { PageHeader } from "@/components/page-header";

export default function OperatorPage() {
  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
      <PageHeader title="Operator dashboard" description="Current assignment, accept or decline, and mission status." />
      <div className="mt-8 rounded-xl border border-dashed bg-card p-10 text-center text-sm text-muted-foreground">
        Member 3 builds this page.
      </div>
    </div>
  );
}
