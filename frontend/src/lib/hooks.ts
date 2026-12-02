"use client";

import { useEffect, useState } from "react";
import { subscribeStream, type StreamStatus } from "@/lib/events";

/**
 * The current time, updated every `intervalMs` (for countdowns and "3s ago" labels).
 *
 * Reads the clock only in the browser, after mount: with Cache Components the
 * page is prerendered, and reading Date.now() during render is not allowed.
 * Until then it returns 0; callers render time-based text only once their
 * data has loaded, which also happens after mount.
 */
export function useNow(intervalMs = 1000): number {
  const [now, setNow] = useState(0);
  useEffect(() => {
    const tick = () => setNow(Date.now());
    const first = window.requestAnimationFrame(tick);
    const id = window.setInterval(tick, intervalMs);
    return () => {
      window.cancelAnimationFrame(first);
      window.clearInterval(id);
    };
  }, [intervalMs]);
  return now;
}

/** Connection state of a live SSE stream (shares the page's single EventSource). */
export function useStreamStatus(path: string | null): StreamStatus {
  const [status, setStatus] = useState<StreamStatus>("connecting");
  useEffect(() => {
    if (!path) return;
    return subscribeStream(path, { onStatus: setStatus });
  }, [path]);
  return status;
}
