import { useCallback, useEffect, useId, useState, type FormEvent } from 'react';
import { formatDate, londonNow } from '../../lib/booking';
import { ApiError, type FieldErrors } from '../../lib/staffApi';
import { contentApi, moved, type Offer, type OfferInput, type OfferStyle } from '../../lib/contentApi';
import { Actions, Field, save } from './MenuAdmin';
import Modal from './Modal';
import { useNotice } from './useNotice';

type Props = { onSignedOut: (e: ApiError) => void };

/** Running now, starts later, or ended, by the UK date. */
function when(o: Offer, today: string): { label: string; live: boolean } {
  if (o.startsOn && o.startsOn > today) return { label: `Starts ${formatDate(o.startsOn)}`, live: false };
  if (o.endsOn && o.endsOn < today) return { label: `Ended ${formatDate(o.endsOn)}`, live: false };
  return { label: o.endsOn ? `On the website until ${formatDate(o.endsOn)}` : 'On the website', live: true };
}

/** Staff edit the offers panel (requirements.md 2.4). An offer shows only between its dates. */
export default function OffersAdmin({ onSignedOut }: Props) {
  const today = londonNow().date;
  const [offers, setOffers] = useState<Offer[] | null>(null);
  const [editing, setEditing] = useState<Offer | 'new' | null>(null);
  const [removing, setRemoving] = useState<Offer | null>(null);
  // True while a move runs. The move buttons wait, so that a move does not use an old order.
  const [moving, setMoving] = useState(false);
  const { notice, error, say, fail } = useNotice(onSignedOut);

  const load = useCallback(async () => {
    try {
      setOffers(await contentApi.offers());
    } catch (e) {
      fail(e);
    }
  }, [fail]);

  useEffect(() => {
    load();
  }, [load]);

  async function reorder(i: number, by: -1 | 1) {
    if (!offers) return;
    setMoving(true);
    try {
      setOffers(await contentApi.orderOffers(moved(offers, i, by).map((o) => o.id)));
      say(`${offers[i].title}: moved ${by < 0 ? 'up' : 'down'}.`);
    } catch (e) {
      fail(e);
      await load();
    } finally {
      setMoving(false);
    }
  }

  return (
    <main className="staff-main">
      <div className="staff-admin-head">
        <div>
          <h1>Offers</h1>
          <p className="staff-muted">The offers panel on the website, in this order. An offer shows only between its start and end dates.</p>
        </div>
        <button type="button" className="staff-btn staff-btn--accent" onClick={() => setEditing('new')}>
          + Add an offer
        </button>
      </div>
      {error && (
        <p className="staff-error staff-banner" role="alert">
          {error}
        </p>
      )}
      <p className="staff-flash" role="status">
        {notice}
      </p>

      {offers === null ? (
        error ? (
        <p className="staff-empty">
          <button type="button" className="staff-btn staff-btn--outline" onClick={() => load()}>
            Try again
          </button>
        </p>
      ) : (
        <p className="staff-wait">Loading offers…</p>
      )
      ) : offers.length === 0 ? (
        <p className="staff-empty">No offers.</p>
      ) : (
        offers.map((o, i) => {
          const w = when(o, today);
          return (
            <article key={o.id} className={`staff-dish${w.live ? '' : ' is-hidden'}`} aria-label={o.title}>
              <div className="staff-dish__info">
                <p className="staff-booking__who">
                  <span className="staff-badge">{o.badge}</span>
                  <strong>{o.title}</strong>
                  <span className={`staff-status ${w.live ? 'staff-status--confirmed' : 'staff-status--cancelled'}`}>{w.label}</span>
                </p>
                <p className="staff-muted">{o.body}</p>
                {o.terms && <p className="staff-muted">Terms: {o.terms}</p>}
              </div>
              <div className="staff-booking__actions">
                <button type="button" className="staff-btn staff-btn--ghost" aria-label={`Move ${o.title} up`} disabled={moving || i === 0} onClick={() => reorder(i, -1)}>
                  ↑
                </button>
                <button type="button" className="staff-btn staff-btn--ghost" aria-label={`Move ${o.title} down`} disabled={moving || i === offers.length - 1} onClick={() => reorder(i, 1)}>
                  ↓
                </button>
                <button type="button" className="staff-btn staff-btn--outline" onClick={() => setEditing(o)}>
                  Edit
                </button>
                <button type="button" className="staff-btn staff-btn--ghost" onClick={() => setRemoving(o)}>
                  Delete
                </button>
              </div>
            </article>
          );
        })
      )}

      {editing && (
        <OfferEditor
          offer={editing === 'new' ? null : editing}
          onClose={() => setEditing(null)}
          onSaved={async (o, added) => {
            setEditing(null);
            say(`${o.title}: ${added ? 'added at the end' : 'saved'}.`);
            await load();
          }}
          onSignedOut={onSignedOut}
        />
      )}
      {removing && (
        <Modal title="Delete this offer?" onClose={() => setRemoving(null)}>
          <p>
            <strong>{removing.title}</strong>
          </p>
          <p className="staff-muted">You cannot undo this. To end an offer, you can also set an end date.</p>
          <div className="staff-actions">
            <button
              type="button"
              className="staff-btn staff-btn--primary"
              onClick={async () => {
                const r = removing;
                setRemoving(null);
                try {
                  await contentApi.deleteOffer(r.id);
                  say(`${r.title}: deleted.`);
                } catch (e) {
                  fail(e);
                }
                await load();
              }}
            >
              Delete
            </button>
            <button type="button" className="staff-btn staff-btn--outline" onClick={() => setRemoving(null)}>
              Keep it
            </button>
          </div>
        </Modal>
      )}
    </main>
  );
}

