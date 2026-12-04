import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react'
import { ApiError, api, getErrorMessage } from '../api'
import { useAuth, type UserRole } from '../auth-context'

type Props = {
  open: boolean
  reason: string
  onClose: () => void
  onSuccess: () => void
}

export default function AuthModal({ open, reason, onClose, onSuccess }: Props) {
  const ref = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    const d = ref.current
    if (!d) return
    if (open && !d.open) d.showModal()
    if (!open && d.open) d.close()
  }, [open])

  return (
    <dialog
      ref={ref}
      className="modal"
      aria-labelledby="auth-title"
      onClose={() => { if (open) onClose() }}
      onClick={e => { if (e.target === e.currentTarget) onClose() }}
    >
      {open && <AuthForm reason={reason} onClose={onClose} onSuccess={onSuccess} />}
    </dialog>
  )
}

type FormProps = Omit<Props, 'open'>

function AuthForm({ reason, onClose, onSuccess }: FormProps) {
  const { login } = useAuth()
  const [mode, setMode] = useState<'login' | 'register'>('login')
  const [form, setForm] = useState({ name: '', email: '', password: '', confirm: '' })
  const [error, setError] = useState('')
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [info, setInfo] = useState('')
  const [loading, setLoading] = useState(false)
  const isLogin = mode === 'login'

  const set = (k: keyof typeof form) => (e: ChangeEvent<HTMLInputElement>) => {
    setForm({ ...form, [k]: e.target.value })
    if (fieldErrors[k]) {
      setFieldErrors(prev => {
        const next = { ...prev }
        delete next[k]
        return next
      })
    }
  }

  function switchMode() {
    setMode(isLogin ? 'register' : 'login')
    setError('')
    setFieldErrors({})
    setInfo('')
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setError('')
    setFieldErrors({})
    setInfo('')
    if (!isLogin) {
      if (form.name.trim().length < 2) return setError('Name must be 2-50 characters.')
      if (form.password.length < 8) return setError('Password must be at least 8 characters.')
      if (!/^(?=.*[A-Za-z])(?=.*\d).+$/.test(form.password)) {
        return setError('Password needs at least one letter and one number.')
      }
      if (form.password !== form.confirm) return setError('Passwords do not match.')
    }
    setLoading(true)
    try {
      if (isLogin) {
        const data = await api<{ token: string; refreshToken?: string; name: string; email: string; role?: UserRole }>('/auth/login', {
          method: 'POST',
          body: JSON.stringify({ email: form.email.trim(), password: form.password }),
        })
        login(data.token, { name: data.name, email: data.email, role: data.role }, data.refreshToken)
        onSuccess()
      } else {
        await api('/auth/register', {
          method: 'POST',
          body: JSON.stringify({ name: form.name.trim(), email: form.email.trim(), password: form.password }),
        })
        setMode('login')
        setForm({ ...form, password: '', confirm: '' })
        setInfo('Account created. Log in to continue.')
      }
    } catch (err) {
      if (err instanceof ApiError) {
        setFieldErrors(err.fieldErrors)
      }
      setError(getErrorMessage(err, 'Request failed'))
    } finally {
      setLoading(false)
    }
  }

  return (
    <>
      <div className="modal-band" aria-hidden="true" />
      <div className="modal-body">
        <button type="button" className="modal-close" aria-label="Close" onClick={onClose}>×</button>
        <h2 id="auth-title">{isLogin ? 'Log in' : 'Create account'}</h2>
        {reason && isLogin && <p className="modal-reason">{reason}</p>}

        <form className="form" onSubmit={onSubmit} key={mode}>
          {!isLogin && (
            <div className="field">
              <label htmlFor="name">Full name</label>
              <input id="name" autoComplete="name" required autoFocus value={form.name} onChange={set('name')} />
              {fieldErrors.name && <p className="field-error" role="alert">{fieldErrors.name}</p>}
            </div>
          )}
          <div className="field">
            <label htmlFor="email">Email</label>
            <input id="email" type="email" autoComplete="email" required autoFocus={isLogin}
              value={form.email} onChange={set('email')} />
            {fieldErrors.email && <p className="field-error" role="alert">{fieldErrors.email}</p>}
          </div>
          <div className="field">
            <label htmlFor="password">Password</label>
            <input id="password" type="password" required
              autoComplete={isLogin ? 'current-password' : 'new-password'}
              value={form.password} onChange={set('password')} />
            {!isLogin && <p className="hint">At least 8 characters, with a letter and a number.</p>}
            {fieldErrors.password && <p className="field-error" role="alert">{fieldErrors.password}</p>}
          </div>
          {!isLogin && (
            <div className="field">
              <label htmlFor="confirm">Confirm password</label>
              <input id="confirm" type="password" autoComplete="new-password" required
                value={form.confirm} onChange={set('confirm')} />
            </div>
          )}
          {info && <p className="notice ok" role="status">{info}</p>}
          {error && <p className="notice error" role="alert">{error}</p>}
          <button className="btn btn-block" disabled={loading}>
            {loading ? 'Please wait…' : isLogin ? 'Log in' : 'Create account'}
          </button>
        </form>

        <p className="modal-switch">
          {isLogin ? 'No account yet? ' : 'Already have an account? '}
          <button type="button" className="link-btn" onClick={switchMode}>
            {isLogin ? 'Create one' : 'Log in'}
          </button>
        </p>
      </div>
    </>
  )
}
