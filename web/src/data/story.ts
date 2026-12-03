// Copy for the Our story page. The design has placeholder text for most of
// it; anything left as null/empty here is not shown, so the page never
// publishes "[NAME]"-style placeholders. Fill these in with real copy.

export type Person = { name: string; role: string; line?: string };
export type StoryPromise = { title: string; text: string };

export const story = {
  /** Hero intro, 1–2 sentences on who you are. Falls back to the home page line. */
  intro: "We're a family from Nepal, and where we come from, a meal is always for sharing. Raj Durbar is our table on The Broadway, New Haw, and you're welcome at it." as
    | string
    | null,

  /** "How it began": where the family comes from, why you opened, what a visit feels like. */
  howItBegan: [
    'Our family comes from Nepal. Sharing a meal with family, friends and guests is deeply rooted in our tradition: food is how we welcome people, and how we bring them together.',
    "We opened Raj Durbar because of that love of food, and to bring people together around it. Our kitchen cooks the Nepali dishes we grew up with alongside India's classics, so there's something for everyone at the table.",
    'When you visit, we want it to feel like a home away from home: a warm welcome, good food, and time to enjoy it together.',
  ] as string[],

  /** Founder quote for the "How it began" band. */
  quote: null as { text: string; by: string } | null,

  kitchens: [
    {
      title: 'From India',
      text: 'Breads and kebabs from the clay tandoor, slow-cooked curries and rich, creamy sauces.',
      short: 'Tandoor breads and kebabs, slow-cooked curries and rich sauces.',
      photoAlt: 'The tandoor',
    },
    {
      title: 'From Nepal',
      text: 'Hand-made momo, smoky grilled meats and dal bhat, the everyday comfort food of the Himalayas.',
      short: 'Hand-made momo, smoky grilled meats and dal bhat.',
      photoAlt: 'Momo being made by hand',
    },
  ],

  /** "The people behind the food": up to three people. */
  people: [{ name: 'Shiva Kandel', role: 'Founder' }] as Person[],

  /** "What we promise": titles from the design, text to confirm. */
  promises: [] as StoryPromise[],
};

export const defaultIntro =
  'Slow-cooked curries, tandoor breads and hand-made Himalayan momo, served by candlelight on The Broadway, New Haw.';
