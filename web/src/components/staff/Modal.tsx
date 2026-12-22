import { useEffect, useRef, type ReactNode } from 'react';

type Props = { title: string; onClose: () => void; children: ReactNode; wide?: boolean };

/**
 * A native <dialog> opened with showModal(): it traps focus, closes on Esc and
 * makes the page behind it inert. Focus goes back to the opener on close.
 */
export default function Modal({ title, onClose, children, wide }: Props) {
  const ref = useRef<HTMLDialogElement>(null);

  useEffect(() => {
    const dialog = ref.current;
    if (!dialog) return;
    const opener = document.activeElement as HTMLElement | null;
    if (!dialog.open) dialog.showModal?.();
    return () => {
      if (dialog.open) dialog.close?.();
      opener?.focus?.();
    };
  }, []);

  return (
    <dialog
      ref={ref}
      className={`staff-modal${wide ? ' staff-modal--wide' : ''}`}
      aria-label={title}
      onCancel={(e) => {
        e.preventDefault();
        onClose();
      }}
    >
      <div className="staff-modal__head">
        <h2>{title}</h2>
        <button type="button" className="staff-btn staff-btn--ghost" onClick={onClose}>
          Close
        </button>
      </div>
      <div className="staff-modal__body">{children}</div>
    </dialog>
  );
}
