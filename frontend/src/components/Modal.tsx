import { useEffect, useId, useRef, type ReactNode } from 'react'

type Props = {
  title: string
  onClose: () => void
  children: ReactNode
  wide?: boolean
  role?: 'dialog' | 'alertdialog'
}

/** Native <dialog>: focus trap, Esc to close and a dimmed backdrop come for free. Mount it only while open. */
export default function Modal({ title, onClose, children, wide = false, role = 'dialog' }: Props) {
  const ref = useRef<HTMLDialogElement>(null)
  const titleId = useId()

  useEffect(() => {
    const d = ref.current
    if (d && !d.open) d.showModal()
  }, [])

  return (
    <dialog
      ref={ref}
      className={`app-modal${wide ? ' wide' : ''}`}
      role={role}
      aria-labelledby={titleId}
      onClose={onClose}
      onClick={e => { if (e.target === e.currentTarget) onClose() }}
    >
      <div className="app-modal-body">
        <div className="app-modal-head">
          <h2 id={titleId}>{title}</h2>
          <button type="button" className="app-modal-x" aria-label="Close" onClick={onClose}>×</button>
        </div>
        {children}
      </div>
    </dialog>
  )
}
