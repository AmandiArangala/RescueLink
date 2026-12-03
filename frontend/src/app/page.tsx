import Link from "next/link";
import {
  Activity,
  ArrowRight,
  Ambulance,
  Building2,
  Clock3,
  Lock,
  MapPin,
  PhoneCall,
  Radio,
  ShieldCheck,
  Siren,
  Zap,
} from "lucide-react";
import { PublicShell } from "@/components/public-shell";
import { buttonVariants } from "@/components/ui/button";

const STEPS = [
  {
    icon: PhoneCall,
    title: "Report",
    text: "Anyone can send the emergency type, location and a callback number. No account needed.",
  },
  {
    icon: Building2,
    title: "Dispatch",
    text: "The hospital dispatcher sees it instantly and reserves the nearest ready ambulance.",
  },
  {
    icon: Lock,
    title: "Secure assignment",
    text: "The assignment reaches the ambulance over an encrypted channel and is confirmed on arrival.",
  },
  {
    icon: Activity,
    title: "Respond & track",
    text: "The crew accepts within 2 minutes, and you can follow the status of your report live.",
  },
];

const FEATURES = [
  {
    icon: Zap,
    title: "Real-time from end to end",
    text: "Reports, assignments and ambulance status stream live to every screen the moment they change.",
  },
  {
    icon: Radio,
    title: "Every ambulance accounted for",
    text: "Heartbeats every few seconds show which units are reachable, so only ready crews are dispatched.",
  },
  {
    icon: ShieldCheck,
    title: "Secure by design",
    text: "Encrypted dispatch, signed staff sessions and role-based access keep patient details safe.",
  },
];

export default function Home() {
  return (
    <PublicShell>
      {/* Hero */}
      <section className="relative overflow-hidden border-b">
        <div className="bg-grid mask-radial absolute inset-0" aria-hidden />
        <div
          className="absolute -top-40 left-1/2 size-[36rem] -translate-x-1/2 rounded-full bg-emergency/10 blur-3xl"
          aria-hidden
        />
        <div className="relative mx-auto grid max-w-6xl items-center gap-14 px-4 py-20 sm:px-6 md:py-28 lg:grid-cols-[1.15fr_1fr]">
          <div>
            <span className="inline-flex items-center gap-2 rounded-full border bg-background/80 px-3 py-1 text-xs font-medium backdrop-blur">
              <span className="relative flex size-2">
                <span className="absolute inset-0 rounded-full bg-emergency animate-rl-ping" />
                <span className="relative size-2 rounded-full bg-emergency" />
              </span>
              Hospital ambulance dispatch
            </span>
            <h1 className="mt-6 text-5xl font-semibold tracking-tight text-balance sm:text-6xl">
              Help, dispatched <span className="text-emergency">in seconds.</span>
            </h1>
            <p className="mt-6 max-w-xl text-lg text-muted-foreground text-pretty">
              RescueLink connects the public, hospital dispatchers and ambulance crews, so every
              emergency is assigned, confirmed and tracked in real time.
            </p>
            <div className="mt-9 flex flex-wrap gap-3">
              <Link
                href="/report"
                className={buttonVariants({ variant: "emergency", size: "xl", className: "h-12 px-6" })}
              >
                <Siren aria-hidden />
                Report an emergency
              </Link>
              <Link
                href="/report/track"
                className={buttonVariants({ variant: "outline", size: "xl", className: "h-12 px-6" })}
              >
                Track my report
                <ArrowRight aria-hidden />
              </Link>
            </div>
            <p className="mt-5 text-sm text-muted-foreground">
              Life-threatening emergency? <span className="font-medium text-foreground">Call 1990</span>{" "}
              as well.
            </p>
          </div>

          <HeroPreview />
        </div>
      </section>

      {/* Stats band */}
      <section className="border-b bg-background">
        <dl className="mx-auto grid max-w-6xl grid-cols-2 gap-px bg-border px-0 md:grid-cols-4">
          <Stat value="2 min" label="for a crew to accept" />
          <Stat value="5 s" label="ambulance heartbeat" />
          <Stat value="TLS" label="encrypted dispatch" />
          <Stat value="Live" label="status for reporters" />
        </dl>
      </section>

      {/* How it works */}
      <section id="how-it-works" className="scroll-mt-16 bg-secondary/50">
        <div className="mx-auto max-w-6xl px-4 py-20 sm:px-6 md:py-24">
          <div className="max-w-2xl">
            <p className="text-sm font-semibold text-emergency">How it works</p>
            <h2 className="mt-2 text-3xl font-semibold tracking-tight sm:text-4xl">
              From your report to an ambulance on the way
            </h2>
          </div>
          <ol className="mt-12 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {STEPS.map((step, index) => (
              <li key={step.title} className="rounded-2xl bg-background p-6 shadow-xs ring-1 ring-border">
                <div className="flex items-center justify-between">
                  <span className="flex size-11 items-center justify-center rounded-xl bg-secondary">
                    <step.icon className="size-5" aria-hidden />
                  </span>
                  <span className="font-mono text-sm text-muted-foreground">0{index + 1}</span>
                </div>
                <h3 className="mt-6 font-semibold">{step.title}</h3>
                <p className="mt-1.5 text-sm leading-relaxed text-muted-foreground">{step.text}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      {/* Features */}
      <section className="bg-background">
        <div className="mx-auto grid max-w-6xl gap-10 px-4 py-20 sm:px-6 md:grid-cols-3 md:py-24">
          {FEATURES.map((feature) => (
            <div key={feature.title}>
              <feature.icon className="size-6 text-emergency" aria-hidden />
              <h3 className="mt-4 text-lg font-semibold tracking-tight">{feature.title}</h3>
              <p className="mt-2 text-sm leading-relaxed text-muted-foreground">{feature.text}</p>
            </div>
          ))}
        </div>
      </section>

      {/* CTA */}
      <section className="px-4 pb-20 sm:px-6">
        <div className="relative mx-auto max-w-6xl overflow-hidden rounded-3xl bg-[oklch(0.17_0.01_270)] px-8 py-14 text-white sm:px-14">
          <div className="bg-grid-light mask-radial absolute inset-0" aria-hidden />
          <div
            className="absolute -right-24 -bottom-24 size-80 rounded-full bg-emergency/35 blur-3xl"
            aria-hidden
          />
          <div className="relative flex flex-col gap-8 md:flex-row md:items-center md:justify-between">
            <div className="max-w-xl">
              <h2 className="text-3xl font-semibold tracking-tight">Need an ambulance now?</h2>
              <p className="mt-3 text-white/70">
                Tell us what happened and where. A dispatcher is alerted the moment you submit.
              </p>
            </div>
            <Link
              href="/report"
              className={buttonVariants({ variant: "emergency", size: "xl", className: "h-12 px-6" })}
            >
              <Siren aria-hidden />
              Report an emergency
            </Link>
          </div>
        </div>
      </section>
    </PublicShell>
  );
}

