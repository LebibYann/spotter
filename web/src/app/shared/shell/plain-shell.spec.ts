import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Session } from '../../core/auth/session';
import { PlainShell } from './plain-shell';

@Component({ template: '<h1>A page</h1>' })
class Page {}

describe('PlainShell', () => {
  let page: HTMLElement;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: '', component: PlainShell, children: [{ path: '', component: Page }] },
        ]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    const harness = await RouterTestingHarness.create('/');
    page = harness.fixture.nativeElement as HTMLElement;
  });

  afterEach(() => TestBed.inject(Session).end());

  it('offers a visitor the brand, Sign in and Sign up, and no navigation bar', () => {
    const labels = Array.from(page.querySelectorAll('header a')).map((a) => a.textContent?.trim());

    expect(labels).toEqual(['spotter', 'Sign in', 'Sign up']);
    expect(page.querySelector('nav')).toBeNull();
    expect(page.querySelector('main#main h1')!.textContent).toBe('A page');
  });
});
