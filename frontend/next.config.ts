import type { NextConfig } from "next";

// Demo-account shortcuts on the sign-in pages: on for `next dev`, off for
// production builds, unless NEXT_PUBLIC_SHOW_DEMO_ACCOUNTS=true|false says
// otherwise. Resolved here so the flag is a build-time constant and production
// bundles drop the demo passwords entirely.
const showDemoAccounts = process.env.NEXT_PUBLIC_SHOW_DEMO_ACCOUNTS
  ? process.env.NEXT_PUBLIC_SHOW_DEMO_ACCOUNTS === "true"
  : process.env.NODE_ENV !== "production";

const nextConfig: NextConfig = {
  env: {
    RESCUELINK_SHOW_DEMO_ACCOUNTS: showDemoAccounts ? "true" : "false",
  },
  cacheComponents: true,
  partialPrefetching: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
