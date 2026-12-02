// Keeps a reload from piling up on itself.
//
// The dashboards reload data on live events, on a fallback poll and after the
// user's own actions. Without coordination those overlap: a slow request is
// still running when the next one starts, and the page looks like it is
// "always refreshing". A refresher runs at most one load at a time, folds any
// requests made meanwhile into ONE follow-up run, and can debounce bursts of
// live events into a single reload.

export type Refresher = {
  /** Run now (or once more right after the running load finishes). */
  now: () => Promise<void>;
  /** Run after a short pause; repeated calls within the pause collapse into one. */
  soon: () => void;
  /** Drop any scheduled run (call on unmount). */
  cancel: () => void;
};

export function createRefresher(task: () => Promise<void>, debounceMs = 250): Refresher {
  let running: Promise<void> | null = null;
  let again = false;
  let timer: ReturnType<typeof setTimeout> | null = null;
  let cancelled = false;

  const now = (): Promise<void> => {
    if (cancelled) return Promise.resolve();
    if (running) {
      again = true;
      return running;
    }
    running = (async () => {
      try {
        do {
          again = false;
          try {
            await task();
          } catch {
            // The task reports its own errors; a failed load must not stop later ones.
          }
        } while (again && !cancelled);
      } finally {
        running = null;
      }
    })();
    return running;
  };

  return {
    now,
    soon: () => {
      if (cancelled) return;
      if (timer !== null) clearTimeout(timer);
      timer = setTimeout(() => {
        timer = null;
        void now();
      }, debounceMs);
    },
    cancel: () => {
      cancelled = true;
      if (timer !== null) clearTimeout(timer);
      timer = null;
    },
  };
}

/** True while the browser tab is visible (polls pause in background tabs). */
export function pageVisible(): boolean {
  return typeof document === "undefined" || document.visibilityState === "visible";
}
