"use client";

import { useMemo } from "react";

import type { OccurrenceFeatureCollection, OccurrenceProperties } from "@/entities/occurrence/occurrence.types";
import { CURATION_LABELS } from "@/entities/occurrence/occurrence.types";
import { occurrenceField } from "@/modules/occurrences/utils/occurrence-presentation";

export interface DashboardFilterOption {
  label: string;
  count: number;
}

export interface DashboardFilterOptions {
  diseases: DashboardFilterOption[];
  vectors: DashboardFilterOption[];
  hosts: DashboardFilterOption[];
  states: DashboardFilterOption[];
  curation: DashboardFilterOption[];
}

function createOptions(
  values: string[]
): DashboardFilterOption[] {
  const counts = new Map<string, number>();

  values.forEach((value) => {
    // Placeholders for absent data ("Não informado", "-") are not filter options.
    if (!occurrenceField(value)) return;

    counts.set(
      value,
      (counts.get(value) ?? 0) + 1
    );
  });

  return Array.from(counts.entries())
    .map(([label, count]) => ({
      label,
      count,
    }))
    .sort((a, b) =>
      a.label.localeCompare(b.label, "pt-BR", {
        sensitivity: "base",
      })
    );
}

/** Facet key -> occurrences matching every active filter except that category's own. */
export type FacetCollections = Record<keyof DashboardFilterOptions, OccurrenceFeatureCollection | null>;

/** Points and unlocated rows of a facet collection (occurrences without a point count everywhere). */
function rows(collection: OccurrenceFeatureCollection | null | undefined): OccurrenceProperties[] {
  if (!collection) return [];
  return [...collection.features.map((feature) => feature.properties), ...(collection.unlocated ?? [])];
}

/**
 * Faceted options: a category lists what the OTHER filters allow, so checking "Pseudomiíase" keeps
 * "Miíase" available to add (values within a category are combined with OR).
 */
export function useDashboardFilterOptions(facets: FacetCollections | null | undefined): DashboardFilterOptions {
  return useMemo(() => ({
    diseases: createOptions(rows(facets?.diseases).map((occurrence) => occurrence.disease)),
    vectors: createOptions(rows(facets?.vectors).flatMap(
      (occurrence) => Array.from(new Set([occurrence.vector, occurrence.parasite ?? ""])))),
    hosts: createOptions(rows(facets?.hosts).map((occurrence) => occurrence.host)),
    // Occurrences without a point are counted too when their state is known; they have no option of their own.
    states: createOptions(rows(facets?.states).map((occurrence) => occurrence.state)),
    curation: createOptions(rows(facets?.curation).map((occurrence) => CURATION_LABELS[occurrence.curation])),
  }), [facets]);
}
