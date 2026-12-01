export type UserRole = "ADMIN" | "CURATOR" | "USER";

export interface AuthUser {
  id: number;
  name: string;
  email: string;
  role: UserRole;
  /** Public numeric code (6 digits, fixed); shown with the role prefix via formatUserCode (ADM-/CUR-/USR-). */
  code?: string | null;
}
