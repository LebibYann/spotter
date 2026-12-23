import { Observable } from 'rxjs';
import { SessionUser } from './session';

/**
 * How asking the user to sign in again ended. `SAME` means the same account is signed in again with a
 * fresh token, so the refused request may be sent once more. `OTHER` means another account signed in
 * and the page was left. `CANCELLED` means nobody signed in.
 */
export type ReauthOutcome = 'SAME' | 'OTHER' | 'CANCELLED';

/**
 * Asks the user whose token the API refused to sign in again, over the page they are on. The
 * interceptor depends on this seam only; the sign-in feature provides the dialog behind it.
 */
export abstract class Reauthentication {
  abstract signInAgain(user: SessionUser): Observable<ReauthOutcome>;
}
