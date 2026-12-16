import { TestBed } from '@angular/core/testing';
import { VersionBadge } from './version-badge';

describe('VersionBadge', () => {
  it('names the version the session moved to', () => {
    const fixture = TestBed.createComponent(VersionBadge);
    fixture.componentRef.setInput('version', 3);
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent?.trim()).toBe('Updated to version 3');
  });
});