function OfferEditor({ offer, onClose, onSaved, onSignedOut }: {
  offer: Offer | null;
  onClose: () => void;
  onSaved: (o: Offer, added: boolean) => void;
  onSignedOut: (e: ApiError) => void;
}) {
  const id = useId();
  const [form, setForm] = useState({
    badge: offer?.badge ?? '',
    title: offer?.title ?? '',
    body: offer?.body ?? '',
    style: (offer?.style ?? 'OUTLINE') as OfferStyle,
    terms: offer?.terms ?? '',
    startsOn: offer?.startsOn ?? '',
    endsOn: offer?.endsOn ?? '',
  });
  const [errors, setErrors] = useState<FieldErrors>({});
  const [formError, setFormError] = useState('');
  const [busy, setBusy] = useState(false);
  const set = (f: keyof typeof form) => (e: { target: { value: string } }) => setForm({ ...form, [f]: e.target.value });

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    const input: OfferInput = { ...form };
    const saved = await save(() => (offer ? contentApi.updateOffer(offer.id, input) : contentApi.addOffer(input)), setErrors, setFormError, onSignedOut);
    setBusy(false);
    if (saved) onSaved(saved, !offer);
  }

  return (
    <Modal title={offer ? 'Edit offer' : 'Add an offer'} onClose={onClose} wide>
      <form onSubmit={submit} noValidate className="staff-form">
        <div className="staff-row">
          <Field id={`${id}-badge`} label="Badge" error={errors.badge} hint="Short, for example: Every day, This week">
            <input id={`${id}-badge`} value={form.badge} onChange={set('badge')} />
          </Field>
          <Field id={`${id}-style`} label="Look" error={errors.style}>
            <select id={`${id}-style`} value={form.style} onChange={set('style')}>
              <option value="ACCENT">Gold (stands out)</option>
              <option value="OUTLINE">Outline</option>
            </select>
          </Field>
        </div>
        <Field id={`${id}-title`} label="Title" error={errors.title}>
          <input id={`${id}-title`} value={form.title} onChange={set('title')} />
        </Field>
        <Field id={`${id}-body`} label="Text" error={errors.body}>
          <textarea id={`${id}-body`} rows={3} value={form.body} onChange={set('body')} />
        </Field>
        <Field id={`${id}-terms`} label="Terms (optional)" error={errors.terms}>
          <input id={`${id}-terms`} value={form.terms} onChange={set('terms')} />
        </Field>
        <div className="staff-row">
          <Field id={`${id}-starts`} label="Starts (optional)" error={errors.startsOn} hint="Empty: shows now.">
            <input id={`${id}-starts`} type="date" value={form.startsOn} onChange={set('startsOn')} />
          </Field>
          <Field id={`${id}-ends`} label="Ends (optional)" error={errors.endsOn} hint="Empty: no end date.">
            <input id={`${id}-ends`} type="date" value={form.endsOn} onChange={set('endsOn')} />
          </Field>
        </div>
        <Actions busy={busy} formError={formError} saveLabel={offer ? 'Save changes' : 'Add offer'} onCancel={onClose} />
      </form>
    </Modal>
  );
}
