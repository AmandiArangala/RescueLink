import { eventStreamToken } from "@/lib/api";

const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080/api";

const OPERATOR_EVENT_NAMES = [
  "assignment.updated",
  "ambulance.updated",
  "alert",
] as const;

export function subscribe<T>(
  path: string,
  onMessage: (data: T) => void,
  onReconnect?: () => void,
): () => void {
  // EventSource cannot send an Authorization header, so the login token goes
  // in the URL (the backend accepts ?access_token= for this stream only).
  const token = eventStreamToken();
  const separator = path.includes("?") ? "&" : "?";
  const url = token
    ? `${API_URL}${path}${separator}access_token=${encodeURIComponent(token)}`
    : `${API_URL}${path}`;
  const source = new EventSource(url);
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
  OPERATOR_EVENT_NAMES.forEach((eventName) => {
    source.addEventListener(eventName, handleMessage as EventListener);
  });

  return () => source.close();
}
