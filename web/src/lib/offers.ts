// Draws the offers from GET /api/public/offers into the offer bar and the
// offers panel (components/OfferBar.astro). All text goes in with textContent,
// never as HTML: staff type it.

/** An offer as /api/public/offers gives it (api/.../OffersController.Offer). */
export type ApiOffer = {
  badge: string;
  title: string;
  body: string;
  style: 'accent' | 'outline';
  terms: string | null;
  endsOn: string | null; // YYYY-MM-DD
};

/** "2027-01-02" → "Saturday 2 January" */
function day(iso: string): string {
  const [y, m, d] = iso.split('-').map(Number);
  return new Intl.DateTimeFormat('en-GB', { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC' }).format(
    new Date(Date.UTC(y, m - 1, d)),
  );
}

/** The small print under an offer: its terms and its last day. Empty if neither. */
export function smallPrint(o: ApiOffer): string {
  return [o.terms?.trim(), o.endsOn ? `Ends ${day(o.endsOn)}` : ''].filter(Boolean).join(' · ');
}

/** The second line of the offer bar. */
export function barSubline(list: ApiOffer[]): string {
  const more = list.length - 1;
  return more > 0 ? `${list[0].badge} · plus ${more} more ${more === 1 ? 'offer' : 'offers'}` : list[0].badge;
}

/** Replaces the built-in offers with {@code list}. With no offers, the offer bar is hidden. */
export function renderOffers(doc: Document, list: ApiOffer[]): void {
  if (!Array.isArray(list)) return;
  const bar = doc.querySelector<HTMLElement>('.offer-bar');
  const holder = doc.querySelector<HTMLElement>('[data-offer-list]');
  if (!holder) return;

  if (list.length === 0) {
    if (bar) bar.hidden = true;
    holder.replaceChildren();
    return;
  }
  // Make all the cards first. If one fails, the page stays as it was.
  const cards = list.map((o) => {
    const template = doc.querySelector<HTMLTemplateElement>(`template[data-offer-template="${o.style === 'accent' ? 'accent' : 'outline'}"]`);
    const card = template!.content.firstElementChild!.cloneNode(true) as HTMLElement;
    const set = (field: string, text: string) => {
      const el = card.querySelector<HTMLElement>(`[data-f="${field}"]`)!;
      el.textContent = text;
      if (!text) el.remove();
    };
    set('badge', o.badge);
    set('title', o.title);
    set('body', o.body);
    set('terms', smallPrint(o));
    return card;
  });
  const title = doc.querySelector('[data-offer-title]');
  const sub = doc.querySelector('[data-offer-sub]');
  if (title) title.textContent = list[0].title;
  if (sub) sub.textContent = barSubline(list);
  holder.replaceChildren(...cards);
}
