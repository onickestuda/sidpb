import type { Occurrence } from "@/entities/occurrence/occurrence.types";
import { NOT_INFORMED, occurrenceDetailFields, occurrenceEvidence, type OccurrenceFieldRow } from "../../utils/occurrence-fields";

/**
 * Compact label/value table. Stacks label over value when the panel is narrow, two columns otherwise.
 * `null` values read "Não informado".
 */
export function OccurrenceFieldTable({ rows, className = "" }: { rows: OccurrenceFieldRow[]; className?: string }) {
  return (
    <dl className={`@container divide-y divide-border/70 text-xs ${className}`}>
      {rows.map(({ label, value }) => (
        <div key={label} className="grid gap-x-3 gap-y-0.5 py-1.5 first:pt-0 last:pb-0 @[15rem]:grid-cols-[7.5rem_minmax(0,1fr)]">
          <dt className="text-muted-foreground">{label}</dt>
          <dd className={`break-words ${value === null ? "text-muted-foreground/80 italic" : ""}`}>{value ?? NOT_INFORMED}</dd>
        </div>
      ))}
    </dl>
  );
}

/** "Ver detalhes": descriptive fields not already in the card, then the article quotes behind them. */
export function OccurrenceDetails({ occurrence }: { occurrence: Occurrence }) {
  const evidence = occurrenceEvidence(occurrence);
  return (
    <div className="space-y-4">
      <section aria-label="Detalhes da ocorrência">
        <OccurrenceFieldTable rows={occurrenceDetailFields(occurrence)} />
      </section>
      {evidence.length > 0 && (
        <section className="space-y-2 border-t border-border pt-3" aria-label="Trechos do artigo">
          <h4 className="text-xs font-semibold">Trechos do artigo</h4>
          {evidence.map((item, index) => (
            <blockquote key={index} className="border-l-2 border-primary/40 pl-2 text-xs text-muted-foreground">
              <p className="whitespace-pre-wrap break-words">{item.text.trim()}</p>
              {(item.caption || item.pages?.length) ? (
                <footer className="mt-0.5 text-[11px]">
                  {[item.caption, item.pages?.length ? `p. ${item.pages.join(", ")}` : null].filter(Boolean).join(" · ")}
                </footer>
              ) : null}
            </blockquote>
          ))}
        </section>
      )}
    </div>
  );
}
