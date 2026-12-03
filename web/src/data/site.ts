// Fixed business details, plus fallback copy for the parts that will come from
// /api/public/... at runtime (opening hours, offers, menu). HLD 2.1: the API
// is the source of truth; this text keeps pages useful if it's down.

export const site = {
  name: 'Raj Durbar',
  phone: { display: '01932 348400', href: 'tel:01932348400' },
  email: 'info@rajdurbar.co.uk',
  address: {
    line1: '31 The Broadway, New Haw',
    line2: 'Addlestone KT15 3EU',
    oneLine: '31 The Broadway, New Haw, Addlestone KT15 3EU',
  },
  directionsUrl:
    'https://www.google.com/maps/dir/?api=1&destination=31+The+Broadway,+New+Haw,+Addlestone+KT15+3EU',
  appleMapsUrl: 'https://maps.apple.com/?daddr=31+The+Broadway,+New+Haw,+Addlestone+KT15+3EU',
  orderUrl: 'https://3554.letsorder.uk/',
  social: {
    facebook: 'https://www.facebook.com/p/Raj-Durbar-New-Haw-61566555683834/',
    tiktok: 'https://www.tiktok.com/@raj.durbar.new.ha',
  },
} as const;

/** Kitchen's last orders, before closing (requirements 2.2). */
export const lastOrdersMins = 30;

export type NavItem = { href: string; label: string; phoneLabel: string };

export const nav: NavItem[] = [
  { href: '/menu', label: 'Menu', phoneLabel: 'Food menu' },
  { href: '/our-story', label: 'Our story', phoneLabel: 'Our story' },
  { href: '/find-us', label: 'Find us', phoneLabel: 'Find us & opening hours' },
];

export const bookHref = '/book';

/** Minutes after midnight. Day 0 = Sunday, matching Date.getDay(). */
export type DayHours = { open: number; close: number };

// Requirements 2.2. Bank holidays use that weekday's hours.
export const hoursByDay: Record<number, DayHours> = {
  0: { open: 17 * 60, close: 22 * 60 },
  1: { open: 17 * 60 + 30, close: 22 * 60 + 30 },
  2: { open: 17 * 60 + 30, close: 22 * 60 + 30 },
  3: { open: 17 * 60 + 30, close: 22 * 60 + 30 },
  4: { open: 17 * 60 + 30, close: 22 * 60 + 30 },
  5: { open: 17 * 60, close: 23 * 60 },
  6: { open: 17 * 60, close: 23 * 60 },
};

// Display order and grouping from the design.
export const openingHours = [
  { days: 'Fri & Sat', hours: '5–11 pm', dayNumbers: [5, 6] },
  { days: 'Sun', hours: '5–10 pm', dayNumbers: [0] },
  { days: 'Mon–Thu', hours: '5:30–10:30 pm', dayNumbers: [1, 2, 3, 4] },
] as const;

export const offerBar = {
  title: '10% off every collection order',
  subline: "Every day, no code needed · plus this week's eat-in deal",
};

export type Offer = {
  badge: string;
  title: string;
  body: string;
  style: 'accent' | 'outline';
};

// Fallback for the offers panel. The weekly eat-in deal only shows once the
// offers API supplies one (the design's copy is placeholder text).
export const offers: Offer[] = [
  {
    badge: 'Every day',
    title: '10% off every collection order',
    body: 'Order for collection and 10% comes off your bill. No code needed.',
    style: 'accent',
  },
];
