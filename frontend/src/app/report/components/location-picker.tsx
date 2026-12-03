"use client";

import dynamic from "next/dynamic";
import { useState } from "react";
import { LocateFixed, MapPin, X } from "lucide-react";
import { cn } from "@/lib/utils";
import { PREDEFINED_LOCATIONS } from "../constants";

// Leaflet requires the browser — load it only on the client
const MapPickerInner = dynamic(() => import("./map-picker-inner"), { ssr: false });

interface LocationPickerProps {
  value: string;
  onChange: (location: string) => void;
  predefinedLocations?: readonly string[];
  error?: string;
  disabled?: boolean;
}

/** A fix better than this is pinpoint (GPS); worse than COARSE_M is an estimate. */
const GOOD_ENOUGH_M = 50;
/** Laptops without GPS locate by Wi-Fi or IP address: often kilometres off. */
const COARSE_M = 500;
/** Keep refining the fix for at most this long, then use the best one seen. */
const WATCH_MS = 8_000;

type Fix = { latitude: number; longitude: number; accuracy: number };

function formatAccuracy(metres: number): string {
  return metres < 1000 ? `${Math.round(metres)} m` : `${(metres / 1000).toFixed(1)} km`;
}

/**
 * Turn a fix into readable text via the free OpenStreetMap reverse geocoder;
 * fall back to the raw coordinates if it is unreachable. A coarse fix is
 * described only down to the area (zoom 14) so it never names a building the
 * reporter is not in, and the accuracy is kept in the text for the dispatcher.
 */
async function describeFix({ latitude, longitude, accuracy }: Fix): Promise<string> {
  const coords = `${latitude.toFixed(5)}, ${longitude.toFixed(5)} ±${formatAccuracy(accuracy)}`;
  const zoom = accuracy > COARSE_M ? 14 : 18;
  try {
    const response = await fetch(
      `https://nominatim.openstreetmap.org/reverse?format=json&lat=${latitude}&lon=${longitude}&zoom=${zoom}&accept-language=en`,
      { headers: { Accept: "application/json" } },
    );
    if (!response.ok) return coords;
    const data: { display_name?: string } = await response.json();
    let place = data.display_name ? `${accuracy > COARSE_M ? "Near " : ""}${data.display_name}` : "";
    // The backend accepts at most 255 characters of location text.
    const room = 255 - coords.length - 3;
    if (place.length > room) place = `${place.slice(0, room - 1).trimEnd()}…`;
    return place ? `${place} (${coords})` : coords;
  } catch {
    return coords;
  }
}

/**
 * Watch the position for up to WATCH_MS and resolve with the most accurate fix
 * (the first one, from Wi-Fi or IP, is often the worst). Stops early once a
 * fix is pinpoint.
 */
function bestFix(): Promise<Fix> {
  return new Promise((resolve, reject) => {
    let best: Fix | null = null;
    let watchId = 0;
    const finish = () => {
      navigator.geolocation.clearWatch(watchId);
      window.clearTimeout(timer);
      if (best) resolve(best);
      else reject(new Error("no-fix"));
    };
    const timer = window.setTimeout(finish, WATCH_MS);
    watchId = navigator.geolocation.watchPosition(
      (position) => {
        const { latitude, longitude, accuracy } = position.coords;
        if (!best || accuracy < best.accuracy) best = { latitude, longitude, accuracy };
        if (accuracy <= GOOD_ENOUGH_M) finish();
      },
      (positionError) => {
        if (positionError.code === positionError.PERMISSION_DENIED || !best) {
          navigator.geolocation.clearWatch(watchId);
          window.clearTimeout(timer);
          reject(positionError);
        }
      },
      { enableHighAccuracy: true, timeout: WATCH_MS, maximumAge: 0 },
    );
  });
}

