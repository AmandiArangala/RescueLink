import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { formatCountdown, humanize, reportReference, secondsUntil, timeAgo } from "../format.ts";
import { extractToken } from "../my-reports.ts";
import { createRefresher } from "../refresher.ts";

describe("format helpers", () => {
  it("formats countdowns as m:ss", () => {
    assert.equal(formatCountdown(120), "2:00");
    assert.equal(formatCountdown(105), "1:45");
    assert.equal(formatCountdown(9), "0:09");
    assert.equal(formatCountdown(-3), "0:00");
  });

  it("humanizes enum values and builds report references", () => {
    assert.equal(humanize("OUT_OF_SERVICE"), "Out of service");
    assert.equal(humanize(undefined), "");
    assert.equal(reportReference(7), "RPT-0007");
  });

  it("describes relative times and remaining seconds", () => {
    const now = Date.parse("2026-12-03T10:00:00Z");
    assert.equal(timeAgo("2026-12-03T09:59:58Z", now), "just now");
    assert.equal(timeAgo("2026-12-03T09:59:15Z", now), "45s ago");
    assert.equal(timeAgo("2026-12-03T09:57:00Z", now), "3m ago");
    assert.equal(timeAgo(null, now), "never");
    assert.equal(secondsUntil("2026-12-03T10:01:30Z", now), 90);
    assert.equal(secondsUntil("2026-12-03T09:00:00Z", now), 0);
    assert.equal(secondsUntil(undefined, now), null);
  });
});

describe("extractToken", () => {
  it("reads the token from a full tracking link or a bare token", () => {
    assert.equal(
      extractToken("http://localhost:3000/report/track?token=6d299f1a049a4e058e8fd638221dbae5"),
      "6d299f1a049a4e058e8fd638221dbae5",
    );
    assert.equal(extractToken("  6d299f1a049a4e058e8fd638221dbae5 "), "6d299f1a049a4e058e8fd638221dbae5");
  });

  it("rejects input that is not a tracking link", () => {
    assert.equal(extractToken(""), null);
    assert.equal(extractToken("hello world"), null);
    assert.equal(extractToken("https://example.com/no-token"), null);
  });
});

describe("createRefresher", () => {
  it("never overlaps loads and folds extra requests into one follow-up run", async () => {
    let running = 0;
    let maxRunning = 0;
    let runs = 0;
    const refresher = createRefresher(async () => {
      running += 1;
      maxRunning = Math.max(maxRunning, running);
      runs += 1;
      await new Promise((resolve) => setTimeout(resolve, 20));
      running -= 1;
    });

    // Five requests while the first load is still running.
    await Promise.all([1, 2, 3, 4, 5].map(() => refresher.now()));

    assert.equal(maxRunning, 1, "loads must not overlap");
    assert.equal(runs, 2, "one load plus one follow-up for everything requested meanwhile");
    refresher.cancel();
  });

  it("debounces bursts of soon() into a single load", async () => {
    let runs = 0;
    const refresher = createRefresher(async () => {
      runs += 1;
    }, 15);
    refresher.soon();
    refresher.soon();
    refresher.soon();
    await new Promise((resolve) => setTimeout(resolve, 60));
    assert.equal(runs, 1);
    refresher.cancel();
  });

  it("keeps working after a failed load", async () => {
    let calls = 0;
    const refresher = createRefresher(async () => {
      calls += 1;
      if (calls === 1) throw new Error("backend down");
    });
    await refresher.now();
    await refresher.now();
    assert.equal(calls, 2);
    refresher.cancel();
  });
});
