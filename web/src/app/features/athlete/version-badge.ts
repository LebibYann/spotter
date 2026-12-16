import { Component, input } from '@angular/core';

/**
 * Says that a new version moved this session (D38, R2). The API decides when; there is nothing to
 * dismiss and no read state.
 */
@Component({
  selector: 'app-version-badge',
  template: `<span class="badge">Updated to version {{ version() }}</span>`,
  styles: `
    .badge {
      padding: 0.125rem 0.5rem;
      border-radius: var(--mat-sys-corner-full);
      background: var(--mat-sys-tertiary-container);
      color: var(--mat-sys-on-tertiary-container);
      font: var(--mat-sys-label-small);
      white-space: nowrap;
    }
  `,
})
export class VersionBadge {
  readonly version = input.required<number>();
}
