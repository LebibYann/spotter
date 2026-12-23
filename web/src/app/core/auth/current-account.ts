import { HttpClient } from '@angular/common/http';
import { computed, inject, Injectable } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Role, Session } from './session';

/** What `GET /api/v1/me` says about the caller. */
export interface Me {
  id: string;
  role: Role;
  name: string;
}

/**
 * The signed-in user's name, which the access token does not carry. It is fetched once per sign-in, and
 * again when another user signs in. Nothing blocks on it: until it arrives, or if it fails, the name is
 * null and the user menu shows the role alone.
 */
@Injectable({ providedIn: 'root' })
export class CurrentAccount {
  private readonly http = inject(HttpClient);
  private readonly session = inject(Session);

  private readonly me = rxResource({
    params: () => this.session.user()?.id,
    stream: () => this.http.get<Me>('/api/v1/me'),
  });

  readonly name = computed(() => (this.me.hasValue() ? this.me.value().name : null));
}
