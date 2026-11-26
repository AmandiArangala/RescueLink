"use client";

import { Siren, Loader2 } from "lucide-react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

interface SubmitButtonProps {
  isSubmitting?: boolean;
  disabled?: boolean;
  label?: string;
  loadingLabel?: string;
  className?: string;
}

export function SubmitButton({
  isSubmitting = false,
  disabled = false,
  label = "Submit Emergency Report",
  loadingLabel = "Transmitting Emergency Report...",
  className,
}: SubmitButtonProps) {
  return (
    <div className="space-y-2 pt-2">
      <Button
        type="submit"
        variant="emergency"
        size="xl"
        disabled={disabled || isSubmitting}
        aria-busy={isSubmitting}
        className={cn(
          "w-full sm:w-full font-medium transition-transform duration-100 active:scale-[0.99]",
          className
        )}
      >
        {isSubmitting ? (
          <>
            <Loader2 className="size-5 animate-spin" aria-hidden="true" />
            <span>{loadingLabel}</span>
          </>
        ) : (
          <>
            <Siren className="size-5" aria-hidden="true" />
            <span>{label}</span>
          </>
        )}
      </Button>

      {isSubmitting ? (
        <div className="flex items-center justify-center gap-1.5 text-xs text-emergency animate-pulse">
          <span className="size-1.5 rounded-full bg-emergency" aria-hidden="true" />
          Transmitting to emergency dispatch desk... please do not close this window
        </div>
      ) : (
        <p className="text-center text-xs text-muted-foreground">
          Submitting alerts on-duty hospital dispatchers to reserve and assign an available ambulance.
        </p>
      )}
    </div>
  );
}