/** Illustrative preview of a live mission (static, decorative). */
function HeroPreview() {
  return (
    <div className="relative" aria-hidden>
      <div className="rounded-3xl bg-background/90 p-2 shadow-2xl shadow-black/10 ring-1 ring-border backdrop-blur">
        <div className="rounded-2xl border bg-background">
          <div className="flex items-center justify-between rounded-t-2xl bg-emergency px-5 py-3 text-emergency-foreground">
            <span className="flex items-center gap-2 text-xs font-semibold tracking-wide uppercase">
              <span className="size-2 rounded-full bg-white" /> Incoming emergency
            </span>
            <span className="font-mono text-xs text-white/80">RPT-0042</span>
          </div>
          <div className="space-y-4 p-5">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-3">
                <span className="flex size-11 items-center justify-center rounded-xl bg-emergency-soft text-emergency-soft-foreground">
                  <Activity className="size-5" />
                </span>
                <div>
                  <p className="font-semibold">Cardiac</p>
                  <p className="text-xs text-muted-foreground">Reported just now</p>
                </div>
              </div>
              <span className="flex size-12 items-center justify-center rounded-full border-4 border-foreground text-sm font-semibold">
                1:24
              </span>
            </div>
            <div className="flex items-center gap-2 rounded-xl bg-secondary px-3 py-2.5 text-sm">
              <MapPin className="size-4 text-muted-foreground" />
              Faculty of Engineering Complex
            </div>
            <div className="grid grid-cols-2 gap-2">
              <span className="flex h-10 items-center justify-center rounded-full bg-emergency text-sm font-medium text-emergency-foreground">
                Accept
              </span>
              <span className="flex h-10 items-center justify-center rounded-full border text-sm font-medium">
                Decline
              </span>
            </div>
          </div>
        </div>
      </div>

      <div className="absolute -bottom-6 -left-6 hidden items-center gap-3 rounded-2xl bg-background px-4 py-3 shadow-xl ring-1 ring-border sm:flex">
        <span className="flex size-9 items-center justify-center rounded-xl bg-secondary">
          <Ambulance className="size-4.5" />
        </span>
        <div>
          <p className="text-sm font-semibold">AMB-02 accepted</p>
          <p className="flex items-center gap-1 text-xs text-muted-foreground">
            <Clock3 className="size-3" /> responded in 6 s
          </p>
        </div>
      </div>
    </div>
  );
}

function Stat({ value, label }: { value: string; label: string }) {
  return (
    <div className="flex flex-col-reverse bg-background px-6 py-8 text-center">
      <dt className="mt-1 text-sm text-muted-foreground">{label}</dt>
      <dd className="text-3xl font-semibold tracking-tight">{value}</dd>
    </div>
  );
}
