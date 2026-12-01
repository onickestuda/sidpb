import { MAX_CONTESTATIONS, type SubmissionDetail } from "@/entities/submission/submission.types";
import { curatorCode } from "@/modules/submissions/components/CurationStamp";
import { formatDate } from "@/modules/submissions/components/SubmissionTable";

const ARCHIVE_REASON = { REABERTURA: "reaberta por curador", CONTESTACAO: "contestada pelo autor" } as const;

/** "Contestada (X/3)" with the author's justification, for the curator deciding again. */
export function ContestationNote({ submission: s }: { submission: SubmissionDetail }) {
  const count = s.contestationCount ?? 0;
  if (count === 0 || !s.contestationReason) return null;
  return (
    <div role="note" className="space-y-1 border border-amber-300 bg-amber-50 px-4 py-3 text-sm text-amber-950">
      <p className="font-semibold">
        {s.contested ? "Contestada" : "Última contestação"} ({count}/{MAX_CONTESTATIONS})
        {s.contestedAt && <span className="ml-2 font-normal text-amber-900">{formatDate(s.contestedAt)}</span>}
      </p>
      <p className="whitespace-pre-wrap break-words">{s.contestationReason}</p>
    </div>
  );
}

/** The previous curator decisions (at most the 2 latest), newest first. */
export function CurationHistory({ submission: s }: { submission: SubmissionDetail }) {
  const history = s.history ?? [];
  if (history.length === 0) return null;
  return (
    <section aria-labelledby="curation-history" className="space-y-2">
      <h3 id="curation-history" className="text-sm font-semibold">Revisões anteriores</h3>
      <ol className="divide-y divide-border border border-border text-sm">
        {history.map((entry) => (
          <li key={entry.id} className="space-y-1 px-3 py-2">
            <p>
              <span className={entry.status === "APPROVED" ? "font-medium text-primary" : "font-medium text-destructive"}>
                {entry.status === "APPROVED" ? "Aprovada" : "Reprovada"}
              </span>
              {" "}por <span className="font-mono text-xs">{entry.reviewedBy ? curatorCode(entry.reviewedBy) ?? "—" : "—"}</span>
              {" · "}{formatDate(entry.reviewedAt)}
              <span className="text-muted-foreground"> · {ARCHIVE_REASON[entry.reason]} em {formatDate(entry.archivedAt)}</span>
            </p>
            {entry.status === "REJECTED" && entry.rejectionReason && (
              <p className="whitespace-pre-wrap break-words text-muted-foreground">Motivo: {entry.rejectionReason}</p>
            )}
            {entry.status === "APPROVED" && (
              <p className="text-muted-foreground">
                {entry.curatedData?.title ? <>“{entry.curatedData.title}” · </> : null}
                {entry.occurrenceCount} {entry.occurrenceCount === 1 ? "ocorrência" : "ocorrências"}
              </p>
            )}
          </li>
        ))}
      </ol>
    </section>
  );
}
