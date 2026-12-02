import { fetchStreamToken } from "@/lib/api";
import { readSession } from "@/lib/session";

// Member 5 - client side of the live SSE stream (api-contract section 6).
//
// Every component on a page that listens to the same stream shares ONE
// EventSource. Browsers allow only ~6 HTTP/1.1 connections per server, so a
// connection per component (dashboard, fleet panel, notifications) would soon
// stall other requests.
//
// EventSource cannot send an Authorization header, so each connection is
// opened with a fresh 60-second stream token in the URL (never the login
// token). The token is only checked when the stream opens; an open stream
// stays open after it expires. When the connection drops we close it and
// reconnect ourselves with a new token, backing off 1 s, 2 s, 4 s ... 10 s.

const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080/api";

/** Every named SSE event the backend sends. */
export const EVENT_NAMES = [
  "report.created",
  "report.updated",
  "assignment.updated",
  "ambulance.updated",
  "alert",
] as const;

export type LiveEventName = (typeof EVENT_NAMES)[number];

/** connecting: first attempt; live: open; reconnecting: dropped, retrying; offline: not signed in or retries failing. */
export type StreamStatus = "connecting" | "live" | "reconnecting" | "offline";

export type StreamListener = {
  onEvent?: (data: unknown, eventName: LiveEventName | "message") => void;
  /** Runs after the stream comes back, so the page can reload missed changes over REST. */
  onReconnect?: () => void;
  onStatus?: (status: StreamStatus) => void;
};

type SharedStream = {
  path: string;
  source: EventSource | null;
  listeners: Set<StreamListener>;
  status: StreamStatus;
  hasOpened: boolean;
  failures: number;
  retryTimer: ReturnType<typeof setTimeout> | null;
  /** Bumped on every connect attempt so a slow token fetch cannot open a stale stream. */
  attempt: number;
};

const MAX_BACKOFF_MS = 10_000;
/** After this many failed attempts in a row, show "offline" instead of "reconnecting". */
const OFFLINE_AFTER_FAILURES = 3;

const streams = new Map<string, SharedStream>();

function streamUrl(path: string, token: string): string {
  const separator = path.includes("?") ? "&" : "?";
  return `${API_URL}${path}${separator}access_token=${encodeURIComponent(token)}`;
}

function setStatus(stream: SharedStream, status: StreamStatus) {
  if (stream.status === status) return;
  stream.status = status;
  stream.listeners.forEach((listener) => listener.onStatus?.(status));
}

const alive = (stream: SharedStream) =>
  streams.get(stream.path) === stream && stream.listeners.size > 0;

function openStream(path: string): SharedStream {
  const stream: SharedStream = {
    path,
    source: null,
    listeners: new Set(),
    status: "connecting",
    hasOpened: false,
    failures: 0,
    retryTimer: null,
    attempt: 0,
  };
  streams.set(path, stream);
  void connect(stream);
  return stream;
}

/** Try again after a growing delay, while anyone is still listening. */
function retryLater(stream: SharedStream) {
  if (stream.retryTimer !== null) return;
  stream.failures += 1;
  setStatus(stream, stream.failures >= OFFLINE_AFTER_FAILURES ? "offline" : "reconnecting");
  const delay = Math.min(MAX_BACKOFF_MS, 1000 * 2 ** (stream.failures - 1));
  stream.retryTimer = setTimeout(() => {
    stream.retryTimer = null;
    if (alive(stream)) void connect(stream);
  }, delay);
}

/** (Re)open the EventSource with a fresh stream token. */
async function connect(stream: SharedStream) {
  const attempt = ++stream.attempt;
  stream.source?.close();
  stream.source = null;

  // Staff streams need a login; without one the server would only answer 401.
  if (!readSession()) {
    setStatus(stream, "offline");
    stream.failures = OFFLINE_AFTER_FAILURES;
    retryLater(stream);
    return;
  }

  let token: string | null;
  try {
    token = await fetchStreamToken();
  } catch {
    token = null;
  }
  if (!alive(stream) || attempt !== stream.attempt) return;
  if (!token) {
    retryLater(stream);
    return;
  }

  const source = new EventSource(streamUrl(stream.path, token));
  stream.source = source;

  const dispatch = (eventName: LiveEventName | "message") => (event: MessageEvent<string>) => {
    if (!event.data) return;
    let data: unknown;
    try {
      data = JSON.parse(event.data);
    } catch {
      return;
    }
    stream.listeners.forEach((listener) => listener.onEvent?.(data, eventName));
  };

  source.onopen = () => {
    const reconnected = stream.hasOpened;
    stream.hasOpened = true;
    stream.failures = 0;
    setStatus(stream, "live");
    if (reconnected) stream.listeners.forEach((listener) => listener.onReconnect?.());
  };
  source.onerror = () => {
    // Don't let the browser retry with the old (soon expired) token: close it
    // and reconnect with a new one.
    if (stream.source !== source) return;
    source.close();
    stream.source = null;
    retryLater(stream);
  };
  source.onmessage = dispatch("message");
  EVENT_NAMES.forEach((name) => source.addEventListener(name, dispatch(name) as EventListener));
}

/**
 * Listen to a stream such as "/events?role=DISPATCHER". Returns a function
 * that stops listening; the connection closes when its last listener leaves.
 */
export function subscribeStream(path: string, listener: StreamListener): () => void {
  const stream = streams.get(path) ?? openStream(path);
  stream.listeners.add(listener);
  listener.onStatus?.(stream.status);

  return () => {
    stream.listeners.delete(listener);
    if (stream.listeners.size === 0) {
      if (stream.retryTimer !== null) clearTimeout(stream.retryTimer);
      stream.attempt += 1; // cancels a connect still waiting for its token
      stream.source?.close();
      streams.delete(path);
    }
  };
}

/** Simple form: call onMessage for every event, and onReconnect after a reconnect. */
export function subscribe<T>(
  path: string,
  onMessage: (data: T) => void,
  onReconnect?: () => void,
): () => void {
  return subscribeStream(path, {
    onEvent: (data) => onMessage(data as T),
    onReconnect,
  });
}
