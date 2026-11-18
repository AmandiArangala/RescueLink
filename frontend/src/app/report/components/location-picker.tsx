"use client";

import { MapPin } from "lucide-react";
import { cn } from "@/lib/utils";
import { PREDEFINED_LOCATIONS } from "../constants";

interface LocationPickerProps {
  value: string;
  onChange: (location: string) => void;
  error?: string;
  disabled?: boolean;
}

export function LocationPicker({
  value,
  onChange,
  error,
  disabled = false,
}: LocationPickerProps) {
  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between">
        <label className="text-sm font-medium text-foreground">
          2. Incident Location <span className="text-emergency">*</span>
        </label>
        <span className="text-xs text-muted-foreground">Select campus landmark or type below</span>
      </div>

      {/* Predefined Quick-Select Landmark Pills */}
      <div>
        <p className="mb-2 text-xs font-medium text-muted-foreground">
          Common Dispatch Points
        </p>
        <div className="flex flex-wrap gap-2">
          {PREDEFINED_LOCATIONS.map((location: string) => {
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
                <MapPin className={cn("size-3.5 shrink-0", isSelected ? "text-primary-foreground" : "text-muted-foreground")} aria-hidden="true" />
                <span>{location}</span>
              </button>
            );
          })}
        </div>
      </div>

      {error && (
        <p className="text-xs font-medium text-emergency" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}

