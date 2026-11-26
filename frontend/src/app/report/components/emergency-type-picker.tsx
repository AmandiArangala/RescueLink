"use client";

import type { KeyboardEvent } from "react";
import { Check } from "lucide-react";
import { cn } from "@/lib/utils";
import type { EmergencyTypeOption } from "../constants";
import { EMERGENCY_TYPE_OPTIONS } from "../constants";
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
  const handleKeyDown = (e: KeyboardEvent<HTMLButtonElement>, currentIndex: number) => {
    if (disabled) return;

    let targetIndex = -1;
    if (e.key === "ArrowRight" || e.key === "ArrowDown") {
      targetIndex = (currentIndex + 1) % EMERGENCY_TYPE_OPTIONS.length;
    } else if (e.key === "ArrowLeft" || e.key === "ArrowUp") {
      targetIndex = (currentIndex - 1 + EMERGENCY_TYPE_OPTIONS.length) % EMERGENCY_TYPE_OPTIONS.length;
    }

    if (targetIndex !== -1) {
      e.preventDefault();
      const targetOption = EMERGENCY_TYPE_OPTIONS[targetIndex];
      if (targetOption) {
        onChange(targetOption.type);
      }
    }
  };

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
        {EMERGENCY_TYPE_OPTIONS.map((option: EmergencyTypeOption, index: number) => {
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
              onKeyDown={(e) => handleKeyDown(e, index)}
              className={cn(
                "group relative flex w-full min-w-0 flex-col items-start gap-2.5 rounded-xl border p-3 sm:p-3.5 text-left transition-all duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-foreground focus-visible:ring-offset-2 active:scale-[0.98]",
                isSelected
                  ? "border-foreground bg-primary/5 ring-1 ring-foreground shadow-sm"
                  : cn(
                      "border-border bg-card hover:border-foreground/30 hover:bg-secondary/50",
                      error && !value && "border-destructive/40"
                    ),
                disabled && "cursor-not-allowed opacity-50 active:scale-100"
              )}
            >
              <div className="flex w-full items-center justify-between">
                <div
                  className={cn(
                    "flex size-9 items-center justify-center rounded-lg transition-colors duration-150",
                    isSelected
                      ? "bg-primary text-primary-foreground"
                      : "bg-secondary text-foreground group-hover:bg-muted"
                  )}
                >
                  <Icon className="size-5 shrink-0" aria-hidden="true" />
                </div>

                {isSelected ? (
                  <span className="inline-flex items-center gap-1 rounded-full bg-primary/10 px-2 py-0.5 text-[10px] font-semibold text-foreground">
                    <Check className="size-3 text-emergency" aria-hidden="true" />
                    Selected
                  </span>
                ) : (
                  <span
                    className="size-2 rounded-full border border-border group-hover:border-foreground/40"
                    aria-hidden="true"
                  />
                )}
              </div>

              <div>
                <p className="text-sm font-medium leading-tight text-foreground">
                  {option.label}
                </p>
                <p className="mt-1 line-clamp-2 text-xs leading-snug text-muted-foreground">
                  {option.description}
                </p>
              </div>
            </button>
          );
        })}
      </div>

      {error && (
        <p className="text-xs font-medium text-emergency" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}
