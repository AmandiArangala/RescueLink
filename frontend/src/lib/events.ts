import { eventStreamToken } from "@/lib/api";

const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080/api";

/** Every named SSE event the backend sends (api-contract section 6). */
const EVENT_NAMES = [
  "report.created",
  "report.updated",
  "assignment.updated",
  "ambulance.updated",
  "alert",
] as const;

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

export function subscribe<T>(
  path: string,
  onMessage: (data: T) => void,
  onReconnect?: () => void,
): () => void {
  const source = new EventSource(eventStreamUrl(path));
  let hasOpened = false;

  const handleMessage = (event: MessageEvent<string>) => {
    if (!event.data) return;
    onMessage(JSON.parse(event.data) as T);
  };

  source.onopen = () => {
    if (hasOpened) onReconnect?.();
    hasOpened = true;
  };
  source.onmessage = handleMessage;
  EVENT_NAMES.forEach((eventName) => {
    source.addEventListener(eventName, handleMessage as EventListener);
  });

  return () => source.close();
}
