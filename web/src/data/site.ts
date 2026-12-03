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
  orderUrl: 'https://3554.letsorder.uk/',
} as const;

export type NavItem = { href: string; label: string; phoneLabel: string };

export const nav: NavItem[] = [
  { href: '/menu', label: 'Menu', phoneLabel: 'Food menu' },
  { href: '/our-story', label: 'Our story', phoneLabel: 'Our story' },
  { href: '/find-us', label: 'Find us', phoneLabel: 'Find us & opening hours' },
];

export const bookHref = '/book';

// Day 0 = Sunday, matching Date.getDay().
export const openingHours = [
  { days: 'Fri & Sat', hours: '5–11 pm', dayNumbers: [5, 6] },
  { days: 'Sun', hours: '5–10 pm', dayNumbers: [0] },
  { days: 'Mon–Thu', hours: '5:30–10:30 pm', dayNumbers: [1, 2, 3, 4] },
] as const;

export function hoursForDay(day: number): string {
  return openingHours.find((h) => (h.dayNumbers as readonly number[]).includes(day))?.hours ?? '';
}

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
