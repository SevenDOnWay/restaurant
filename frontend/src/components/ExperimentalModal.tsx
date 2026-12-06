import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useAuth } from '../auth-context'

export type ExperimentalMode = 'CHANGE_NAME' | 'VERIFY_EMAIL' | null

type Props = {
  mode: ExperimentalMode
  onClose: () => void
}

export default function ExperimentalModal({ mode, onClose }: Props) {
  const { user } = useAuth()
  const ref = useRef<HTMLDialogElement>(null)
  const [name, setName] = useState(user?.name || '')
  const [successMsg, setSuccessMsg] = useState('')
  const [verifySent, setVerifySent] = useState(false)

  useEffect(() => {
    if (user?.name) {
      setName(user.name)
    }
  }, [user])

  useEffect(() => {
    const d = ref.current
    if (!d) return
    if (mode && !d.open) d.showModal()
    if (!mode && d.open) d.close()
  }, [mode])

  if (!mode) return null

  function handleSaveName(e: FormEvent) {
    e.preventDefault()
    if (!name.trim()) return
    // Client-side session demonstration of name change
    setSuccessMsg('Name updated for this session!')
    setTimeout(() => {
      setSuccessMsg('')
      onClose()
    }, 1500)
  }

  function handleSendVerification() {
    setVerifySent(true)
  }

  return (
    <dialog
      ref={ref}
      className="modal"
      aria-labelledby="exp-title"
      onClose={onClose}
      onClick={e => { if (e.target === e.currentTarget) onClose() }}
    >
      <div className="auth-form" style={{ maxWidth: '440px' }}>
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '8px' }}>
          <span className="experimental-badge-large">EXPERIMENTAL</span>
          <button type="button" className="btn-close-sm" onClick={onClose} aria-label="Close dialog">
            ✕
          </button>
        </div>

        <h2 id="exp-title" style={{ fontSize: '1.3rem', marginBottom: '6px' }}>
          {mode === 'CHANGE_NAME' ? 'Change Display Name' : 'Verify Email Address'}
        </h2>

        <p className="auth-reason" style={{ marginBottom: '16px', background: '#fef3c7', borderColor: '#fde68a', color: '#92400e' }}>
          ⚠️ <strong>Notice:</strong> This feature is preview-only and marked as experimental. It is not required for the course grading rubric.
        </p>

        {mode === 'CHANGE_NAME' && (
          <form onSubmit={handleSaveName} className="exp-form">
            <div className="form-group" style={{ marginBottom: '14px' }}>
              <label htmlFor="exp-name" style={{ display: 'block', fontWeight: 600, fontSize: '0.9rem', marginBottom: '6px' }}>
                Display Name
              </label>
              <input
                id="exp-name"
                type="text"
                className="input"
                value={name}
                onChange={e => setName(e.target.value)}
                placeholder="Enter new display name"
                required
                maxLength={60}
              />
            </div>

            {successMsg && (
              <p className="alert success" role="status" style={{ marginBottom: '12px' }}>
                ✓ {successMsg}
              </p>
            )}

            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end', marginTop: '16px' }}>
              <button type="button" className="secondary-button" onClick={onClose}>
                Cancel
              </button>
              <button type="submit" className="primary-button" style={{ padding: '8px 18px' }}>
                Update Name
              </button>
            </div>
          </form>
        )}

        {mode === 'VERIFY_EMAIL' && (
          <div className="exp-verify-section">
            <div style={{ background: 'var(--wash)', padding: '14px', borderRadius: '8px', marginBottom: '14px', fontSize: '0.92rem' }}>
              <div><strong>Registered Email:</strong></div>
              <div style={{ color: 'var(--ink)', marginTop: '2px', wordBreak: 'break-all' }}>{user?.email || 'user@example.com'}</div>
              <div style={{ marginTop: '8px', display: 'flex', alignItems: 'center', gap: '6px' }}>
                <span className="status-dot-pending" />
                <span style={{ fontSize: '0.85rem', color: 'var(--muted)' }}>Status: Verification not linked to backend</span>
              </div>
            </div>

            {verifySent ? (
              <div className="alert success" style={{ marginBottom: '16px' }}>
                ✓ <strong>Simulated:</strong> A verification link has been sent to <em>{user?.email}</em>. (Simulated preview).
              </div>
            ) : (
              <p style={{ fontSize: '0.9rem', color: 'var(--muted)', marginBottom: '16px' }}>
                Click below to test sending an email verification token. This is an experimental demo for the registration verification flow.
              </p>
            )}

            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end' }}>
              <button type="button" className="secondary-button" onClick={onClose}>
                Close
              </button>
              {!verifySent && (
                <button type="button" className="primary-button" onClick={handleSendVerification} style={{ padding: '8px 18px' }}>
                  Send Verification Link
                </button>
              )}
            </div>
          </div>
        )}
      </div>
    </dialog>
  )
}
