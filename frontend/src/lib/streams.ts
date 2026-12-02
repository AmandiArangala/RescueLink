// Member 5 - the live SSE stream paths each console listens to. Every
// component on a page that uses the same path shares one EventSource.

export const DISPATCHER_STREAM = "/events?role=DISPATCHER";

export function operatorStream(ambulanceId: string): string {
  return `/events?role=OPERATOR&ambulanceId=${encodeURIComponent(ambulanceId)}`;
}
