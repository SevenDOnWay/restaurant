import { useState, type FormEvent } from 'react'
import { ApiError } from '../../api'
import { createStaff, STAFF_ROLES, type StaffRole } from '../../services/userAdminService'
import Modal from '../Modal'

type Props = { onClose: () => void; onSaved: (name: string) => void }

export default function StaffForm({ onClose, onSaved }: Props) {
  const [values, setValues] = useState({ name: '', email: '', password: '', role: 'CASHIER' as StaffRole })
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})

  const set = <K extends keyof typeof values>(key: K, value: (typeof values)[K]) =>
    setValues(v => ({ ...v, [key]: value }))

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError('')
    setFieldErrors({})
    try {
      await createStaff({ ...values, name: values.name.trim(), email: values.email.trim() })
      onSaved(values.name.trim())
    } catch (err) {
      setError((err as Error).message)
      if (err instanceof ApiError) setFieldErrors(err.fieldErrors)
    } finally {
      setBusy(false)
    }
  }

  const fieldError = (key: string) =>
    fieldErrors[key] ? <small className="field-error" role="alert">{fieldErrors[key]}</small> : null

  return (
    <Modal title="Create staff account" onClose={onClose}>
      <form className="app-form" onSubmit={submit}>
        {error && Object.keys(fieldErrors).length === 0 && <p className="form-error" role="alert">{error}</p>}
        <div className="app-form-grid">
          <label>Full name
            <input required maxLength={100} value={values.name} onChange={e => set('name', e.target.value)} />
            {fieldError('name')}
          </label>
          <label>Email
            <input type="email" required maxLength={120} autoComplete="off" value={values.email}
              onChange={e => set('email', e.target.value)} />
            {fieldError('email')}
          </label>
          <label>Temporary password
            <input type="password" required minLength={8} maxLength={72} autoComplete="new-password"
              value={values.password} onChange={e => set('password', e.target.value)} />
            {fieldError('password')}
          </label>
          <label>Role
            <select value={values.role} onChange={e => set('role', e.target.value as StaffRole)}>
              {STAFF_ROLES.map(r => <option key={r}>{r}</option>)}
            </select>
            {fieldError('role')}
          </label>
        </div>
        <div className="app-modal-actions">
          <button type="button" className="btn-ghost-sm" onClick={onClose}>Cancel</button>
          <button className="primary-button" disabled={busy}>{busy ? 'Creating…' : 'Create account'}</button>
        </div>
      </form>
    </Modal>
  )
}
