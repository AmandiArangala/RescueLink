"use client";

import { cn } from "@/lib/utils";
import { EMERGENCY_TYPE_OPTIONS, type EmergencyTypeOption } from "../constants";
import type { EmergencyType } from "@/types";

interface EmergencyTypePickerProps {
  value: EmergencyType | "";
  onChange: (type: EmergencyType) => void;
  error?: string;
  disabled?: boolean;
}

export function EmergencyTypePicker({
  value,
  onChange,
  error,
  disabled = false,
}: EmergencyTypePickerProps) {
  return (
    <div className="space-y-2">
      <div className="flex items-center justify-between">
        <label className="text-sm font-medium text-foreground">
          1. Emergency Nature <span className="text-emergency">*</span>
        </label>
        <span className="text-xs text-muted-foreground">Select closest symptom</span>
      </div>

      <div
        role="radiogroup"
        aria-label="Emergency nature selection"
        className="grid grid-cols-1 gap-3 sm:grid-cols-2 md:grid-cols-3"
      >
        {EMERGENCY_TYPE_OPTIONS.map((option: EmergencyTypeOption) => {
          const Icon = option.icon;
          const isSelected = value === option.type;

          return (
            <button
              key={option.type}
              type="button"
              role="radio"
              aria-checked={isSelected}
              disabled={disabled}
              onClick={() => onChange(option.type)}
              className={cn(
                "group relative flex flex-col items-start gap-2 rounded-xl border p-3.5 text-left transition-all duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2",
                isSelected
                  ? "border-foreground bg-primary/5 ring-1 ring-foreground shadow-sm"
                  : "border-border bg-card hover:border-foreground/40 hover:bg-muted/40",
                disabled && "cursor-not-allowed opacity-50"
              )}
            >
              <div className="flex w-full items-center justify-between">
                <div
                  className={cn(
                    "flex size-9 items-center justify-center rounded-lg transition-colors",
                    isSelected
                      ? "bg-primary text-primary-foreground"
                      : "bg-secondary text-foreground group-hover:bg-muted"
                  )}
                >
                  <Icon className="size-5 shrink-0" aria-hidden />
                </div>
                {isSelected && (
                  <span
                    className="size-2 rounded-full bg-emergency"
                    aria-hidden
                  />
                )}
              </div>

              <div>
                <p className="text-sm font-medium text-foreground leading-tight">
                  {option.label}
                </p>
                <p className="mt-1 line-clamp-2 text-xs text-muted-foreground leading-snug">
                  {option.description}
                </p>
              </div>
            </button>
          );
        })}
      </div>

      {error && (
        <p className="text-xs font-medium text-emergency animate-in fade-in-50" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}

