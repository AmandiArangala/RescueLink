"use client";

import { cn } from "@/lib/utils";

interface DescriptionInputProps {
  value: string;
  onChange: (description: string) => void;
  error?: string;
  disabled?: boolean;
  maxLength?: number;
}

export function DescriptionInput({
  value,
  onChange,
  error,
  disabled = false,
  maxLength = 500,
}: DescriptionInputProps) {
  const currentLength = value.length;
  const isNearLimit = currentLength >= maxLength - 50;

  return (
    <div className="space-y-2">
      <div className="flex items-center justify-between">
        <label htmlFor="incident-description-input" className="text-sm font-medium text-foreground">
          4. Incident Description{" "}
          <span className="text-xs font-normal text-muted-foreground">(Optional)</span>
        </label>
        <span
          className={cn(
            "text-xs font-mono transition-colors",
            isNearLimit ? "text-emergency font-semibold" : "text-muted-foreground"
          )}
          aria-live="polite"
        >
          {currentLength}/{maxLength}
        </span>
      </div>

      <textarea
        id="incident-description-input"
        rows={3}
        maxLength={maxLength}
        value={value}
        disabled={disabled}
        onChange={(e) => onChange(e.target.value)}
        placeholder="Provide additional details: patient conscious state, number of injured, visible hazards (fire/fuel leak), specific gate access, etc."
        aria-label="Incident description"
        aria-invalid={Boolean(error)}
        className={cn(
          "w-full resize-y min-h-[96px] rounded-xl border bg-background p-3.5 text-sm text-foreground transition-all duration-150 placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-foreground focus-visible:ring-offset-2",
          error
            ? "border-destructive/60 focus-visible:ring-destructive/60"
            : "border-border hover:border-foreground/30",
          disabled && "cursor-not-allowed bg-muted/40 opacity-60"
        )}
      />

      {error ? (
        <p className="text-xs font-medium text-emergency" role="alert">
          {error}
        </p>
      ) : (
        <p className="text-xs text-muted-foreground">
          Brief facts help the paramedic team prepare equipment before arrival.
        </p>
      )}
    </div>
  );
}

