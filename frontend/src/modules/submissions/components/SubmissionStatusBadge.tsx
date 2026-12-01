import { Badge } from "@/components/ui/badge";
import { MAX_CONTESTATIONS, type SubmissionStatus } from "@/entities/submission/submission.types";
import { cn } from "@/lib/utils";

export const STATUS_LABELS: Record<SubmissionStatus, string> = { PENDING: "Pendente", APPROVED: "Aprovado", REJECTED: "Reprovado" };

/** Solid status tag, same look as the filled buttons: no border, square corners, white text on a solid color. */
export const SOLID_TAG = "rounded-[2px] border-0 px-2 py-0.5 text-center text-xs font-medium text-white";

// amber-700 (not 600): white text on amber-600 is ~3.2:1, below the 4.5:1 needed for small text.
const CLASSES: Record<SubmissionStatus, string> = {
  PENDING: "bg-amber-700",
  APPROVED: "bg-primary text-primary-foreground",
  REJECTED: "bg-red-700",
};

export function SubmissionStatusBadge({ status }: { status: SubmissionStatus }) {
  return <Badge className={cn(SOLID_TAG, CLASSES[status])}>{STATUS_LABELS[status]}</Badge>;
}

/** Back in the queue because the author contested the rejection: "Contestada (X/3)". */
export function ContestedBadge({ count, className }: { count: number; className?: string }) {
  return <Badge className={cn(SOLID_TAG, "bg-sky-700", className)}>Contestada ({count}/{MAX_CONTESTATIONS})</Badge>;
}
