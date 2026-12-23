import { useCallback, useEffect, useId, useState, type FormEvent } from 'react';
import { ApiError, GENERIC, type FieldErrors } from '../../lib/staffApi';
import {
  SPICE_LABEL,
  contentApi,
  moved,
  type ItemInput,
  type MenuItem,
  type MenuSection,
  type SectionInput,
  type Spice,
} from '../../lib/contentApi';
import Modal from './Modal';
import { useNotice } from './useNotice';

type Props = { onSignedOut: (e: ApiError) => void };

type Editing =
  | { kind: 'section'; section: MenuSection | null }
  | { kind: 'item'; item: MenuItem | null; sectionId: string };

/**
 * Staff edit the menu (requirements.md 2.4): sections, dishes, prices, spice,
 * chef's picks, allergens, show/hide and order. The public menu shows changes at once.
 */
export default function MenuAdmin({ onSignedOut }: Props) {
  const [sections, setSections] = useState<MenuSection[] | null>(null);
  const [search, setSearch] = useState('');
  const [editing, setEditing] = useState<Editing | null>(null);
  const [removing, setRemoving] = useState<{ kind: 'section'; section: MenuSection } | { kind: 'item'; item: MenuItem } | null>(null);
  // True while a change runs. The move buttons wait, so that a move does not use an old order.
  const [busy, setBusy] = useState(false);
  const { notice, error, say, fail } = useNotice(onSignedOut);

  const load = useCallback(async () => {
    try {
      setSections(await contentApi.menu());
    } catch (e) {
      fail(e);
    }
  }, [fail]);

  useEffect(() => {
    load();
  }, [load]);

  /** Runs a change, shows the result, and loads the menu again on failure. */
  async function run(change: () => Promise<unknown>, done: string) {
    setBusy(true);
    try {
      await change();
      say(done);
      await load();
    } catch (e) {
      await load();
      fail(e);
    } finally {
      setBusy(false);
    }
  }

  const replaceItem = (item: MenuItem) =>
    setSections((list) =>
      list?.map((s) => (s.id === item.sectionId ? { ...s, items: s.items.map((i) => (i.id === item.id ? item : i)) } : s)) ?? null,
    );

  async function toggleVisible(item: MenuItem) {
    try {
      replaceItem(await contentApi.updateItem(item.id, { visible: !item.visible }));
      say(`${item.name}: ${item.visible ? 'hidden from the menu' : 'back on the menu'}.`);
    } catch (e) {
      fail(e);
    }
  }

  const q = search.trim().toLowerCase();
  const shown = (sections ?? []).map((s) => ({
    ...s,
    items: q ? s.items.filter((i) => i.name.toLowerCase().includes(q) || (i.description ?? '').toLowerCase().includes(q)) : s.items,
  }));
  const dishes = (sections ?? []).reduce((n, s) => n + s.items.length, 0);
  const hidden = (sections ?? []).reduce((n, s) => n + s.items.filter((i) => !i.visible).length, 0);

  return (
    <main className="staff-main">
      <div className="staff-admin-head">
        <div>
          <h1>Menu</h1>
          <p className="staff-muted">
            {sections ? `${sections.length} sections, ${dishes} dishes${hidden ? `, ${hidden} hidden` : ''}.` : 'Loading…'} Changes show on the
            website at once.
          </p>
        </div>
        <button type="button" className="staff-btn staff-btn--accent" onClick={() => setEditing({ kind: 'section', section: null })}>
          + Add a section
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
      <label className="staff-search staff-search--wide">
        <span>Find a dish</span>
        <input type="search" placeholder="Name or description" value={search} onChange={(e) => setSearch(e.target.value)} />
      </label>

      {sections === null ? (
        error ? (
        <p className="staff-empty">
          <button type="button" className="staff-btn staff-btn--outline" onClick={() => load()}>
            Try again
          </button>
        </p>
      ) : (
        <p className="staff-wait">Loading the menu…</p>
      )
      ) : (
        shown.map((s, si) =>
          q && s.items.length === 0 ? null : (
            <section key={s.id} className="staff-menu-section" aria-labelledby={`sec-${s.id}`}>
              <div className="staff-menu-section__head">
                <div>
                  <h2 id={`sec-${s.id}`}>{s.name}</h2>
                  <p className="staff-muted">
                    Short label: {s.shortLabel}
                    {s.prices && ` · Price line: ${s.prices}`}
                  </p>
                </div>
                <div className="staff-booking__actions">
                  {!q && (
                    <>
                      <button type="button" className="staff-btn staff-btn--ghost" aria-label={`Move ${s.name} up`} disabled={busy || si === 0}
                        onClick={() => run(() => contentApi.orderSections(moved(sections, si, -1).map((x) => x.id)), `${s.name}: moved up.`)}>
                        ↑
                      </button>
                      <button type="button" className="staff-btn staff-btn--ghost" aria-label={`Move ${s.name} down`} disabled={busy || si === sections.length - 1}
                        onClick={() => run(() => contentApi.orderSections(moved(sections, si, 1).map((x) => x.id)), `${s.name}: moved down.`)}>
                        ↓
                      </button>
                    </>
                  )}
                  <button type="button" className="staff-btn staff-btn--outline" onClick={() => setEditing({ kind: 'section', section: sections[si] })}>
                    Edit section
                  </button>
                  <button type="button" className="staff-btn staff-btn--primary" onClick={() => setEditing({ kind: 'item', item: null, sectionId: s.id })}>
                    + Add a dish
                  </button>
                  {sections[si].items.length === 0 && (
                    <button type="button" className="staff-btn staff-btn--ghost" onClick={() => setRemoving({ kind: 'section', section: s })}>
                      Delete section
                    </button>
                  )}
                </div>
              </div>
              {s.items.length === 0 ? (
                <p className="staff-empty">No dishes in this section.</p>
              ) : (
                s.items.map((item) => {
                  const ii = sections[si].items.findIndex((x) => x.id === item.id);
                  return (
                    <article key={item.id} className={`staff-dish${item.visible ? '' : ' is-hidden'}`} aria-label={item.name}>
                      <div className="staff-dish__info">
                        <p className="staff-booking__who">
                          <strong>{item.name}</strong>
                          {item.price && <span className="staff-guests">£{item.price}</span>}
                          {item.spice && <span className="staff-flag">{SPICE_LABEL[item.spice]}</span>}
                          {item.chefsPick && <span className="staff-badge">Chef's pick</span>}
                          {!item.visible && <span className="staff-status staff-status--cancelled">Hidden</span>}
                        </p>
                        {item.description && <p className="staff-muted">{item.description}</p>}
                      </div>
                      <div className="staff-booking__actions">
                        {!q && (
                          <>
                            <button type="button" className="staff-btn staff-btn--ghost" aria-label={`Move ${item.name} up`} disabled={busy || ii === 0}
                              onClick={() => run(() => contentApi.orderItems(s.id, moved(sections[si].items, ii, -1).map((x) => x.id)), `${item.name}: moved up.`)}>
                              ↑
                            </button>
                            <button type="button" className="staff-btn staff-btn--ghost" aria-label={`Move ${item.name} down`} disabled={busy || ii === sections[si].items.length - 1}
                              onClick={() => run(() => contentApi.orderItems(s.id, moved(sections[si].items, ii, 1).map((x) => x.id)), `${item.name}: moved down.`)}>
                              ↓
                            </button>
                          </>
                        )}
                        <button type="button" className="staff-btn staff-btn--outline" onClick={() => toggleVisible(item)}>
                          {item.visible ? 'Hide' : 'Show'}
                        </button>
                        <button type="button" className="staff-btn staff-btn--outline" onClick={() => setEditing({ kind: 'item', item, sectionId: item.sectionId })}>
                          Edit
                        </button>
                      </div>
                    </article>
                  );
                })
              )}
            </section>
          ),
        )
      )}

      {editing?.kind === 'section' && (
        <SectionEditor
          section={editing.section}
          onClose={() => setEditing(null)}
          onSaved={async (s, added) => {
            setEditing(null);
            say(`${s.name}: ${added ? 'added at the end of the menu' : 'saved'}.`);
            await load();
          }}
          onSignedOut={onSignedOut}
        />
      )}
      {editing?.kind === 'item' && sections && (
        <ItemEditor
          item={editing.item}
          sectionId={editing.sectionId}
          sections={sections}
          onClose={() => setEditing(null)}
          onSaved={async (i, added) => {
            setEditing(null);
            say(`${i.name}: ${added ? 'added' : 'saved'}.`);
            await load();
          }}
          onDelete={(item) => {
            setEditing(null);
            setRemoving({ kind: 'item', item });
          }}
          onSignedOut={onSignedOut}
        />
      )}
      {removing && (
        <Modal title={removing.kind === 'section' ? 'Delete this section?' : 'Delete this dish?'} onClose={() => setRemoving(null)}>
          <p>
            <strong>{removing.kind === 'section' ? removing.section.name : removing.item.name}</strong>
          </p>
          <p className="staff-muted">
            {removing.kind === 'item'
              ? 'You cannot undo this. To take a dish off the menu for a time, use Hide.'
              : 'You cannot undo this.'}
          </p>
          <div className="staff-actions">
            <button
              type="button"
              className="staff-btn staff-btn--primary"
              onClick={() => {
                const r = removing;
                setRemoving(null);
                run(
                  () => (r.kind === 'section' ? contentApi.deleteSection(r.section.id) : contentApi.deleteItem(r.item.id)),
                  `${r.kind === 'section' ? r.section.name : r.item.name}: deleted.`,
                );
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

type FormErrors = FieldErrors;

/** Shared save logic: field errors go next to the fields, other errors above the buttons. */
export async function save<T>(
  action: () => Promise<T>,
  setErrors: (e: FormErrors) => void,
  setFormError: (s: string) => void,
  onSignedOut: (e: ApiError) => void,
): Promise<T | null> {
  setErrors({});
  setFormError('');
  try {
    return await action();
  } catch (e) {
    const err = e instanceof ApiError ? e : new ApiError(0, GENERIC);
    if (err.status === 401) onSignedOut(err);
    else if (Object.keys(err.fieldErrors).length) setErrors(err.fieldErrors);
    else setFormError(err.message);
    return null;
  }
}

function SectionEditor({ section, onClose, onSaved, onSignedOut }: {
  section: MenuSection | null;
  onClose: () => void;
  onSaved: (s: MenuSection, added: boolean) => void;
  onSignedOut: (e: ApiError) => void;
}) {
  const id = useId();
  const [form, setForm] = useState({
    name: section?.name ?? '',
    shortLabel: section?.shortLabel ?? '',
    blurb: section?.blurb ?? '',
    prices: section?.prices ?? '',
  });
  const [errors, setErrors] = useState<FormErrors>({});
  const [formError, setFormError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    const input: SectionInput = { name: form.name, shortLabel: form.shortLabel || (section ? '' : form.name), blurb: form.blurb, prices: form.prices };
    const saved = await save(() => (section ? contentApi.updateSection(section.id, input) : contentApi.addSection(input)), setErrors, setFormError, onSignedOut);
    setBusy(false);
    if (saved) onSaved(saved, !section);
  }

  return (
    <Modal title={section ? 'Edit section' : 'Add a section'} onClose={onClose} wide>
      <form onSubmit={submit} noValidate className="staff-form">
        <Field id={`${id}-name`} label="Name" error={errors.name}>
          <input id={`${id}-name`} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
        </Field>
        <Field id={`${id}-short`} label="Short label (for the buttons at the top of the menu)" error={errors.shortLabel} hint={section ? undefined : 'Empty: the name is used.'}>
          <input id={`${id}-short`} value={form.shortLabel} onChange={(e) => setForm({ ...form, shortLabel: e.target.value })} />
        </Field>
        <Field id={`${id}-blurb`} label="Text under the section name (optional)" error={errors.blurb}>
          <textarea id={`${id}-blurb`} rows={2} value={form.blurb} onChange={(e) => setForm({ ...form, blurb: e.target.value })} />
        </Field>
        <Field id={`${id}-prices`} label="Price line (optional)" error={errors.prices} hint="For example: Vegetable £8.95 · Chicken £10.95. Dishes with no price use this line.">
          <input id={`${id}-prices`} value={form.prices} onChange={(e) => setForm({ ...form, prices: e.target.value })} />
        </Field>
        <Actions busy={busy} formError={formError} saveLabel={section ? 'Save changes' : 'Add section'} onCancel={onClose} />
      </form>
    </Modal>
  );
}

function ItemEditor({ item, sectionId, sections, onClose, onSaved, onDelete, onSignedOut }: {
  item: MenuItem | null;
  sectionId: string;
  sections: MenuSection[];
  onClose: () => void;
  onSaved: (i: MenuItem, added: boolean) => void;
  onDelete: (i: MenuItem) => void;
  onSignedOut: (e: ApiError) => void;
}) {
  const id = useId();
  const [form, setForm] = useState({
    sectionId: item?.sectionId ?? sectionId,
    name: item?.name ?? '',
    description: item?.description ?? '',
    price: item?.price ?? '',
    spice: (item?.spice ?? '') as Spice | '',
    chefsPick: item?.chefsPick ?? false,
    allergens: item?.allergens ?? 'Ask staff about allergens',
    visible: item?.visible ?? true,
  });
  const [errors, setErrors] = useState<FormErrors>({});
  const [formError, setFormError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    const input: ItemInput = { ...form };
    const saved = await save(() => (item ? contentApi.updateItem(item.id, input) : contentApi.addItem(input)), setErrors, setFormError, onSignedOut);
    setBusy(false);
    if (saved) onSaved(saved, !item);
  }

  return (
    <Modal title={item ? 'Edit dish' : 'Add a dish'} onClose={onClose} wide>
      <form onSubmit={submit} noValidate className="staff-form">
        <div className="staff-row">
          <Field id={`${id}-name`} label="Name" error={errors.name}>
            <input id={`${id}-name`} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
          </Field>
          <Field id={`${id}-section`} label="Section" error={errors.sectionId}>
            <select id={`${id}-section`} value={form.sectionId} onChange={(e) => setForm({ ...form, sectionId: e.target.value })}>
              {sections.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </select>
          </Field>
        </div>
        <Field id={`${id}-desc`} label="Description (optional)" error={errors.description}>
          <textarea id={`${id}-desc`} rows={2} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
        </Field>
        <div className="staff-row">
          <Field id={`${id}-price`} label="Price in £ (optional)" error={errors.price} hint="For example 12.50. Empty: the price line of the section applies.">
            <input id={`${id}-price`} inputMode="decimal" value={form.price} onChange={(e) => setForm({ ...form, price: e.target.value })} />
          </Field>
          <Field id={`${id}-spice`} label="Spice" error={errors.spice}>
            <select id={`${id}-spice`} value={form.spice} onChange={(e) => setForm({ ...form, spice: e.target.value as Spice | '' })}>
              <option value="">Not spicy</option>
              <option value="MEDIUM">Medium</option>
              <option value="HOT">Hot</option>
              <option value="VERY_HOT">Very hot</option>
            </select>
          </Field>
        </div>
        <Field id={`${id}-allergens`} label="Allergen information" error={errors.allergens}>
          <input id={`${id}-allergens`} value={form.allergens} onChange={(e) => setForm({ ...form, allergens: e.target.value })} />
        </Field>
        <div className="staff-checks">
          <label>
            <input type="checkbox" checked={form.chefsPick} onChange={(e) => setForm({ ...form, chefsPick: e.target.checked })} /> Chef's pick
          </label>
          <label>
            <input type="checkbox" checked={form.visible} onChange={(e) => setForm({ ...form, visible: e.target.checked })} /> Show on the menu
          </label>
        </div>
        <Actions busy={busy} formError={formError} saveLabel={item ? 'Save changes' : 'Add dish'} onCancel={onClose}>
          {item && (
            <button type="button" className="staff-btn staff-btn--ghost" onClick={() => onDelete(item)}>
              Delete dish
            </button>
          )}
        </Actions>
      </form>
    </Modal>
  );
}

export function Field({ id, label, error, hint, children }: { id: string; label: string; error?: string; hint?: string; children: React.ReactNode }) {
  return (
    <div className="staff-field" data-invalid={error ? 'true' : undefined}>
      <label htmlFor={id} className="staff-label">
        {label}
      </label>
      {children}
      {hint && !error && <p className="staff-muted">{hint}</p>}
      {error && (
        <p className="staff-error" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}

export function Actions({ busy, formError, saveLabel, onCancel, children }: {
  busy: boolean;
  formError: string;
  saveLabel: string;
  onCancel: () => void;
  children?: React.ReactNode;
}) {
  return (
    <>
      {formError && (
        <p className="staff-error" role="alert">
          {formError}
        </p>
      )}
      <div className="staff-actions">
        <button type="submit" className="staff-btn staff-btn--primary" disabled={busy}>
          {busy ? 'Saving…' : saveLabel}
        </button>
        <button type="button" className="staff-btn staff-btn--outline" onClick={onCancel}>
          Cancel
        </button>
        {children}
      </div>
    </>
  );
}
