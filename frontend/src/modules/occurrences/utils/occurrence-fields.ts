import type { Occurrence } from "@/entities/occurrence/occurrence.types";
import { etiologicAgent } from "@/lib/etiologic-agent";
import { formatOccurrenceDisplayDate, occurrenceField } from "./occurrence-presentation";

export const NOT_INFORMED = "Não informado";

/** A labelled value of the occurrence card or details table; `null` renders as "Não informado". */
export interface OccurrenceFieldRow {
  label: string;
  value: string | null;
}

const ABSENT = new Set(["NAO_INFORMADO", "NAO_INFORMADA"]);

/** Text of a scalar value, or null when it is empty or an explicit "not informed" code. */
function text(value: unknown): string | null {
  if (typeof value === "number") return Number.isFinite(value) ? String(value) : null;
  if (typeof value !== "string") return null;
  const trimmed = value.trim();
  if (!trimmed || ABSENT.has(trimmed.toUpperCase())) return null;
  return occurrenceField(trimmed) ?? null;
}

/** First informed value among the candidates (new Portuguese keys first, then legacy ones). */
function first(...values: unknown[]): string | null {
  for (const value of values) {
    const found = text(value);
    if (found) return found;
  }
  return null;
}

/** ENUM_VALUE -> "Enum value"; free text is kept as written. */
function humanize(value: string): string {
  if (!/^[A-Z0-9_]+$/.test(value)) return value;
  const words = value.toLowerCase().replace(/_/g, " ");
  return words.charAt(0).toUpperCase() + words.slice(1);
}

function label(map: Record<string, string>, value: string | null): string | null {
  if (!value) return null;
  return map[value.toUpperCase()] ?? humanize(value);
}

const HOST_CATEGORIES: Record<string, string> = {
  HUMANO: "Humano",
  ANIMAL_COMPANHIA: "Animal de companhia",
  ANIMAL_PRODUCAO: "Animal de produção",
  ANIMAL_SELVAGEM: "Animal silvestre",
};
const SEXES: Record<string, string> = {
  MASCULINO: "Masculino", M: "Masculino", MALE: "Masculino",
  FEMININO: "Feminino", F: "Feminino", FEMALE: "Feminino",
  NAO_SE_APLICA: "Não se aplica",
};
const AGE_GROUPS: Record<string, string> = {
  NEONATO: "Neonato", JOVEM: "Jovem", ADULTO: "Adulto", IDOSO: "Idoso", NAO_SE_APLICA: "Não se aplica",
};
const RECORD_TYPES: Record<string, string> = {
  INDIVIDUAL: "Caso individual", AGREGADO: "Agregado (vários casos)", AGGREGATE: "Agregado (vários casos)",
};
const DATE_REFERENCES: Record<string, string> = {
  DATA_EVENTO: "Data do evento", PERIODO_ESTUDO: "Período do estudo",
};
/** Singular and plural of the age and count units. */
const UNITS: Record<string, [string, string]> = {
  ANOS: ["ano", "anos"], MESES: ["mês", "meses"], SEMANAS: ["semana", "semanas"],
  DIAS: ["dia", "dias"], HORAS: ["hora", "horas"],
  HOSPEDEIROS: ["hospedeiro", "hospedeiros"], EPISODIOS: ["episódio", "episódios"],
};

function withUnit(amount: string | null, unit: string | null): string | null {
  if (!amount) return null;
  if (!unit) return amount;
  const forms = UNITS[unit.toUpperCase()];
  if (!forms) return `${amount} ${humanize(unit).toLowerCase()}`;
  return `${amount} ${Number(amount.replace(",", ".")) === 1 ? forms[0] : forms[1]}`;
}

export function hostCategoryLabel(value?: string): string | null {
  return label(HOST_CATEGORIES, text(value));
}

/** Collection date as written, the occurrence date, the extracted period (AAAA..AAAA) or the event year. */
export function occurrenceDate(occurrence: Occurrence): string | null {
  const extras = occurrence.extras ?? {};
  const written = text(extras.collection_date);
  if (written) return written;
  const date = text(occurrence.date);
  if (date) return partialDate(date);
  return studyPeriod(extras) ?? text(extras.event_year);
}

/** data_inicio..data_fim of an extracted occurrence ("jan. 2000 a dez. 2000"). */
function studyPeriod(extras: Record<string, unknown>): string | null {
  const [from, to] = [text(extras.data_inicio), text(extras.data_fim)].map((value) => (value ? partialDate(value) : null));
  return from && to && from !== to ? `${from} a ${to}` : from ?? to;
}

export interface OccurrenceEvidence { text: string; pages?: number[]; caption?: string | null }

/** Quotes of the article the extraction relied on (`extras.evidence`). */
export function occurrenceEvidence(occurrence: Occurrence): OccurrenceEvidence[] {
  const evidence = occurrence.extras?.evidence;
  if (!Array.isArray(evidence)) return [];
  return evidence.filter((item): item is OccurrenceEvidence =>
    Boolean(item) && typeof item === "object" && typeof item.text === "string" && item.text.trim() !== "");
}

const MONTHS = ["jan.", "fev.", "mar.", "abr.", "maio", "jun.", "jul.", "ago.", "set.", "out.", "nov.", "dez."];

/** AAAA-MM -> "jan. 2000"; other dates go through the shared formatter. */
function partialDate(value: string): string {
  const month = /^(\d{4})-(\d{2})$/.exec(value.trim());
  if (month && Number(month[2]) >= 1 && Number(month[2]) <= 12) return `${MONTHS[Number(month[2]) - 1]} ${month[1]}`;
  return formatOccurrenceDisplayDate(value) ?? value;
}

