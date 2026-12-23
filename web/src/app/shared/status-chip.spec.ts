import { TestBed } from '@angular/core/testing';
import { ChipStatus, StatusChip } from './status-chip';

function chip(status: ChipStatus, label?: string): HTMLElement {
  const fixture = TestBed.createComponent(StatusChip);
  fixture.componentRef.setInput('status', status);
  if (label) fixture.componentRef.setInput('label', label);
  fixture.detectChanges();
  return fixture.nativeElement as HTMLElement;
}

describe('StatusChip', () => {
  const statuses: ChipStatus[] = ['done', 'todo', 'missed', 'updated'];

  it('says each status in words', () => {
    expect(statuses.map((status) => chip(status).textContent?.trim())).toEqual([
      'Done',
      'To do',
      'Missed',
      'Updated',
    ]);
  });

  it('says it in the words of the page when it is given some', () => {
    expect(chip('done', 'Logged').textContent?.trim()).toBe('Logged');
  });

  it('draws a different icon for each status, so colour is never the only difference', () => {
    const icons = statuses.map((status) => chip(status).querySelector('svg')?.innerHTML.trim());
    expect(icons.every((icon) => !!icon)).toBe(true);
    expect(new Set(icons).size).toBe(statuses.length);
  });

  it('hides the icon from a screen reader, which has the label', () => {
    expect(chip('missed').querySelector('svg')?.getAttribute('aria-hidden')).toBe('true');
  });
});
