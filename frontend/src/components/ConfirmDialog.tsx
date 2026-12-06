import type { ReactNode } from 'react'
import Modal from './Modal'

type Props = {
  title: string
  children: ReactNode
  confirmLabel?: string
  danger?: boolean
  busy?: boolean
  onConfirm: () => void
  onCancel: () => void
}

/** Reusable "are you sure?" step for destructive actions. */
export default function ConfirmDialog({
  title, children, confirmLabel = 'Confirm', danger = false, busy = false, onConfirm, onCancel,
}: Props) {
  return (
    <Modal title={title} onClose={onCancel} role="alertdialog">
      <div className="app-modal-text">{children}</div>
      <div className="app-modal-actions">
        <button type="button" className="btn-ghost-sm" onClick={onCancel}>Cancel</button>
        <button type="button" className={danger ? 'btn-danger' : 'primary-button'} disabled={busy} onClick={onConfirm}>
          {busy ? 'Please wait…' : confirmLabel}
        </button>
      </div>
    </Modal>
  )
}
