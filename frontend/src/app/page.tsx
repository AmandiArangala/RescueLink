import type { ComponentType, ReactNode } from "react";
import Link from "next/link";
import {
  Activity,
  ArrowRight,
  Ambulance,
  Building2,
  Lock,
  PhoneCall,
  Radio,
  Siren,
} from "lucide-react";
import { buttonVariants } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { StatusBadge } from "@/components/status-badge";
import { cn } from "@/lib/utils";
import type { AmbulanceStatus } from "@/types";

const AMBULANCES = ["AMB-01", "AMB-02", "AMB-03"] as const;

const SAMPLE_FLEET: { id: string; name: string; status: AmbulanceStatus; reachable: boolean }[] = [
  { id: "AMB-01", name: "Ambulance unit 1", status: "AT_HOSPITAL", reachable: true },
  { id: "AMB-02", name: "Ambulance unit 2", status: "ON_EMERGENCY", reachable: true },
  { id: "AMB-03", name: "Ambulance unit 3", status: "RETURNING", reachable: false },
];

const STEPS = [
  {
    icon: PhoneCall,
    title: "Report",
    text: "A member of the public submits the emergency type, location and a callback number.",
  },
  {
    icon: Building2,
    title: "Dispatch",
    text: "The hospital dispatcher reserves an available, reachable ambulance in one step.",
  },
  {
    icon: Lock,
    title: "Secure assignment",
    text: "The assignment travels over TLS. The ambulance confirms delivery right away.",
  },
  {
    icon: Activity,
    title: "Respond & track",
    text: "The crew accepts and updates the mission. Every dashboard updates live.",
  },
];

