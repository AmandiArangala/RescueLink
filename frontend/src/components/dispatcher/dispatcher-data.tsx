"use client";

import {
  createContext,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react";
import {
  getAmbulances,
  getAssignments,
  getInProgressReports,
  getPendingReports,
  type Ambulance,
  type Assignment,
  type PendingReport,
} from "@/lib/dispatch";
import { subscribeStream, type StreamStatus } from "@/lib/events";
import { getSimulatorNetwork, type NetworkOverview } from "@/lib/network";
import { createRefresher, pageVisible, type Refresher } from "@/lib/refresher";
import { DISPATCHER_STREAM } from "@/lib/streams";

// One data layer for every dispatcher page (overview, fleet, network).
//
// - Live first: each SSE event reloads only the data it affects, debounced so
//   a burst of events becomes one request.
// - No pile-ups: a slow request is never started again while still running.
// - Polling is only a safety net: every 10 s while the live stream is down,
//   every 60 s while it is up, and never in a background tab.
// - Background reloads never blank the screen or spin a loader.

type Key = "reports" | "fleet" | "assignments" | "network";

type DispatcherData = {
  pending: PendingReport[];
  incidents: PendingReport[];
  ambulances: Ambulance[];
  assignments: Assignment[];
  network: NetworkOverview | null;
  /** Which datasets have loaded at least once (show skeletons until then). */
  loaded: Record<Key, boolean>;
  /** Latest load error per dataset, cleared by the next successful load. */
  errors: Partial<Record<Key, string>>;
  /** When data last arrived from the backend (epoch ms). */
  updatedAt: number | null;
  streamStatus: StreamStatus;
  reload: Record<Key | "all", () => Promise<void>>;
};

const DispatcherContext = createContext<DispatcherData | null>(null);

const KEYS: Key[] = ["reports", "fleet", "assignments", "network"];
const POLL_WHEN_OFFLINE_MS = 10_000;
const POLL_WHEN_LIVE_MS = 60_000;
const NETWORK_POLL_MS = 30_000;

const message = (error: unknown) =>
  error instanceof Error ? error.message : "Could not reach the RescueLink backend.";

export function DispatcherDataProvider({ children }: { children: ReactNode }) {
  const [pending, setPending] = useState<PendingReport[]>([]);
  const [incidents, setIncidents] = useState<PendingReport[]>([]);
  const [ambulances, setAmbulances] = useState<Ambulance[]>([]);
  const [assignments, setAssignments] = useState<Assignment[]>([]);
  const [network, setNetwork] = useState<NetworkOverview | null>(null);
  const [loaded, setLoaded] = useState<Record<Key, boolean>>({
    reports: false,
    fleet: false,
    assignments: false,
    network: false,
  });
  const [errors, setErrors] = useState<Partial<Record<Key, string>>>({});
  const [updatedAt, setUpdatedAt] = useState<number | null>(null);
  const [streamStatus, setStreamStatus] = useState<StreamStatus>("connecting");

  const refreshers = useRef<Record<Key, Refresher> | null>(null);

  useEffect(() => {
    const track = (key: Key, load: () => Promise<void>) => async () => {
      try {
        await load();
        setLoaded((current) => (current[key] ? current : { ...current, [key]: true }));
        setErrors((current) => {
          if (!(key in current)) return current;
          const next = { ...current };
          delete next[key];
          return next;
        });
        setUpdatedAt(Date.now());
      } catch (error) {
        setErrors((current) => ({ ...current, [key]: message(error) }));
        throw error;
      }
    };

    const r: Record<Key, Refresher> = {
      reports: createRefresher(
        track("reports", async () => {
          const [nextPending, nextIncidents] = await Promise.all([
            getPendingReports(),
            getInProgressReports(),
          ]);
          setPending(nextPending);
          setIncidents(nextIncidents);
        }),
      ),
      fleet: createRefresher(track("fleet", async () => setAmbulances(await getAmbulances()))),
      assignments: createRefresher(
        track("assignments", async () => setAssignments(await getAssignments(true))),
      ),
      network: createRefresher(track("network", async () => setNetwork(await getSimulatorNetwork()))),
    };
    refreshers.current = r;

    let live = false;
    let lastFullLoad = 0;
    const loadAll = () => {
      lastFullLoad = Date.now();
      return Promise.all(KEYS.map((key) => r[key].now())).then(() => undefined);
    };

    // First load once the effect has committed.
    queueMicrotask(() => void loadAll());

    const unsubscribe = subscribeStream(DISPATCHER_STREAM, {
      onEvent: (_data, eventName) => {
        switch (eventName) {
          case "report.created":
          case "report.updated":
            r.reports.soon();
            break;
          case "assignment.updated":
            r.assignments.soon();
            r.reports.soon();
            r.fleet.soon();
            break;
          case "ambulance.updated":
            r.fleet.soon();
            r.network.soon();
            break;
          case "alert":
            // Unreachable units, timeouts and delivery failures change these.
            r.fleet.soon();
            r.assignments.soon();
            break;
          default:
            break;
        }
      },
      // Catch up on anything missed while the stream was down.
      onReconnect: () => void loadAll(),
      onStatus: (status) => {
        live = status === "live";
        setStreamStatus(status);
      },
    });

    const poll = window.setInterval(() => {
      if (!pageVisible()) return;
      const every = live ? POLL_WHEN_LIVE_MS : POLL_WHEN_OFFLINE_MS;
      if (Date.now() - lastFullLoad >= every) void loadAll();
    }, 5_000);

    const networkPoll = window.setInterval(() => {
      if (pageVisible()) void r.network.now();
    }, NETWORK_POLL_MS);

    // Returning to the tab: refresh right away instead of waiting for the poll.
    const onVisible = () => {
      if (pageVisible()) void loadAll();
    };
    document.addEventListener("visibilitychange", onVisible);

    return () => {
      unsubscribe();
      window.clearInterval(poll);
      window.clearInterval(networkPoll);
      document.removeEventListener("visibilitychange", onVisible);
      KEYS.forEach((key) => r[key].cancel());
      refreshers.current = null;
    };
  }, []);

  const reload = useMemo<DispatcherData["reload"]>(() => {
    const run = (key: Key) => () => refreshers.current?.[key].now() ?? Promise.resolve();
    return {
      reports: run("reports"),
      fleet: run("fleet"),
      assignments: run("assignments"),
      network: run("network"),
      all: () =>
        Promise.all(KEYS.map((key) => refreshers.current?.[key].now())).then(() => undefined),
    };
  }, []);

  const value = useMemo<DispatcherData>(
    () => ({
      pending,
      incidents,
      ambulances,
      assignments,
      network,
      loaded,
      errors,
      updatedAt,
      streamStatus,
      reload,
    }),
    [pending, incidents, ambulances, assignments, network, loaded, errors, updatedAt, streamStatus, reload],
  );

  return <DispatcherContext.Provider value={value}>{children}</DispatcherContext.Provider>;
}

export function useDispatcherData(): DispatcherData {
  const value = useContext(DispatcherContext);
  if (!value) throw new Error("useDispatcherData must be used inside DispatcherDataProvider");
  return value;
}
