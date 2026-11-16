"use client";

import { useEffect, useState } from "react";
import { checkBackend } from "@/lib/api";

const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080/api";

/**
 * Setup check, runs in the browser:
 * - REST: GET /api/health (backend + database)
 * - SSE:  GET /api/events/test (one test event)
 */
export function SetupStatus() {
  const [backend, setBackend] = useState("Checking...");
  const [database, setDatabase] = useState("Checking...");
  const [sse, setSse] = useState("Connecting...");

  useEffect(() => {
    checkBackend()
      .then((result) => {
        setBackend(result.status);
        setDatabase(result.database);
      })
      .catch(() => {
        setBackend("Backend unavailable");
        setDatabase("Unknown");
      });

    const source = new EventSource(`${API_URL}/events/test`);
    source.addEventListener("test", (e) => {
      const data = JSON.parse((e as MessageEvent).data);
      setSse(`${data.message} at ${data.timestamp}`);
      source.close();
    });
    source.onerror = () => {
      setSse((prev) => (prev === "Connecting..." ? "SSE unavailable" : prev));
      source.close();
    };
    return () => source.close();
  }, []);

  return (
    <>
      <p className="mt-4">Backend status: {backend}</p>
      <p>Database status: {database}</p>
      <p>SSE status: {sse}</p>
    </>
  );
}
