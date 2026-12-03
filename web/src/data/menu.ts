// Fallback menu, built into the HTML. Generated from the design export
// (docs/design/menu-*.html) and checked field-for-field against it. The
// menu API (/api/public/menu) will supply the same shape at runtime.
import data from './menu.json';

export type Spice = 'Medium' | 'Hot' | 'Very hot';

export type MenuItem = {
  name: string;
  /** e.g. "£11.50". Null when the section's price strip applies (Indian classics). */
  price: string | null;
  desc: string | null;
  spice: Spice | null;
  /** Chef's pick. These also appear as "Signatures of the house" on Home. */
  pick: boolean;
  allergens: string;
};

export type MenuSection = {
  id: string;
  name: string;
  /** Label on the section chips/tabs. */
  short: string;
  blurb: string | null;
  /** Price strip shown under the heading, e.g. "Vegetarian £8.95 · Chicken £10.95". */
  prices: string | null;
  items: MenuItem[];
};

export const menu = data.sections as MenuSection[];

export const chefsPicks: MenuItem[] = menu.flatMap((s) => s.items).filter((i) => i.pick);
