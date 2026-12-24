// @vitest-environment jsdom
import { describe, expect, it } from 'vitest';
import { barSubline, renderOffers, smallPrint, type ApiOffer } from './offers';

const PAGE = `
  <aside class="offer-bar"><p data-offer-title>Old title</p><p data-offer-sub>Old sub</p></aside>
  <div data-offer-list><section>Built-in offer</section></div>
  <template data-offer-template="accent"><section class="offer-card offer-card--accent"><p data-f="badge"></p><h3 data-f="title"></h3><p data-f="body"></p><p data-f="terms"></p></section></template>
  <template data-offer-template="outline"><section class="offer-card offer-card--outline"><p data-f="badge"></p><h3 data-f="title"></h3><p data-f="body"></p><p data-f="terms"></p></section></template>`;

const newYear: ApiOffer = { badge: 'New Year', title: "New Year's Special Offer", body: '20% off.', style: 'outline', terms: 'Bring ID', endsOn: '2027-01-02' };
const collection: ApiOffer = { badge: 'Every day', title: '10% off every collection order', body: 'No code needed.', style: 'accent', terms: null, endsOn: null };

describe('offers from the API', () => {
  it('replaces the built-in offers, in the API order', () => {
    document.body.innerHTML = PAGE;
    renderOffers(document, [newYear, collection]);

    const cards = document.querySelectorAll('[data-offer-list] .offer-card');
    expect(cards).toHaveLength(2);
    expect(cards[0].querySelector('h3')?.textContent).toBe("New Year's Special Offer");
    expect(cards[0].classList.contains('offer-card--outline')).toBe(true);
    expect(cards[1].classList.contains('offer-card--accent')).toBe(true);
    expect(document.body.textContent).not.toContain('Built-in offer');
    expect(document.querySelector('[data-offer-title]')?.textContent).toBe("New Year's Special Offer");
    expect(document.querySelector('[data-offer-sub]')?.textContent).toBe('New Year · plus 1 more offer');
  });

  it('shows the terms and the last day, and leaves out an empty line', () => {
    expect(smallPrint(newYear)).toBe('Bring ID · Ends Saturday 2 January');
    document.body.innerHTML = PAGE;
    renderOffers(document, [collection]);
    expect(document.querySelector('[data-offer-list] [data-f="terms"]')).toBeNull();
    expect(barSubline([collection])).toBe('Every day');
  });

  it('never reads staff text as HTML', () => {
    document.body.innerHTML = PAGE;
    renderOffers(document, [{ ...collection, title: '<img src=x onerror=alert(1)>' }]);
    expect(document.querySelector('[data-offer-list] img')).toBeNull();
    expect(document.querySelector('[data-offer-list] h3')?.textContent).toBe('<img src=x onerror=alert(1)>');
  });

  it('hides the offer bar when no offer runs today', () => {
    document.body.innerHTML = PAGE;
    renderOffers(document, []);
    expect((document.querySelector('.offer-bar') as HTMLElement).hidden).toBe(true);
    expect(document.querySelectorAll('[data-offer-list] section')).toHaveLength(0);
  });
});