export default function Home() {
  return (
    <>
      {/* Hero */}
      <section className="border-b bg-background">
        <div className="mx-auto grid max-w-6xl items-center gap-12 px-4 py-16 sm:px-6 md:py-24 lg:grid-cols-[1.1fr_1fr]">
          <div>
            <Badge variant="secondary" className="mb-5 gap-1.5">
              <span className="size-1.5 rounded-full bg-emergency" aria-hidden />
              Hospital ambulance dispatch
            </Badge>
            <h1 className="text-4xl font-semibold tracking-tight text-balance sm:text-5xl">
              Every second counts.{" "}
              <span className="text-muted-foreground">Every ambulance connected.</span>
            </h1>
            <p className="mt-5 max-w-xl text-lg text-muted-foreground text-pretty">
              RescueLink connects the public, hospital dispatchers and ambulance crews, so help is
              assigned, confirmed and tracked in real time.
            </p>
            <div className="mt-8 flex flex-wrap gap-3">
              <Link href="/report" className={buttonVariants({ variant: "emergency", size: "xl" })}>
                <Siren aria-hidden />
                Report an emergency
              </Link>
              <Link href="#roles" className={buttonVariants({ variant: "outline", size: "xl" })}>
                Staff access
                <ArrowRight aria-hidden />
              </Link>
            </div>
            <dl className="mt-10 grid max-w-lg grid-cols-3 gap-6 border-t pt-6">
              <Stat value="30 s" label="to accept or decline" />
              <Stat value="5 s" label="heartbeat interval" />
              <Stat value="Live" label="dashboard updates" />
            </dl>
          </div>

          {/* Sample fleet card: also a reference for how dashboards should look */}
          <Card className="bg-secondary/60 shadow-xl shadow-black/5 ring-1 ring-border">
            <CardHeader className="flex flex-row items-center justify-between">
              <div>
                <CardTitle>Fleet overview</CardTitle>
                <CardDescription>Ambulance status and connection</CardDescription>
              </div>
              <Badge variant="outline">Sample</Badge>
            </CardHeader>
            <CardContent className="space-y-3">
              {SAMPLE_FLEET.map((amb) => (
                <div
                  key={amb.id}
                  className="flex items-center justify-between gap-3 rounded-lg border bg-background px-3 py-2.5"
                >
                  <div className="flex items-center gap-3">
                    <span className="flex size-9 items-center justify-center rounded-md bg-secondary text-secondary-foreground">
                      <Ambulance className="size-4.5" aria-hidden />
                    </span>
                    <div>
                      <p className="text-sm font-medium">{amb.id}</p>
                      <p className="text-xs text-muted-foreground">{amb.name}</p>
                    </div>
                  </div>
                  <div className="flex flex-col items-end gap-1 sm:flex-row sm:items-center">
                    <StatusBadge status={amb.status} />
                    {!amb.reachable && <StatusBadge status="UNREACHABLE" />}
                  </div>
                </div>
              ))}
              <div className="flex items-center gap-2 rounded-lg border border-emergency/15 bg-emergency-soft text-emergency-soft-foreground px-3 py-2.5 text-sm">
                <Radio className="size-4 shrink-0" aria-hidden />
                <span>
                  <span className="font-medium">AMB-03</span> missed 3 heartbeats. Dispatcher alerted.
                </span>
              </div>
            </CardContent>
          </Card>
        </div>
      </section>

      {/* Role picker */}
      <section id="roles" className="scroll-mt-16 bg-secondary">
        <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 md:py-20">
        <div className="max-w-2xl">
          <h2 className="text-3xl font-semibold tracking-tight">Choose your role</h2>
          <p className="mt-2 text-muted-foreground">
            Demo access only. Each view is separated by role, not by a real sign-in.
          </p>
        </div>

        <div className="mt-10 grid gap-6 md:grid-cols-3">
          <RoleCard
            icon={Siren}
            iconClass="bg-emergency-soft text-emergency-soft-foreground"
            title="Report an emergency"
            audience="Public"
            text="Tell us what happened and where. A dispatcher is notified immediately."
          >
            <Link
              href="/report"
              className={cn(buttonVariants({ variant: "emergency-soft", size: "lg" }), "w-full")}
            >
              Start report
            </Link>
          </RoleCard>

          <RoleCard
            icon={Building2}
            iconClass="bg-secondary text-primary"
            title="Hospital dispatcher"
            audience="Hospital staff"
            text="Review incoming reports, assign available ambulances and monitor every mission."
          >
            <Link href="/dispatcher" className={cn(buttonVariants({ size: "lg" }), "w-full")}>
              Open dashboard
            </Link>
          </RoleCard>

          <RoleCard
            icon={Ambulance}
            iconClass="bg-secondary text-primary"
            title="Ambulance operator"
            audience="Ambulance crew"
            text="Accept or decline assignments and update mission status. Pick your vehicle:"
          >
            <div className="grid grid-cols-3 gap-2">
              {AMBULANCES.map((id) => (
                <Link
                  key={id}
                  href={`/operator?ambulance=${id}`}
                  className={buttonVariants({ variant: "secondary", size: "lg" })}
                >
                  {id}
                </Link>
              ))}
            </div>
          </RoleCard>
        </div>
        </div>
      </section>

      {/* How it works */}
      <section className="border-t bg-background">
        <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 md:py-20">
          <h2 className="text-3xl font-semibold tracking-tight">How it works</h2>
          <ol className="mt-10 grid gap-8 sm:grid-cols-2 lg:grid-cols-4">
            {STEPS.map((step, i) => (
              <li key={step.title} className="relative">
                <div className="flex items-center gap-3">
                  <span className="flex size-10 items-center justify-center rounded-full bg-primary text-sm font-semibold text-primary-foreground">
                    {i + 1}
                  </span>
                  <step.icon className="size-5 text-muted-foreground" aria-hidden />
                </div>
                <h3 className="mt-4 font-semibold">{step.title}</h3>
                <p className="mt-1 text-sm text-muted-foreground">{step.text}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>
    </>
  );
}

function Stat({ value, label }: { value: string; label: string }) {
  return (
    <div>
      <dt className="sr-only">{label}</dt>
      <dd className="text-2xl font-semibold tracking-tight">{value}</dd>
      <dd className="text-xs text-muted-foreground">{label}</dd>
    </div>
  );
}

function RoleCard({
  icon: Icon,
  iconClass,
  title,
  audience,
  text,
  children,
}: {
  icon: ComponentType<{ className?: string }>;
  iconClass: string;
  title: string;
  audience: string;
  text: string;
  children: ReactNode;
}) {
  return (
    <Card className="flex flex-col border-0 shadow-sm ring-1 ring-black/5 transition-shadow hover:shadow-md">
      <CardHeader>
        <div className="flex items-center justify-between">
          <span className={cn("flex size-11 items-center justify-center rounded-xl", iconClass)}>
            <Icon className="size-5" />
          </span>
          <span className="text-xs font-medium text-muted-foreground">{audience}</span>
        </div>
        <CardTitle className="mt-4 text-lg">{title}</CardTitle>
        <CardDescription>{text}</CardDescription>
      </CardHeader>
      <CardContent className="mt-auto">{children}</CardContent>
    </Card>
  );
}
