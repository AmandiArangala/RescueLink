// Lets `node --test` run the TypeScript tests that import app code through the
// "@/..." path alias (tsconfig "paths"), which Node does not know about.
// Loaded with: node --import ./scripts/test-alias.mjs --test ...
import { registerHooks } from "node:module";
import path from "node:path";
import { pathToFileURL } from "node:url";

const SRC = pathToFileURL(path.resolve("src") + path.sep).href;
const EXTENSIONS = ["", ".ts", ".tsx", "/index.ts"];

registerHooks({
  resolve(specifier, context, nextResolve) {
    if (specifier.startsWith("@/")) {
      const base = new URL(specifier.slice(2), SRC).href;
      for (const extension of EXTENSIONS) {
        try {
          return nextResolve(base + extension, context);
        } catch {
          // try the next extension
        }
      }
    }
    return nextResolve(specifier, context);
  },
});
