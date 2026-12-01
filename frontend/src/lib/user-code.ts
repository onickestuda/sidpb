import type { UserRole } from "@/entities/user/user.types";

/** Prefix of the public code by the person's current role; the number itself never changes. */
export const USER_CODE_PREFIX: Record<UserRole, string> = { ADMIN: "ADM", CURATOR: "CUR", USER: "USR" };

/**
 * Public account code as shown in the interface: "ADM-482910", "CUR-482910" or "USR-482910".
 * Unknown or missing role falls back to "USR". Returns null when there is no code.
 */
export function formatUserCode(code: string | null | undefined, role: UserRole | null | undefined): string | null {
  const number = code?.trim();
  if (!number) return null;
  return `${USER_CODE_PREFIX[role ?? "USER"] ?? USER_CODE_PREFIX.USER}-${number}`;
}
