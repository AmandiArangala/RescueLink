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
  const source = new EventSource(`${API_URL}${path}`);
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
