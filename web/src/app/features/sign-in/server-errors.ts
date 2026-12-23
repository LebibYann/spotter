import { HttpErrorResponse } from '@angular/common/http';
import { FormGroup } from '@angular/forms';
import { FieldError } from '../../core/api/problem-details';

/**
 * Puts each message of the API's `errors` array under its field, as the `server` error. Returns
 * whether any field took one: an error for a field the form does not have is not shown there.
 */
export function showFieldErrors(form: FormGroup, errors: FieldError[]): boolean {
  const messages = new Map<string, string[]>();
  for (const { field, message } of errors) {
    if (form.controls[field]) messages.set(field, [...(messages.get(field) ?? []), message]);
  }
  for (const [field, text] of messages) form.controls[field].setErrors({ server: text.join(' ') });
  return messages.size > 0;
}

/** Wrong email and wrong password get the same words, so the page does not say which was wrong. */
const WRONG_CREDENTIALS = 'The email or the password is wrong.';

/** Why a sign-in failed, in words, when no field took the blame. */
export function signInFailure(error: unknown): string {
  return error instanceof HttpErrorResponse && error.status === 401
    ? WRONG_CREDENTIALS
    : 'You were not signed in. Try again.';
}
