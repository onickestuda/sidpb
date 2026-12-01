"use client";

import { useDashboardFilterOptions, type FacetCollections } from "../../hooks/useDashboardFilterOptions";

import { LeftSidebarFilters } from "./LeftSidebarFilters";
import { LeftSidebarTools } from "./LeftSidebarTools";

interface DashboardLeftSidebarProps {
  facets?: FacetCollections;
}

export function DashboardLeftSidebar({ facets }: DashboardLeftSidebarProps) {
  const filterOptions = useDashboardFilterOptions(facets);

  return (
    <aside className="flex h-full w-60 shrink-0 flex-col border-r border-border bg-background">
      <div className="shrink-0">
        <LeftSidebarTools />
      </div>

      <div className="min-h-0 flex-1 overflow-y-auto">
        <LeftSidebarFilters
          options={filterOptions}
        />
      </div>
    </aside>
  );
}