"use client";

import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { MAX_CONTESTATIONS, type SubmissionDetail } from "@/entities/submission/submission.types";
import { ApiError } from "@/lib/apiClient";
import { submissionsService } from "../services/submissions.service";
import { formatDate } from "./SubmissionTable";

/**
 * Author side of a contestation: on a rejected submission (while fewer than 3 were used) the author
 * justifies and sends it back to the curation queue; while it waits, shows "Contestada (X/3)".
 */
export function ContestSubmission({ submission: s, userId }: { submission: SubmissionDetail; userId: number }) {
  const queries = useQueryClient();
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  const used = s.contestationCount ?? 0;
  const mutation = useMutation({
    mutationFn: () => submissionsService.contest(s.id, userId, reason.trim()),
    onSuccess: async () => {
      setOpen(false); setReason("");
      await Promise.all([
        queries.invalidateQueries({ queryKey: ["submissions"] }),
        queries.invalidateQueries({ queryKey: ["curation"] }),
      ]);
    },
    onError: (cause) => setError(cause instanceof ApiError ? cause.message : "Não foi possível enviar a contestação. Tente novamente."),
  });

  if (s.contested) {
    return (
      <div role="status" className="space-y-1 border border-amber-300 bg-amber-50 px-4 py-3 text-sm text-amber-950">
        <p className="font-semibold">Contestada ({used}/{MAX_CONTESTATIONS}) · aguardando nova análise da curadoria</p>
        {s.contestedAt && <p className="text-xs">Enviada em {formatDate(s.contestedAt)}</p>}
        {s.contestationReason && <p className="whitespace-pre-wrap break-words">Sua justificativa: {s.contestationReason}</p>}
      </div>
    );
  }
  if (s.status !== "REJECTED") return null;
  if (used >= MAX_CONTESTATIONS) {
    return <p className="text-sm text-muted-foreground">Esta submissão já foi contestada {MAX_CONTESTATIONS} vezes; não é possível contestar de novo.</p>;
  }

  function send() {
    setError(null);
    if (!reason.trim()) { setError("Escreva a justificativa da contestação."); return; }
    if (!mutation.isPending) mutation.mutate();
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle><h3>Discorda da reprovação?</h3></CardTitle>
        <p className="text-sm text-muted-foreground">
          Você pode contestar até {MAX_CONTESTATIONS} vezes{used > 0 ? ` (já usou ${used})` : ""}. A submissão volta para a fila da curadoria com a sua justificativa.
        </p>
      </CardHeader>
      <CardContent className="space-y-3">
        {!open ? (
          <Button type="button" variant="outline" onClick={() => { setOpen(true); setError(null); }}>Contestar decisão</Button>
        ) : (
          <form className="space-y-3" onSubmit={(event) => { event.preventDefault(); send(); }}>
            <div className="space-y-2">
              <Label htmlFor="contestation-reason">Justificativa (obrigatória)</Label>
              <Textarea id="contestation-reason" value={reason} onChange={(event) => setReason(event.target.value)}
                maxLength={2000} rows={4} required disabled={mutation.isPending} aria-invalid={Boolean(error)} />
            </div>
            {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
            <div className="flex flex-wrap gap-3">
              <Button type="submit" disabled={mutation.isPending}>{mutation.isPending ? "Enviando..." : "Enviar contestação"}</Button>
              <Button type="button" variant="ghost" disabled={mutation.isPending} onClick={() => { setOpen(false); setError(null); }}>Cancelar</Button>
            </div>
          </form>
        )}
      </CardContent>
    </Card>
  );
}
