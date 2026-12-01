import type { ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { formatDate } from "./SubmissionTable";

/** Discreet note shown when a saved draft was restored into the form, with a way to discard it. */
export function DraftNotice({ savedAt, onDiscard, disabled, children }: {
  savedAt: string; onDiscard(): void; disabled?: boolean; children?: ReactNode;
}) {
  return (
    <div role="status" className="flex flex-wrap items-center justify-between gap-2 border border-border bg-muted/40 px-3 py-2 text-xs text-muted-foreground">
      <div className="space-y-1">
        <p>Rascunho restaurado (salvo em {formatDate(savedAt)}). As alterações continuam sendo salvas neste navegador.</p>
        {children}
      </div>
      <Button type="button" variant="ghost" size="sm" className="h-7 px-2 text-xs" disabled={disabled} onClick={onDiscard}>
        Descartar rascunho
      </Button>
    </div>
  );
}
