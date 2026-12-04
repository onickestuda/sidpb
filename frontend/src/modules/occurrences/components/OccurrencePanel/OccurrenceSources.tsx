import { ExternalLink } from "lucide-react";
import type { Article } from "@/entities/article/article.types";
import { validSourceUrl } from "../../utils/occurrence-presentation";
import { cleanAuthor, sourceDate, sourceTypeLabel } from "../../utils/occurrence-fields";

/** Source cards: title, journal, authors, date, type, DOI and link, each when known. */
export function OccurrenceSources({ articles, compact = false }: { articles: Article[]; compact?: boolean }) {
  return articles.map((article, index) => {
    const url = validSourceUrl(article.url);
    const doiUrl = article.doi ? `https://doi.org/${article.doi}` : undefined;
    if (compact && !url) return null;
    if (compact) {
      return (
        <a key={`${article.id}-${index}`} href={url} target="_blank" rel="noopener noreferrer" title={article.title}
          className="inline-flex items-center gap-1.5 text-xs font-medium text-primary hover:underline">
          {articles.length > 1 ? `Abrir fonte ${index + 1}` : "Abrir fonte"}
          <ExternalLink className="size-3 shrink-0" aria-hidden="true" />
        </a>
      );
    }
    const authors = (article.authors ?? []).map(cleanAuthor).filter(Boolean);
    const journal = article.journal && article.journal !== article.title ? article.journal : undefined;
    const date = sourceDate(article.date) ?? (article.year > 0 ? String(article.year) : undefined);
    const type = sourceTypeLabel(article.type);
    const meta = [journal, date, type].filter(Boolean);
    return (
      <div key={`${article.id}-${index}`} className="space-y-1.5 border border-border bg-muted/20 p-2.5 text-xs">
        <p className="text-sm font-medium leading-snug">{article.title}</p>
        {authors.length > 0 && <p className="text-muted-foreground">{authors.join(", ")}</p>}
        {meta.length > 0 && <p className="text-muted-foreground">{meta.join(" · ")}</p>}
        {(doiUrl || url) && (
          <div className="flex flex-wrap gap-x-3 gap-y-1">
            {doiUrl && (
              <a href={doiUrl} target="_blank" rel="noopener noreferrer"
                className="inline-flex items-center gap-1 font-medium text-primary hover:underline">
                DOI: {article.doi}<ExternalLink className="size-3 shrink-0" aria-hidden="true" />
              </a>
            )}
            {url && url !== doiUrl && (
              <a href={url} target="_blank" rel="noopener noreferrer"
                className="inline-flex items-center gap-1 font-medium text-primary hover:underline">
                {articles.length > 1 ? `Abrir fonte ${index + 1}` : "Abrir fonte"}
                <ExternalLink className="size-3 shrink-0" aria-hidden="true" />
              </a>
            )}
          </div>
        )}
      </div>
    );
  });
}
