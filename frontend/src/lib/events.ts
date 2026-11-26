import { eventStreamToken } from "@/lib/api";

// Member 5 - client side of the live SSE stream (api-contract section 6).
//
// Every component on a page that listens to the same stream shares ONE
// EventSource. Browsers allow only ~6 HTTP/1.1 connections per server, so a
// connection per component (dashboard, fleet panel, notifications) would soon
// stall other requests.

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

/** connecting: first attempt; live: open; reconnecting: dropped, browser retrying; offline: gave up. */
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
  retryTimer: ReturnType<typeof setTimeout> | null;
};

/** After the server refuses a stream (the browser stops retrying), try again this often. */
const REOPEN_AFTER_MS = 10_000;

const streams = new Map<string, SharedStream>();

/**
 * Full URL for an SSE stream, signed with the login token. EventSource cannot
 * send an Authorization header, so the token goes in the URL (the backend
 * accepts ?access_token= for this stream only).
 */
export function eventStreamUrl(path: string): string {
  const token = eventStreamToken();
  if (!token) return `${API_URL}${path}`;
  const separator = path.includes("?") ? "&" : "?";
  return `${API_URL}${path}${separator}access_token=${encodeURIComponent(token)}`;
}

function setStatus(stream: SharedStream, status: StreamStatus) {
  if (stream.status === status) return;
  stream.status = status;
  stream.listeners.forEach((listener) => listener.onStatus?.(status));
}

function openStream(path: string): SharedStream {
  const stream: SharedStream = {
    path,
    source: null,
    listeners: new Set(),
    status: "connecting",
    hasOpened: false,
    retryTimer: null,
  };
  connect(stream);
  streams.set(path, stream);
  return stream;
}

/** Try connect() again later, while anyone is still listening. */
function retryLater(stream: SharedStream) {
  if (stream.retryTimer !== null) return;
  stream.retryTimer = setTimeout(() => {
    stream.retryTimer = null;
    if (streams.get(stream.path) === stream && stream.listeners.size > 0) connect(stream);
  }, REOPEN_AFTER_MS);
}

/** (Re)create the EventSource, with the current login token. */
function connect(stream: SharedStream) {
  // Staff streams need a login; without a token the server would only answer 401.
  if (!eventStreamToken()) {
    stream.source = null;
    setStatus(stream, "offline");
    retryLater(stream);
    return;
  }
  const source = new EventSource(eventStreamUrl(stream.path));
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
    setStatus(stream, "live");
    if (reconnected) stream.listeners.forEach((listener) => listener.onReconnect?.());
  };
  source.onerror = () => {
    if (source.readyState !== EventSource.CLOSED) {
      setStatus(stream, "reconnecting"); // the browser retries by itself
      return;
    }
    // The server refused the stream (e.g. login expired or backend restarted):
    // the browser gives up, so try again later with a fresh token.
    setStatus(stream, "offline");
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
