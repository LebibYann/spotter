import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { provideRouter, TitleStrategy } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AppTitleStrategy } from './app-title-strategy';

@Component({ template: '' })
class Page {}

describe('AppTitleStrategy', () => {
  let harness: RouterTestingHarness;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: '', component: Page },
          { path: 'athletes', title: 'Athletes', component: Page },
          {
            path: 'group',
            title: 'Group',
            children: [{ path: 'child', title: 'Child', component: Page }],
          },
        ]),
        { provide: TitleStrategy, useClass: AppTitleStrategy },
      ],
    });
    harness = await RouterTestingHarness.create();
  });

  const documentTitle = () => TestBed.inject(Title).getTitle();

  it('puts the route title before the app name', async () => {
    await harness.navigateByUrl('/athletes');

    expect(documentTitle()).toBe('Athletes | spotter');
  });

  it('uses the title of the deepest route', async () => {
    await harness.navigateByUrl('/group/child');

    expect(documentTitle()).toBe('Child | spotter');
  });

  it('shows the app name alone on a route without a title', async () => {
    await harness.navigateByUrl('/');

    expect(documentTitle()).toBe('spotter');
  });
});
