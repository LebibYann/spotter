import { Injectable } from '@angular/core';
import { ExerciseDraft, StoredDraft, storedOf } from './log-form';

/** What names a draft: whose it is, which session, and the version of the plan it was typed against. */
export interface DraftKey {
  athleteId: string;
  sessionId: string;
  version: number;
}

const PREFIX = 'spotter.draft.';

const prefixOf = (athleteId: string, sessionId?: string): string =>
  `${PREFIX}${athleteId}.${sessionId === undefined ? '' : `${sessionId}.`}`;

const keyOf = ({ athleteId, sessionId, version }: DraftKey): string =>
  `${prefixOf(athleteId, sessionId)}${version}`;

const isNumberOrNull = (value: unknown): value is number | null =>
  value === null || typeof value === 'number';

/** Storage is a boundary: whatever it holds is checked before it becomes a draft. */
function isStoredDraft(value: unknown): value is StoredDraft {
  return (
    Array.isArray(value) &&
    value.every(
      (block: unknown) =>
        typeof block === 'object' &&
        block !== null &&
        'exerciseId' in block &&
        typeof block.exerciseId === 'string' &&
        'sets' in block &&
        Array.isArray(block.sets) &&
        block.sets.every(
          (set: unknown) =>
            typeof set === 'object' &&
            set !== null &&
            'kg' in set &&
            isNumberOrNull(set.kg) &&
            'reps' in set &&
            isNumberOrNull(set.reps) &&
            'rpe' in set &&
            isNumberOrNull(set.rpe),
        ),
    )
  );
}

/**
 * The sets an athlete typed and has not saved yet, kept in this browser's localStorage so a reload, a
 * closed tab or a detour does not erase them. localStorage is shared by every tab, which a new tab
 * needs. Every call survives a storage that is full, blocked or holds something else.
 */
@Injectable({ providedIn: 'root' })
export class DraftStore {
  read(key: DraftKey): StoredDraft | null {
    try {
      const raw = localStorage.getItem(keyOf(key));
      const parsed: unknown = raw === null ? null : JSON.parse(raw);
      return isStoredDraft(parsed) ? parsed : null;
    } catch {
      return null;
    }
  }

  /** Whether the draft is now on this device. */
  write(key: DraftKey, draft: readonly ExerciseDraft[]): boolean {
    try {
      localStorage.setItem(keyOf(key), JSON.stringify(storedOf(draft)));
      return true;
    } catch {
      return false;
    }
  }

  /** The version of a draft this athlete typed for the same session under another version, if any. */
  otherVersion(key: DraftKey): number | null {
    const own = keyOf(key);
    const prefix = prefixOf(key.athleteId, key.sessionId);
    const other = this.keys(prefix).find((stored) => stored !== own);
    return other === undefined ? null : Number(other.slice(prefix.length));
  }

  /** Every version of one session's draft: the session was saved, so none of them is needed. */
  clearSession({ athleteId, sessionId }: Pick<DraftKey, 'athleteId' | 'sessionId'>): void {
    this.remove(this.keys(prefixOf(athleteId, sessionId)));
  }

  /** Everything one athlete left on this device, on sign-out. */
  clearAthlete(athleteId: string): void {
    this.remove(this.keys(prefixOf(athleteId)));
  }

  private keys(prefix: string): string[] {
    try {
      const found: string[] = [];
      for (let index = 0; index < localStorage.length; index++) {
        const name = localStorage.key(index);
        if (name?.startsWith(prefix)) found.push(name);
      }
      return found;
    } catch {
      return [];
    }
  }

  private remove(names: readonly string[]): void {
    try {
      names.forEach((name) => localStorage.removeItem(name));
    } catch {
      // Storage is blocked: there is nothing stored to clear.
    }
  }
}
