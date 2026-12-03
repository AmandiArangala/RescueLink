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

/** Turn coordinates into a readable address via the free OpenStreetMap
 *  reverse geocoder; fall back to the raw coordinates if it is unreachable. */
async function describeCoords(latitude: number, longitude: number): Promise<string> {
  const coords = `${latitude.toFixed(5)}, ${longitude.toFixed(5)}`;
  try {
    const response = await fetch(
      `https://nominatim.openstreetmap.org/reverse?format=json&lat=${latitude}&lon=${longitude}&zoom=18`,
      { headers: { Accept: "application/json" } },
    );
    if (!response.ok) return coords;
    const data: { display_name?: string } = await response.json();
    return data.display_name ? `${data.display_name} (${coords})` : coords;
  } catch {
    return coords;
  }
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

  const handleClear = () => {
    if (!disabled) onChange("");
  };

  const detectLocation = () => {
    setGeoError(null);
    if (typeof navigator === "undefined" || !navigator.geolocation) {
      setGeoError("Location is not available in this browser. Please type the address.");
      return;
    }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      async (position) => {
        const { latitude, longitude } = position.coords;
        onChange(await describeCoords(latitude, longitude));
        setLocating(false);
      },
      (positionError) => {
        setLocating(false);
        setGeoError(
          positionError.code === positionError.PERMISSION_DENIED
            ? "Location permission was denied. Please type the address instead."
            : "Could not get your location. Please type the address instead.",
        );
      },
      { enableHighAccuracy: true, timeout: 10_000, maximumAge: 0 },
    );
  };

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

      {/* Predefined Quick-Select Landmark Pills */}
      <div>
        <p className="mb-2 text-xs font-medium text-muted-foreground">Common Dispatch Points</p>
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
                  className={cn("size-3.5 shrink-0", isSelected ? "text-primary-foreground" : "text-muted-foreground")}
                  aria-hidden="true"
                />
                <span>{location}</span>
              </button>
            );
          })}
        </div>
      </div>

      {/* Text input */}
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

      {/* OpenStreetMap click-to-pin map */}
      {!disabled && (
        <MapPickerInner
          onLocationSelect={(address) => onChange(address)}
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
