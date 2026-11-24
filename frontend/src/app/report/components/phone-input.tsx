"use client";

import { Phone } from "lucide-react";
import { cn } from "@/lib/utils";

interface PhoneInputProps {
  value: string;
  onChange: (phone: string) => void;
  error?: string;
  disabled?: boolean;
}

export function PhoneInput({
  value,
  onChange,
  error,
  disabled = false,
}: PhoneInputProps) {
  const handleQuickPrefix = () => {
    if (!value && !disabled) {
      onChange("+94 ");
    }
  };

  return (
    <div className="space-y-2">
      <div className="flex items-center justify-between">
        <label htmlFor="reporter-phone-input" className="text-sm font-medium text-foreground">
          3. Callback Phone Number <span className="text-emergency">*</span>
        </label>
        <span className="text-xs text-muted-foreground">Required for dispatcher callback</span>
      </div>

      <div className="relative">
        <div className="pointer-events-none absolute inset-y-0 left-0 flex items-center pl-3.5">
          <Phone className="size-4 text-muted-foreground" aria-hidden="true" />
        </div>

        <input
          id="reporter-phone-input"
          type="tel"
          inputMode="tel"
          autoComplete="tel"
          value={value}
          disabled={disabled}
          onChange={(e) => onChange(e.target.value)}
          placeholder="+94 77 123 4567 or 0771234567"
          aria-label="Callback phone number"
          aria-invalid={Boolean(error)}
          aria-describedby={error ? "phone-error" : "phone-hint"}
          className={cn(
            "w-full rounded-xl border bg-background py-2.5 pl-10 pr-16 text-sm text-foreground transition-all duration-150 placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-foreground focus-visible:ring-offset-2",
            error
              ? "border-destructive/60 focus-visible:ring-destructive/60"
              : "border-border hover:border-foreground/30",
            disabled && "cursor-not-allowed bg-muted/40 opacity-60"
          )}
        />

        {!value && !disabled && (
          <button
            type="button"
            onClick={handleQuickPrefix}
            className="absolute inset-y-0 right-0 my-auto mr-2.5 h-6 rounded-md bg-secondary px-2 text-[11px] font-medium text-muted-foreground hover:bg-muted hover:text-foreground transition-colors"
          >
            +94
          </button>
        )}
      </div>

      {error ? (
        <p id="phone-error" className="text-xs font-medium text-emergency" role="alert">
          {error}
        </p>
      ) : (
        <p id="phone-hint" className="text-xs text-muted-foreground">
          Include country code for foreign or mobile lines (e.g. +94 77 123 4567).
        </p>
      )}
    </div>
  );
}

