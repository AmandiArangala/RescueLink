"use client";

import { useEffect, useState } from "react";
import { cn } from "@/lib/utils";
import { checkBackend } from "@/lib/api";

const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080/api";

type State = "checking" | "up" | "down";

/**
 * Small live indicator: API (GET /api/health), database, and live updates (SSE test).
 * Runs in the browser so it also proves CORS works.
 */
export function SystemStatus() {
  const [api, setApi] = useState<State>("checking");
  const [db, setDb] = useState<State>("checking");
  const [live, setLive] = useState<State>("checking");

  useEffect(() => {
    checkBackend()
      .then((r) => {
        setApi(r.status === "UP" ? "up" : "down");
        setDb(r.database === "UP" ? "up" : "down");
      })
      .catch(() => {
        setApi("down");
        setDb("down");
      });

    const source = new EventSource(`${API_URL}/events/test`);
    source.addEventListener("test", () => {
      setLive("up");
      source.close();
    });
    source.onerror = () => {
      setLive((prev) => (prev === "checking" ? "down" : prev));
      source.close();
    };
    return () => source.close();
  }, []);

  return (
    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground" aria-live="polite">
      <span className="font-medium text-foreground">System</span>
      <Indicator label="API" state={api} />
      <Indicator label="Database" state={db} />
      <Indicator label="Live updates" state={live} />
    </div>
  );
}

function Indicator({ label, state }: { label: string; state: State }) {
  return (
    <span className="inline-flex items-center gap-1.5" title={`${label}: ${state}`}>
      <span
        className={cn(
          "size-2 rounded-full",
          state === "up" && "bg-status-available",
          state === "down" && "bg-status-critical",
          state === "checking" && "animate-pulse bg-status-offline",
        )}
        aria-hidden
      />
      {label}
      <span className="sr-only">{state}</span>
    </span>
  );
}
