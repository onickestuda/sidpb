"use client";

import { useLayoutEffect, useMemo, useRef, useState } from "react";
import { ChevronLeft, ChevronRight, X } from "lucide-react";
import { Button } from "@/components/ui/button";
import type { Occurrence } from "@/entities/occurrence/occurrence.types";
import { useMapStore } from "@/modules/map/store/mapStore";
import { OccurrenceDetails, OccurrenceFieldTable } from "@/modules/occurrences/components/OccurrencePanel/OccurrenceDetails";
import { OccurrenceStatusDots, OccurrenceStatusLegend } from "@/modules/occurrences/components/OccurrencePanel/OccurrenceProvenance";
import {
  OCCURRENCES_PER_PAGE,
  occurrenceDateKey,
  occurrenceField,
  occurrenceLocation,
  sharedOccurrenceLocation,
  sortOccurrences,
  type OccurrenceSortOrder,
} from "@/modules/occurrences/utils/occurrence-presentation";
import { occurrenceSummaryFields } from "@/modules/occurrences/utils/occurrence-fields";
import { OccurrenceSources } from "@/modules/occurrences/components/OccurrencePanel/OccurrenceSources";

export function DashboardRightSidebar({ occurrences }: { occurrences: Occurrence[] }) {
  const selectedOccurrence = useMapStore((state) => state.selectedOccurrence);
  const setSelectedOccurrence = useMapStore((state) => state.setSelectedOccurrence);
  const clearOccurrenceSelection = useMapStore((state) => state.clearOccurrenceSelection);
  const [page, setPage] = useState(1);
  const [order, setOrder] = useState<OccurrenceSortOrder>("newest");
  const [expandedId, setExpandedId] = useState<string | null>(null);
  const scrollRef = useRef<HTMLDivElement>(null);
  const sorted = useMemo(() => sortOccurrences(occurrences, order), [occurrences, order]);
  const totalPages = Math.ceil(sorted.length / OCCURRENCES_PER_PAGE);
  const currentPage = Math.min(page, Math.max(1, totalPages));
  const start = (currentPage - 1) * OCCURRENCES_PER_PAGE;
  const pageItems = sorted.slice(start, start + OCCURRENCES_PER_PAGE);
  const location = sharedOccurrenceLocation(occurrences);
  const canSort = occurrences.filter((item) => occurrenceDateKey(item.date) !== null).length > 1;

  useLayoutEffect(() => {
    setPage(1);
    setExpandedId(null);
  }, [occurrences, order]);

  useLayoutEffect(() => {
    if (scrollRef.current) scrollRef.current.scrollTop = 0;
  }, [occurrences, currentPage, order]);

  function selectOccurrence(occurrence: Occurrence) {
    setSelectedOccurrence(occurrence);
    const map = useMapStore.getState().map;
    const [lng, lat] = occurrence.coordinates;
    // Occurrences without a confirmed location have no coordinates (NaN): nothing to pan to.
    if (!Number.isFinite(lat) || !Number.isFinite(lng)) return;
    const point: [number, number] = [lat, lng];
    if (map && !map.getBounds().contains(point)) {
      map.panTo(point, { animate: true, duration: 0.3 });
    }
  }

  if (occurrences.length === 0) return null;

  return (
    <aside aria-label="Ocorrências selecionadas" className="flex h-full w-80 flex-col overflow-hidden border-l border-border bg-background xl:w-96">
      <header className="shrink-0 space-y-3 border-b border-border px-4 py-3">
        <div className="flex items-start justify-between gap-3">
          <div>
            <h2 className="text-sm font-semibold">{occurrences.length} {occurrences.length === 1 ? "ocorrência" : "ocorrências"}</h2>
            {location && <p className="mt-1 text-xs text-muted-foreground">{location}</p>}
          </div>
          <Button variant="ghost" size="icon" className="size-8 shrink-0" aria-label="Fechar painel de ocorrências" onClick={clearOccurrenceSelection}>
            <X className="size-4" aria-hidden="true" />
          </Button>
        </div>
        <OccurrenceStatusLegend />
        {canSort && (
          <label className="flex items-center gap-2 text-xs text-muted-foreground">
            Ordenar:
            <select value={order} onChange={(event) => setOrder(event.target.value as OccurrenceSortOrder)}
              className="min-w-0 flex-1 border border-border bg-background px-2 py-1.5 text-foreground">
              <option value="newest">Mais recentes</option>
              <option value="oldest">Mais antigas</option>
            </select>
          </label>
        )}
      </header>

      <div ref={scrollRef} data-occurrence-scroll className="min-h-0 flex-1 space-y-3 overflow-y-auto overscroll-contain p-3">
        {pageItems.map((occurrence) => {
          const selected = selectedOccurrence?.id === occurrence.id;
          const expanded = expandedId === occurrence.id;
          const disease = occurrenceField(occurrence.disease);
          return (
            <article key={occurrence.id} data-occurrence-id={occurrence.id}
              onClick={() => selectOccurrence(occurrence)}
              className={`border bg-card transition-colors hover:bg-muted/20 ${selected ? "border-primary ring-1 ring-primary/30" : "border-border"}`}>
              <div className="space-y-3 p-3">
                <button type="button" aria-pressed={selected}
                  aria-label={`Selecionar ocorrência ${occurrence.id}`}
                  onClick={(event) => { event.stopPropagation(); selectOccurrence(occurrence); }}
                  className="block w-full space-y-1 text-left focus-visible:outline-2 focus-visible:outline-primary">
                  <h3 className="flex items-center gap-2 text-sm font-semibold">
                    <span className="min-w-0">{disease ? `Ocorrência de ${disease}` : `Ocorrência #${occurrence.id}`}</span>
                    <OccurrenceStatusDots occurrence={occurrence} />
                  </h3>
                  <p className="text-xs text-muted-foreground">{occurrenceLocation(occurrence)}</p>
                </button>
                <OccurrenceFieldTable rows={occurrenceSummaryFields(occurrence)} />
                <section aria-label="Fonte da ocorrência" className="space-y-2">
                  <h4 className="text-xs text-muted-foreground">{occurrence.articles?.length > 1 ? "Fontes" : "Fonte"}</h4>
                  {occurrence.articles?.length
                    ? <OccurrenceSources articles={occurrence.articles} />
                    : <p className="text-xs italic text-muted-foreground/80">Não informado</p>}
                </section>
                <Button variant="outline" size="sm" aria-expanded={expanded}
                  aria-controls={`occurrence-details-${occurrence.id}`}
                  onClick={(event) => {
                    event.stopPropagation();
                    selectOccurrence(occurrence);
                    setExpandedId(expanded ? null : occurrence.id);
                  }}>
                  {expanded ? "Ocultar detalhes" : "Ver detalhes"}
                </Button>
              </div>
              {expanded && (
                <div id={`occurrence-details-${occurrence.id}`} className="cursor-auto border-t border-border p-3"
                  onClick={(event) => event.stopPropagation()}>
                  <OccurrenceDetails occurrence={occurrence} />
                </div>
              )}
            </article>
          );
        })}
      </div>

      {totalPages > 1 && (
        <footer className="shrink-0 space-y-2 border-t border-border px-4 py-3 text-xs">
          <p className="text-center text-muted-foreground" aria-live="polite">
            {start + 1}–{Math.min(start + OCCURRENCES_PER_PAGE, sorted.length)} de {sorted.length}
          </p>
          <nav aria-label="Paginação de ocorrências" className="flex items-center justify-between gap-2">
            <Button variant="outline" size="icon" className="size-8" aria-label="Página anterior" disabled={currentPage === 1}
              onClick={() => setPage(currentPage - 1)}><ChevronLeft className="size-4" /></Button>
            <span>Página {currentPage} de {totalPages}</span>
            <Button variant="outline" size="icon" className="size-8" aria-label="Próxima página" disabled={currentPage === totalPages}
              onClick={() => setPage(currentPage + 1)}><ChevronRight className="size-4" /></Button>
          </nav>
        </footer>
      )}
    </aside>
  );
}
