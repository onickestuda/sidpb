"use client";

import { useCallback, useEffect, useRef, useState } from "react";

/**
 * Persistent form drafts (localStorage), isolated per account and per form:
 * "sidpb:rascunho:<userId>:<scope>", e.g. scope "submissao" or "curadoria:42".
 * Files (the PDF) are never stored: only their name, so the form can ask to attach it again.
 */
const PREFIX = "sidpb:rascunho";
const SAVE_DELAY_MS = 400;

export interface StoredDraft<T> { savedAt: string; data: T; }

export function draftStorageKey(userId: number, scope: string) {
  return `${PREFIX}:${userId}:${scope}`;
}

function storage(): Storage | null {
  try { return typeof window === "undefined" ? null : window.localStorage; } catch { return null; }
}

export function readDraft<T>(key: string): StoredDraft<T> | null {
  try {
    const raw = storage()?.getItem(key);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as StoredDraft<T>;
    return parsed && typeof parsed.savedAt === "string" && "data" in parsed ? parsed : null;
  } catch {
    return null;
  }
}

/** dataJson: the draft already serialized (JSON of T). */
export function writeDraft(key: string, dataJson: string, now = new Date()) {
  try { storage()?.setItem(key, `{"savedAt":${JSON.stringify(now.toISOString())},"data":${dataJson}}`); } catch { /* full or blocked: keep working without draft */ }
}

export function removeDraft(key: string) {
  try { storage()?.removeItem(key); } catch { /* ignore */ }
}

/**
 * Saves `snapshot` while it differs from the form's starting point and offers the stored draft once,
 * when the form is `ready` (its initial data is in place). `saving: false` pauses writes (read-only views).
 * Returns when the restored draft was saved (null when nothing was restored) and `clear()`, used after a
 * successful send/decision or to discard the draft by hand.
 */
export function useFormDraft<T>({ key, snapshot, ready, saving = true, onRestore }: {
  key: string | null; snapshot: T; ready: boolean; saving?: boolean;
  /** Apply the saved draft; return false to refuse it (e.g. made for an older version), which deletes it. */
  onRestore(data: T): boolean | void;
}) {
  const [restoredAt, setRestoredAt] = useState<string | null>(null);
  const [generation, setGeneration] = useState(0);
  const session = useRef<{ key: string | null; baseline: string | null; active: boolean }>({ key: null, baseline: null, active: false });
  const json = JSON.stringify(snapshot);
  const latest = useRef(json);
  latest.current = json;
  const restore = useRef(onRestore);
  restore.current = onRestore;

  useEffect(() => {
    if (!key || !ready) return;
    if (session.current.key === key && session.current.active) return;
    // Starting point: what the form shows before any restore. Equal to it = nothing worth keeping.
    session.current = { key, baseline: latest.current, active: true };
    const stored = readDraft<T>(key);
    if (!stored) return;
    if (restore.current(stored.data) === false) removeDraft(key);
    else setRestoredAt(stored.savedAt);
  }, [key, ready, generation]);

  const persist = useCallback((value: string) => {
    const current = session.current;
    if (!current.active || !current.key) return;
    if (value === current.baseline) removeDraft(current.key);
    else writeDraft(current.key, value);
  }, []);

  useEffect(() => {
    if (!key || !saving || session.current.key !== key || !session.current.active) return;
    const timer = window.setTimeout(() => persist(json), SAVE_DELAY_MS);
    return () => window.clearTimeout(timer);
  }, [key, json, saving, persist]);

  useEffect(() => {
    if (!saving) return;
    // Closing or reloading the tab inside the save delay still keeps the last keystrokes.
    const flush = () => persist(latest.current);
    window.addEventListener("pagehide", flush);
    return () => window.removeEventListener("pagehide", flush);
  }, [saving, persist]);

  const clear = useCallback(() => {
    if (session.current.key) removeDraft(session.current.key);
    session.current = { key: null, baseline: null, active: false };
    setRestoredAt(null);
    // Start a new session (fresh baseline) once the form shows its reset values.
    setGeneration((value) => value + 1);
  }, []);

  return { restoredAt, clear };
}