/** Author as printed, without affiliation marks from PDF extraction ("Silva¹", "Silva*"). */
export function cleanAuthor(name: string): string {
  return name.replace(/[\d¹²³⁰⁴-⁹*†‡]+/g, "").replace(/\s+/g, " ").trim();
}

const SOURCE_TYPES: Record<string, string> = {
  artigo: "Artigo", revisao: "Revisão", "caso clinico": "Caso clínico", "anais de congresso": "Anais de congresso",
};

export function sourceTypeLabel(value?: string): string | null {
  const type = value?.trim();
  if (!type || type === "outro") return null;
  return SOURCE_TYPES[type.toLowerCase()] ?? humanize(type.toUpperCase().replace(/\s+/g, "_"));
}

/** Full publication date of a source, only when it says more than the year. */
export function sourceDate(value?: string): string | null {
  const date = text(value);
  // A bare year is often stored as AAAA-01-01: that says nothing beyond the year.
  if (!date || /^\d{4}(-01(-01)?)?(T.*)?$/.test(date)) return null;
  return partialDate(date.slice(0, 10));
}

function fold(value: string) {
  return value.normalize("NFD").replace(/[̀-ͯ]/g, "").trim().toLowerCase();
}

/** Card summary, in the fixed order; the source card is rendered right after it. */
export function occurrenceSummaryFields(occurrence: Occurrence): OccurrenceFieldRow[] {
  return [
    { label: "Agente etiológico", value: etiologicAgent(occurrenceField(occurrence.parasite), occurrenceField(occurrence.vector)) },
    { label: "Hospedeiro", value: text(occurrence.host) },
    { label: "Categoria", value: hostCategoryLabel(occurrence.hostCategory) },
    { label: "Data", value: occurrenceDate(occurrence) },
    { label: "Local (como no texto)", value: text(occurrence.extras?.location_raw) },
  ];
}

function coordinates(occurrence: Occurrence): string | null {
  const [lng, lat] = occurrence.coordinates ?? [];
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
  const point = `${lat.toFixed(4)}, ${lng.toFixed(4)}`;
  // Approximate rows carry the municipality (or state) centre, not the collection point.
  if (occurrence.locationPrecision === "EXATA") return point;
  return `${point} (${occurrence.locationPrecision === "MUNICIPIO" ? "centro do município" : "aproximada"})`;
}

/**
 * Details table: an explicit list of the descriptive fields only. Everything else in `extras`
 * (pipeline keys, raw locations, load adjustments, alerts...) stays out of the map panel.
 */
export function occurrenceDetailFields(occurrence: Occurrence): OccurrenceFieldRow[] {
  const extras = occurrence.extras ?? {};
  const age = withUnit(text(extras.idade_valor), text(extras.idade_unidade)) ?? first(extras.host_age, occurrence.hostAge);
  const recordType = first(extras.tipo_registro, extras.record_type);
  const optional: OccurrenceFieldRow[] = [];
  // Complementary fields: shown only when they add something to the card summary.
  const disease = text(occurrence.disease);
  const diseaseAsWritten = text(extras.disease_original);
  if (diseaseAsWritten && (!disease || fold(diseaseAsWritten) !== fold(disease)))
    optional.push({ label: "Doença (como no texto)", value: diseaseAsWritten });
  const agent = etiologicAgent(occurrenceField(occurrence.parasite), occurrenceField(occurrence.vector)) ?? "";
  const parasites = (Array.isArray(extras.parasitos_da_ocorrencia) ? extras.parasitos_da_ocorrencia : [])
    .map(text).filter((name): name is string => Boolean(name));
  if (parasites.some((name) => !fold(agent).includes(fold(name))))
    optional.push({ label: "Parasitos da ocorrência", value: parasites.join("; ") });
  const period = studyPeriod(extras);
  if (period && period !== occurrenceDate(occurrence)) optional.push({ label: "Período", value: period });
  const rows: OccurrenceFieldRow[] = [
    ...optional,
    { label: "Sexo do hospedeiro", value: label(SEXES, first(extras.sexo_hospedeiro, extras.host_sex, occurrence.hostSex)) },
    { label: "Idade do hospedeiro", value: age },
    { label: "Faixa etária", value: label(AGE_GROUPS, text(extras.faixa_etaria)) },
    { label: "Tipo de infestação", value: label({}, text(extras.tipo_infestacao)) },
    { label: "Sítio anatômico", value: text(extras.body_part) },
    { label: "Tratamento", value: first(extras.tratamento, extras.treatment) },
    { label: "Desfecho", value: first(occurrence.outcome, extras.desfecho, extras.outcome) },
    { label: "Tipo de registro", value: label(RECORD_TYPES, recordType) },
    { label: "Casos afetados", value: withUnit(first(extras.quantidade_afetada, extras.quantity), text(extras.unidade_contagem)) },
    { label: "Total examinado", value: text(extras.quantidade_total) },
    { label: "Percentual (como no texto)", value: text(extras.percentual_texto) },
    { label: "Referência da data", value: label(DATE_REFERENCES, text(extras.origem_data)) },
    { label: "Coordenadas", value: coordinates(occurrence) },
  ];
  const notes = text(extras.curator_notes);
  if (notes) rows.push({ label: "Observações da curadoria", value: notes });
  return rows;
}
