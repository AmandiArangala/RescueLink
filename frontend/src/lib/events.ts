// Real-time event subscriptions (e.g. Server-Sent Events from the backend).
const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080/api";

export function subscribe<T>(path: string, onMessage: (data: T) => void): () => void {
  const source = new EventSource(`${API_URL}${path}`);
  source.onmessage = (e) => onMessage(JSON.parse(e.data) as T);
  return () => source.close();
}
