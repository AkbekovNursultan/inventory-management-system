import { Children, type ReactNode, useEffect, useId, useRef, useState } from 'react'

export function PageHeader({ title, description }: { title: string; description: string }) {
  return (
    <div className="page-header">
      <h1>{title}</h1>
      <p>{description}</p>
    </div>
  )
}

export function Card({ title, actions, children }: { title: string; actions?: ReactNode; children: ReactNode }) {
  const titleId = useId()
  return (
    <section className="card" aria-labelledby={titleId}>
      <div className="card-header">
        <h2 id={titleId}>{title}</h2>
        {actions && <div className="toolbar">{actions}</div>}
      </div>
      {children}
    </section>
  )
}

export function Alert({ message }: { message: string }) {
  const ref = useRef<HTMLParagraphElement>(null)
  // a failed row action far down a long list must still be noticed
  useEffect(() => { ref.current?.scrollIntoView({ block: 'nearest' }) }, [message])
  return message ? <p ref={ref} className="alert" role="alert">{message}</p> : null
}

export function Badge({ tone, children }: { tone: 'good' | 'warn' | 'neutral'; children: ReactNode }) {
  return <span className={`badge badge-${tone}`}>{children}</span>
}

interface TableProps {
  columns: (string | { label: string; numeric: true })[]
  loading: boolean
  empty: string
  children: ReactNode[]
}

/** A table that says when it is loading or empty. On narrow screens each row becomes a card. */
export function DataTable({ columns, loading, empty, children }: TableProps) {
  if (Children.count(children) === 0) {
    return <p className="placeholder">{loading ? 'Loading…' : empty}</p>
  }
  return (
    <div className="table-wrap">
      <table>
        <thead>
          <tr>
            {columns.map((column) => typeof column === 'string'
              ? <th key={column} scope="col">{column}</th>
              : <th key={column.label} scope="col" className="numeric">{column.label}</th>)}
          </tr>
        </thead>
        <tbody>{children}</tbody>
      </table>
    </div>
  )
}

export function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  useEffect(() => {
    const dialog = ref.current
    if (dialog && !dialog.open) dialog.showModal()
    return () => dialog?.close()
  }, [])
  return (
    <dialog ref={ref} aria-labelledby={titleId} onCancel={(e) => { e.preventDefault(); onClose() }}>
      <h2 id={titleId}>{title}</h2>
      {children}
    </dialog>
  )
}

interface ConfirmProps {
  title: string
  confirmLabel: string
  danger?: boolean
  busy: boolean
  onConfirm: () => void
  onCancel: () => void
  children: ReactNode
}

export function ConfirmDialog({ title, confirmLabel, danger, busy, onConfirm, onCancel, children }: ConfirmProps) {
  return (
    <Modal title={title} onClose={onCancel}>
      {children}
      <div className="form-actions">
        <button type="button" className="secondary" onClick={onCancel}>Cancel</button>
        <button type="button" id="confirm-action" className={danger ? 'danger' : undefined} disabled={busy}
          onClick={onConfirm}>{confirmLabel}</button>
      </div>
    </Modal>
  )
}

let show: (message: string) => void = () => {}
/** Confirms that a change was saved. Failures use Alert instead, which stays on screen. */
export const notify = (message: string) => show(message)

export function Toaster() {
  const [toast, setToast] = useState<{ message: string }>()
  useEffect(() => {
    show = (message) => setToast({ message })
    return () => { show = () => {} }
  }, [])
  useEffect(() => {
    if (!toast) return
    const timer = setTimeout(() => setToast(undefined), 4000)
    return () => clearTimeout(timer)
  }, [toast])
  // the live region stays mounted so screen readers announce what appears in it
  return <div className="toaster" role="status">{toast && <p>{toast.message}</p>}</div>
}
