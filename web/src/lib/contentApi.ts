// Calls to the staff content admin API (api/.../StaffMenuController,
// StaffHoursController, StaffOffersController). Same session and errors as
// staffApi.ts. Times are "HH:mm", UK time. Prices are text, for example "12.50".
import { call } from './staffApi';

export type Spice = 'MEDIUM' | 'HOT' | 'VERY_HOT';

export type MenuItem = {
  id: string;
  sectionId: string;
  name: string;
  description: string | null;
  price: string | null;
  spice: Spice | null;
  chefsPick: boolean;
  allergens: string;
  visible: boolean;
};

export type MenuSection = {
  id: string;
  slug: string;
  name: string;
  shortLabel: string;
  blurb: string | null;
  prices: string | null;
  items: MenuItem[];
};

/** PATCH and POST bodies: a missing field is left as it is; "" clears an optional one. */
export type SectionInput = Partial<{ name: string; shortLabel: string; blurb: string; prices: string }>;
export type ItemInput = Partial<{
  sectionId: string;
  name: string;
  description: string;
  price: string;
  spice: Spice | '';
  chefsPick: boolean;
  allergens: string;
  visible: boolean;
}>;

/** dayOfWeek: 0 = Sunday … 6 = Saturday. */
export type Day = { dayOfWeek: number; open: boolean; opens: string | null; closes: string | null; lastOrdersMins: number | null };

export type Special = { date: string; closed: boolean; opens: string | null; closes: string | null; note: string | null };
export type SpecialInput = { closed: boolean; opens?: string; closes?: string; note?: string };

export type OfferStyle = 'ACCENT' | 'OUTLINE';
export type Offer = {
  id: string;
  badge: string;
  title: string;
  body: string;
  style: OfferStyle;
  terms: string | null;
  startsOn: string | null;
  endsOn: string | null;
};
export type OfferInput = Partial<{
  badge: string;
  title: string;
  body: string;
  style: OfferStyle;
  terms: string;
  startsOn: string;
  endsOn: string;
}>;

const SECTIONS = '/api/staff/menu-sections';
const ITEMS = '/api/staff/menu-items';
const OFFERS = '/api/staff/offers';

export const contentApi = {
  menu: async () => (await call<{ menuSections: MenuSection[] }>('GET', SECTIONS)).menuSections,
  addSection: async (input: SectionInput) => (await call<{ menuSection: MenuSection }>('POST', SECTIONS, input)).menuSection,
  updateSection: async (id: string, input: SectionInput) =>
    (await call<{ menuSection: MenuSection }>('PATCH', `${SECTIONS}/${id}`, input)).menuSection,
  deleteSection: (id: string) => call<void>('DELETE', `${SECTIONS}/${id}`),
  orderSections: async (ids: string[]) => (await call<{ menuSections: MenuSection[] }>('POST', `${SECTIONS}:reorder`, { ids })).menuSections,
  addItem: async (input: ItemInput) => (await call<{ menuItem: MenuItem }>('POST', ITEMS, input)).menuItem,
  updateItem: async (id: string, input: ItemInput) => (await call<{ menuItem: MenuItem }>('PATCH', `${ITEMS}/${id}`, input)).menuItem,
  deleteItem: (id: string) => call<void>('DELETE', `${ITEMS}/${id}`),
  orderItems: async (sectionId: string, ids: string[]) =>
    (await call<{ menuSection: MenuSection }>('POST', `${ITEMS}:reorder`, { sectionId, ids })).menuSection,

  week: async () => (await call<{ days: Day[] }>('GET', '/api/staff/opening-hours')).days,
  saveWeek: async (days: Day[]) => (await call<{ days: Day[] }>('PUT', '/api/staff/opening-hours', { days })).days,
  specials: async () => (await call<{ specialHours: Special[] }>('GET', '/api/staff/special-hours')).specialHours,
  /** bookingsOutsideHours: active bookings on that day that the new hours leave out. */
  putSpecial: (date: string, input: SpecialInput) =>
    call<{ specialHours: Special; bookingsOutsideHours: number }>('PUT', `/api/staff/special-hours/${date}`, input),
  deleteSpecial: (date: string) => call<void>('DELETE', `/api/staff/special-hours/${date}`),

  offers: async () => (await call<{ offers: Offer[] }>('GET', OFFERS)).offers,
  addOffer: async (input: OfferInput) => (await call<{ offer: Offer }>('POST', OFFERS, input)).offer,
  updateOffer: async (id: string, input: OfferInput) => (await call<{ offer: Offer }>('PATCH', `${OFFERS}/${id}`, input)).offer,
  deleteOffer: (id: string) => call<void>('DELETE', `${OFFERS}/${id}`),
  orderOffers: async (ids: string[]) => (await call<{ offers: Offer[] }>('POST', `${OFFERS}:reorder`, { ids })).offers,
};

export const SPICE_LABEL: Record<Spice, string> = { MEDIUM: 'Medium', HOT: 'Hot', VERY_HOT: 'Very hot' };
export const DAY_NAMES = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];

/** The list with the item at {@code index} moved one place up (-1) or down (+1). */
export function moved<T>(list: T[], index: number, by: -1 | 1): T[] {
  const to = index + by;
  if (to < 0 || to >= list.length) return list;
  const out = [...list];
  [out[index], out[to]] = [out[to], out[index]];
  return out;
}
