# RescueLink UI Theme

How to keep every page looking the same. The landing page (`frontend/src/app/page.tsx`) is the reference.

## Colors

Apple-style: black, white and grey do the work. **Red is the only color**, kept for emergencies and alerts.
All colors are defined once in `frontend/src/app/globals.css`. Use the Tailwind class names below. Never hard-code hex values.

| Purpose | Approx. hex | Class examples | Use for |
| ------- | ----------- | -------------- | ------- |
| Ink (primary) | `#1d1d1f` | `bg-primary`, `text-foreground` | Main buttons (Assign, Accept, Open), headings, step numbers |
| Grey text | `#6e6e73` | `text-muted-foreground` | Secondary text, second line of headlines |
| Surface grey | `#f5f5f7` | `bg-secondary`, `bg-muted` | Section bands, icon tiles, neutral badges |
| White | `#ffffff` | `bg-background`, `bg-card` | Page and cards |
| Border | `#e5e5ea` | `border` | Card and section borders |
| Red (accent) | `#e5242a` | `bg-emergency`, `text-emergency` | **One** solid red button per screen (Report emergency) |
| Soft red | tint | `bg-emergency-soft`, `text-emergency-soft-foreground` | Alerts, secondary red buttons, critical badges |

Rules:

- Use solid red at most once per screen. Everything else red uses the soft version.
- Do not add new colors (no blue, teal, purple). If something needs emphasis, use ink, weight or size.
- Buttons are pill-shaped (`rounded-full`), as set in `button.tsx`.

### Status colors

Status badges are neutral grey pills. A small colored dot carries the meaning, and only critical statuses turn red. Always use `StatusBadge`.

| Dot | Meaning |
| --- | ------- |
| Green | Ready (At hospital, Reachable, Completed, Resolved) |
| Orange | Waiting (Assigned, Awaiting response) |
| Black | Mission in progress (On emergency, Returning, Accepted, In progress) |
| Red (red pill) | Needs attention (Pending report, Unreachable, Declined, Timed out) |
| Grey | Inactive (Out of service, Cancelled) |

## Components to reuse

| Component | Import | Notes |
| --------- | ------ | ----- |
| `StatusBadge` | `@/components/status-badge` | `<StatusBadge status="ON_EMERGENCY" />`. Accepts any report, assignment, ambulance or reachability status. Change colors here only. |
| `PageHeader` | `@/components/page-header` | Title, description and optional action buttons at the top of each dashboard. |
| `Button` / `buttonVariants` | `@/components/ui/button` | Variants: `default`, `emergency`, `emergency-soft`, `outline`, `secondary`, `ghost`, `destructive`, `link`. Sizes: `sm`, `default`, `lg`, `xl`. |
| `Card` | `@/components/ui/card` | `Card`, `CardHeader`, `CardTitle`, `CardDescription`, `CardContent`. |
| `Badge` | `@/components/ui/badge` | Small neutral labels (use `StatusBadge` for statuses). |
| Icons | `lucide-react` | e.g. `Ambulance`, `Siren`, `Building2`, `Radio`. |

To style a link as a button:

```tsx
import Link from "next/link";
import { buttonVariants } from "@/components/ui/button";

<Link href="/dispatcher" className={buttonVariants({ size: "lg" })}>Open dashboard</Link>
```

Add more shadcn components when needed (run in `frontend`):

```bash
npx shadcn@latest add table dialog select input
```

## Layout

- The header and footer come from `src/app/layout.tsx`. Pages render only their own content.
- Wrap page content in `<div className="mx-auto max-w-6xl px-4 py-10 sm:px-6">`.
- Start dashboards with `<PageHeader title="..." description="..." />`.
- Use `Card` for panels, `gap-6` between cards, and `rounded-lg border` for list rows.
- Check every page at phone width (about 390px).

## Next.js rule for this project

`cacheComponents` is on. Do not wrap server-side `fetch` in `try/catch`. Either fetch in a client component (as `system-status.tsx` does) or put the server component inside `<Suspense>`.
