import { SetupStatus } from "@/components/SetupStatus";

// Setup check page. Member 5 replaces this with the role-selection landing page.
export default function Home() {
  return (
    <main className="min-h-screen p-10 space-y-2">
      <h1 className="text-3xl font-bold">RescueLink</h1>
      <SetupStatus />
    </main>
  );
}
