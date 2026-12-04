export type ArticleType = "revisao" | "caso clinico" | "anais de congresso" | "outro" | string

export interface Article {
  id: string
  title: string
  authors: string[]
  year: number
  /** Publication date as stored (AAAA, AAAA-MM or AAAA-MM-DD), when known. */
  date?: string
  journal?: string
  url?: string
  /** Bare DOI ("10.xxxx/..."), when known. */
  doi?: string
  type: ArticleType
}