export function LocationPicker({
  value,
  onChange,
  predefinedLocations,
  error,
  disabled = false,
}: LocationPickerProps) {
  const locations =
    predefinedLocations && predefinedLocations.length > 0
      ? predefinedLocations
      : PREDEFINED_LOCATIONS;

  const [locating, setLocating] = useState(false);
  const [geoError, setGeoError] = useState<string | null>(null);
  const [fix, setFix] = useState<Fix | null>(null);

  const handleClear = () => {
    if (!disabled) {
      onChange("");
      setFix(null);
    }
  };

  const detectLocation = () => {
    setGeoError(null);
    if (typeof navigator === "undefined" || !navigator.geolocation) {
      setGeoError("Location is not available in this browser. Please type the address.");
      return;
    }
    setLocating(true);
    setFix(null);
    bestFix()
      .then(async (found) => {
        setFix(found);
        onChange(await describeFix(found));
      })
      .catch((positionError: GeolocationPositionError | Error) => {
        setGeoError(
          "code" in positionError && positionError.code === positionError.PERMISSION_DENIED
            ? "Location permission was denied. Please type the address instead."
            : "Could not get your location. Please type the address instead.",
        );
      })
      .finally(() => setLocating(false));
  };

  const coarse = fix !== null && fix.accuracy > COARSE_M;

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between">
        <label htmlFor="custom-location-input" className="text-sm font-medium text-foreground">
          2. Incident Location <span className="text-emergency">*</span>
        </label>
        <span className="text-xs text-muted-foreground">Pin your location, pick a landmark, or type below</span>
      </div>

      {/* Use the device's real location */}
      <button
        type="button"
        onClick={detectLocation}
        disabled={disabled || locating}
        className={cn(
          "inline-flex items-center gap-2 rounded-xl border border-border bg-secondary/80 px-3.5 py-2 text-xs font-medium text-foreground transition-all duration-150 hover:bg-secondary hover:border-foreground/30 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-foreground focus-visible:ring-offset-2",
          (disabled || locating) && "cursor-not-allowed opacity-60",
        )}
      >
        <LocateFixed className={cn("size-4 shrink-0", locating && "animate-pulse")} aria-hidden="true" />
        {locating ? "Pinning your location…" : "Use my current location"}
      </button>

      {geoError && (
        <p className="text-xs font-medium text-emergency" role="alert">
          {geoError}
        </p>
      )}

      {fix && !geoError && (
        <div
          role="status"
          className={cn(
            "rounded-xl border px-3.5 py-2.5 text-xs",
            coarse
              ? "border-status-pending/50 bg-[color-mix(in_oklch,var(--status-pending)_10%,var(--background))] text-foreground"
              : "border-border bg-secondary/60 text-muted-foreground",
          )}
        >
          {coarse ? (
            <>
              <span className="font-semibold">Approximate location, about {formatAccuracy(fix.accuracy)} off.</span>{" "}
              This device has no GPS, so the browser guessed from Wi-Fi or your internet connection.
              Click the exact spot on the map below, type the building or street, or pick a
              landmark.
            </>
          ) : (
            <>Located to within about {formatAccuracy(fix.accuracy)}.</>
          )}{" "}
          <a
            className="font-medium text-foreground underline underline-offset-2"
            href={`https://www.openstreetmap.org/?mlat=${fix.latitude}&mlon=${fix.longitude}#map=17/${fix.latitude}/${fix.longitude}`}
            target="_blank"
            rel="noreferrer"
          >
            Check the pin on a map
          </a>
        </div>
      )}

      {/* Predefined Quick-Select Landmark Pills */}
      <div>
        <p className="mb-2 text-xs font-medium text-muted-foreground">
          Common Dispatch Points
        </p>
        <div className="flex flex-wrap gap-2">
          {locations.map((location: string) => {
            const isSelected = value === location;

            return (
              <button
                key={location}
                type="button"
                aria-pressed={isSelected}
                disabled={disabled}
                onClick={() => onChange(location)}
                className={cn(
                  "inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-medium transition-all duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-foreground focus-visible:ring-offset-2 active:scale-95",
                  isSelected
                    ? "border-primary bg-primary text-primary-foreground shadow-xs"
                    : "border-border bg-secondary/80 text-foreground hover:bg-secondary hover:border-foreground/30",
                  disabled && "cursor-not-allowed opacity-50 active:scale-100"
                )}
              >
                <MapPin
                  className={cn(
                    "size-3.5 shrink-0",
                    isSelected ? "text-primary-foreground" : "text-muted-foreground"
                  )}
                  aria-hidden="true"
                />
                <span>{location}</span>
              </button>
            );
          })}
        </div>
      </div>

      {/* Custom Location Text Input with Leading Icon & Clear Button */}
      <div className="relative">
        <div className="pointer-events-none absolute inset-y-0 left-0 flex items-center pl-3.5">
          <MapPin className="size-4 text-muted-foreground" aria-hidden="true" />
        </div>

        <input
          id="custom-location-input"
          type="text"
          value={value}
          disabled={disabled}
          onChange={(e) => onChange(e.target.value)}
          placeholder="Or type building, floor, room, or street…"
          aria-label="Incident location"
          aria-invalid={Boolean(error)}
          className={cn(
            "w-full rounded-xl border bg-background py-2.5 pl-10 pr-10 text-sm text-foreground transition-all duration-150 placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-foreground focus-visible:ring-offset-2",
            error
              ? "border-destructive/60 focus-visible:ring-destructive/60"
              : "border-border hover:border-foreground/30",
            disabled && "cursor-not-allowed bg-muted/40 opacity-60"
          )}
        />

        {value && !disabled && (
          <button
            type="button"
            onClick={handleClear}
            aria-label="Clear location input"
            className="absolute inset-y-0 right-0 flex items-center pr-3 text-muted-foreground hover:text-foreground"
          >
            <X className="size-4" aria-hidden="true" />
          </button>
        )}
      </div>

      {/* OpenStreetMap click-to-pin map. "Use my current location" drops its
          pin here, so an approximate fix can be corrected with one click. */}
      {!disabled && (
        <MapPickerInner
          focus={fix ? { lat: fix.latitude, lng: fix.longitude } : undefined}
          onLocationSelect={(address) => {
            // A pin placed by hand is exact: drop the "approximate" warning.
            setFix(null);
            onChange(address);
          }}
        />
      )}

      {error && (
        <p className="text-xs font-medium text-emergency" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}
