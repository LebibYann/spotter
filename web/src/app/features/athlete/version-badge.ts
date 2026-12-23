import { Component, input } from '@angular/core';
import { StatusChip } from '../../shared/status-chip';

/**
 * Says that a new version moved this session (D38, R2). The API decides when; there is nothing to
 * dismiss and no read state.
 */
@Component({
  selector: 'app-version-badge',
  imports: [StatusChip],
  styles: `
    :host {
      margin-inline-start: var(--s1);
    }
  `,
  template: `<app-status-chip status="updated" [label]="'Updated to version ' + version()" />`,
})
export class VersionBadge {
  readonly version = input.required<number>();
}
