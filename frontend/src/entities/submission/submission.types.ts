import type { UserRole } from "@/entities/user/user.types";
export type SubmissionStatus = "PENDING" | "APPROVED" | "REJECTED";
export type ExtractionStatus = "PENDING" | "COMPLETED" | "FAILED";

export interface ArticleData {
  title: string;
  authors: string[] | null;
  year: number | null;
  doi: string | null;
  disease: string | null;
  parasite: string | null;
  vector: string | null;
  host: string | null;
  state: string | null;
  municipality: string | null;
  latitude: number | null;
  longitude: number | null;
  source: string | null;
  notes: string | null;
  /**
   * Occurrences suggested by the submitter. Older submissions have no list and keep a single
   * occurrence in the root fields (disease ... longitude); read both with userOccurrences().
   */
  occurrences?: UserOccurrence[] | null;
}

/** One occurrence suggested by the submitter; every field is optional. */
export interface UserOccurrence {
  disease: string | null; parasite: string | null; vector: string | null; host: string | null; hostCategory: string | null;
  year: number | null; state: string | null; municipality: string | null; latitude: number | null; longitude: number | null;
  notes: string | null;
}

/** Suggested occurrences in either format (list, or the legacy single occurrence in the root fields). */
export function userOccurrences(data: ArticleData | null | undefined): UserOccurrence[] {
  if (!data) return [];
  if (data.occurrences) return data.occurrences;
  const legacy: UserOccurrence = {
    disease: data.disease, parasite: data.parasite, vector: data.vector, host: data.host, hostCategory: null,
    year: null, state: data.state, municipality: data.municipality, latitude: data.latitude, longitude: data.longitude, notes: null,
  };
  const filled = Object.values(legacy).some((value) => value !== null && value !== "");
  return filled ? [legacy] : [];
}

// code: public numeric identifier (6 digits, fixed; never the e-mail); role: current role, which picks the
// displayed prefix through formatUserCode (ADM-/CUR-/USR-).
// name is null for curators (reviewedBy): they are identified only by the public code.
export interface SubmissionPerson { id: number; name: string | null; code?: string | null; role?: UserRole | null; }

export interface SubmissionSummary {
  id: number;
  title: string;
  /** Null for automatic extractions and for user submissions with only the PDF. */
  originalLink: string | null;
  status: SubmissionStatus;
  createdAt: string;
  submittedBy: SubmissionPerson;
  reviewedBy: SubmissionPerson | null;
  reviewedAt: string | null;
  /** USUARIO (sent on the site) or EXTRACAO (received from the extraction pipeline). */
  origin?: "USUARIO" | "EXTRACAO";
  /** Contestations used by the author (max MAX_CONTESTATIONS). */
  contestationCount?: number;
  /** Back in the queue because of a contestation, waiting for a new decision. */
  contested?: boolean;
}

export const MAX_CONTESTATIONS = 3;

/** A previous curator decision (at most the 2 latest are kept), archived on reopening or contestation. */
export interface CurationHistoryEntry {
  id: number;
  status: Exclude<SubmissionStatus, "PENDING">;
  curatedData: ArticleData | null;
  occurrenceCount: number;
  rejectionReason: string | null;
  reviewedBy: SubmissionPerson | null;
  reviewedAt: string | null;
  archivedAt: string;
  reason: "REABERTURA" | "CONTESTACAO";
}

export interface SubmissionDetail extends SubmissionSummary {
  updatedAt: string;
  /** Null when there is no PDF (automatic extraction, or a user submission with only the link). */
  pdfName: string | null;
  pdfSize: number | null;
  userData: ArticleData;
  llmData: ArticleData | null;
  extractionStatus: ExtractionStatus;
  extractedAt: string | null;
  extractionModel: string | null;
  extractionMock: boolean;
  curatedData: ArticleData | null;
  rejectionReason: string | null;
  /** Justification of the latest contestation (kept after the new decision). */
  contestationReason?: string | null;
  contestedAt?: string | null;
  history?: CurationHistoryEntry[];
}

export type ExtractionQuality = "VALIDA" | "PARCIAL" | "ILEGIVEL";

export interface ExtractedOccurrence {
  id: number; order: number; curationStatus: "NAO_CURADA" | "CURADA" | "REPROVADA";
  disease: string | null; diseaseOriginal: string | null; parasite: string | null; vector: string | null;
  host: string | null; hostCategory: string | null; locationText: string | null; municipality: string | null;
  state: string | null; locationPrecision: "EXATA" | "MUNICIPIO" | "ESTADO" | "SEM_LOCAL";
  latitude: number | null; longitude: number | null; year: number | null; others: Record<string, unknown>;
}

export interface ExtractionDetail {
  submissionId: number; externalId: string; model: string | null; quality: ExtractionQuality;
  occurrencesRead: number; readingNote: string | null; receivedAt: string; rawContent: string;
  occurrences: ExtractedOccurrence[];
}

export interface SubmissionPage {
  items: SubmissionSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CurationFilters {
  status: SubmissionStatus;
  title: string;
  year: string;
  disease: string;
  from: string;
  to: string;
  page: number;
  /** Specialty filters, inclusive: a submission shows if it matches any selected value in any category. */
  diseases?: string[];
  vectors?: string[];
  hosts?: string[];
  states?: string[];
}

/** Saved specialty of the curator (per account): filters applied to the curation queue. */
export interface SpecialtySelection { diseases: string[]; vectors: string[]; hosts: string[]; states: string[]; }

export interface CurationFacetOption { label: string; count: number; }
export interface CurationFacets {
  diseases: CurationFacetOption[]; vectors: CurationFacetOption[]; hosts: CurationFacetOption[]; states: CurationFacetOption[];
}

export type LocationSeal = ExtractedOccurrence["locationPrecision"];

/** One occurrence confirmed in the curator's form (sent on approval). */
export interface CuratedOccurrence {
  sourceId: number | null;
  disease: string | null; parasite: string | null; vector: string | null; host: string | null; hostCategory: string | null;
  municipality: string | null; state: string | null; latitude: number | null; longitude: number | null; year: number | null;
  locationSeal: LocationSeal; notes: string | null;
}
