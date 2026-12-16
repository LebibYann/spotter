import { HttpErrorResponse } from '@angular/common/http';

export interface FieldError {
  field: string;
  message: string;
}

/**
 * The invalid fields of a 400 Problem Details response (RFC 9457), as the API names them in its
 * `errors` array. Any other failure has none.
 */
export function fieldErrors(error: unknown): FieldError[] {
  if (!(error instanceof HttpErrorResponse) || error.status !== 400) return [];
  const errors: unknown = (error.error as { errors?: unknown } | null)?.errors;
  if (!Array.isArray(errors)) return [];
  return errors.filter(isFieldError);
}

function isFieldError(value: unknown): value is FieldError {
  const candidate = value as Partial<FieldError> | null;
  return typeof candidate?.field === 'string' && typeof candidate.message === 'string';
}

/** The `detail` of a Problem Details response, which says in words why the API refused, or the fallback. */
export function problemDetail(error: unknown, fallback: string): string {
  const text: unknown =
    error instanceof HttpErrorResponse
      ? (error.error as { detail?: unknown } | null)?.detail
      : null;
  return typeof text === 'string' ? text : fallback;
}
