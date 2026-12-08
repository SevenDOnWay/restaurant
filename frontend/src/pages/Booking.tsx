import { useState, useEffect, type FormEvent } from 'react'
import { ApiError, api, getErrorMessage } from '../api'
import { useAuth } from '../auth-context'
import '../styles/booking.css'

type Props = { openAuth: (reason: string, after?: () => void) => void }

type BookingForm = {
  customerName: string
  date: string
  time: string
  guests: number
  area: string
  phone: string
  email: string
  note: string
}

type BookingResult = {
  id: number
  reservationCode: string
  type: string
  customerName: string
  date: string
  time: string
  guests: number
  area: string
  tableNumber: string | null
  phone: string
  note: string | null
  status: string
  createdAt: string
}

const LUNCH = ['11:00', '11:30', '12:00', '12:30', '13:00', '13:30']
const DINNER = ['17:30', '18:00', '18:30', '19:00', '19:30', '20:00', '20:30']
const AREAS = ['Indoor', 'Outdoor', 'Private room']

const isoLocal = (d: Date) => d.toLocaleDateString('en-CA') // YYYY-MM-DD, local time
const minutes = (t: string) => Number(t.slice(0, 2)) * 60 + Number(t.slice(3))

export default function Booking({ openAuth }: Props) {
  const { user } = useAuth()

  const [days] = useState(() =>
    Array.from({ length: 7 }, (_, i) => {
      const d = new Date()
      d.setDate(d.getDate() + i)
      return {
        iso: isoLocal(d),
        label: i === 0 ? 'Today' : i === 1 ? 'Tomorrow' : d.toLocaleDateString('en-GB', { weekday: 'short' }),
        num: d.getDate(),
      }
    }),
  )
  const [nowMin] = useState(() => {
    const n = new Date()
    return n.getHours() * 60 + n.getMinutes()
  })
  const today = days[0].iso

  const [form, setForm] = useState<BookingForm>({
    customerName: user?.name || '',
    date: today,
    time: '',
    guests: 2,
    area: 'Anywhere',
    phone: '',
    email: '',
    note: '',
  })
  const [result, setResult] = useState<BookingResult | null>(null)
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [loading, setLoading] = useState(false)
  const [done, setDone] = useState(false)

  // Pre-fill user name once logged in
  useEffect(() => {
    if (user?.name && !form.customerName) {
      setForm(f => ({ ...f, customerName: user.name }))
    }
  }, [user?.name, form.customerName])

  // A slot is unavailable if it starts within 30 minutes (or already passed) today.
  const isPast = (date: string, time: string) => date === today && minutes(time) < nowMin + 30

  function update(patch: Partial<BookingForm>) {
    setDone(false)
    setMsg(null)
    setFieldErrors(prev => {
      const next = { ...prev }
      for (const k of Object.keys(patch)) delete next[k]
      return next
    })
    setForm(f => ({ ...f, ...patch }))
  }

  function setDate(date: string) {
    update({ date, time: form.time && isPast(date, form.time) ? '' : form.time })
  }

  function resetForm() {
    setDone(false)
    setResult(null)
    setMsg(null)
    setFieldErrors({})
    setForm({
      customerName: user?.name || '',
      date: today,
      time: '',
      guests: 2,
      area: 'Anywhere',
      phone: '',
      email: '',
      note: '',
    })
  }

  async function submit(data: BookingForm) {
    setLoading(true)
    setMsg(null)
    setFieldErrors({})

    const cleanedPhone = data.phone.trim().replaceAll(/[\s\-()]/g, '')
    if (!cleanedPhone || !/^\+?[0-9]{9,14}$/.test(cleanedPhone)) {
      setMsg({ ok: false, text: 'Please enter a valid phone number (9-14 digits, e.g. 0912345678).' })
      setLoading(false)
      return
    }

    try {
      const res = await api<BookingResult>('/bookings', {
        method: 'POST',
        body: JSON.stringify({
          customerName: data.customerName.trim() || user?.name || 'Guest',
          date: data.date,
          time: data.time,
          guests: data.guests,
          area: data.area,
          phone: cleanedPhone,
          // Logged-in users get the mail at their account address; guests may add one.
          email: user ? undefined : data.email.trim() || undefined,
          note: data.note.trim() || undefined,
        }),
      })
      setResult(res)
      setDone(true)
      setMsg({
        ok: true,
        text: `Table booked successfully! Confirmation code: ${res.reservationCode}`,
      })
    } catch (err) {
      if (err instanceof ApiError) {
        setFieldErrors(err.fieldErrors)
      }
      setMsg({ ok: false, text: getErrorMessage(err, 'Could not complete booking') })
    } finally {
      setLoading(false)
    }
  }

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    const data = form
    if (!user) {
      // Keep the choices; finish the booking automatically once the user logs in.
      openAuth('Log in to confirm your table. Your choices are saved.', () => submit(data))
      return
    }
    submit(data)
  }

  const prettyDate = form.date
    ? new Date(`${form.date}T00:00`).toLocaleDateString('en-GB', {
        weekday: 'long',
        day: 'numeric',
        month: 'long',
      })
    : 'Choose a date'

  const slotGroup = (title: string, list: string[]) => (
    <div className="slot-group">
      <p className="slot-group-title">{title}</p>
      <div className="chips">
        {list.map(t => {
          const past = isPast(form.date, t)
          return (
            <label className={`chip${past ? ' disabled' : ''}`} key={t}>
              <input
                type="radio"
                name="time"
                value={t}
                required
                disabled={past}
                checked={form.time === t}
                onChange={() => update({ time: t })}
              />
              <span>{t}</span>
            </label>
          )
        })}
      </div>
    </div>
  )

  return (
    <div className="page">
      <header className="page-head">
        <h1>Book a table</h1>
        <p>Choose when, how many, and where you'd like to sit.</p>
      </header>

      <div className="booking">
        <form className="form" onSubmit={onSubmit}>
          <fieldset className="field">
            <legend>Date</legend>
            <div className="chips">
              {days.map(d => (
                <label className="chip chip-date" key={d.iso}>
                  <input
                    type="radio"
                    name="date"
                    value={d.iso}
                    checked={form.date === d.iso}
                    onChange={() => setDate(d.iso)}
                  />
                  <span>
                    <small>{d.label}</small>
                    <b>{d.num}</b>
                  </span>
                </label>
              ))}
            </div>
            <label className="inline-field">
              <span>Another date</span>
              <input
                type="date"
                min={today}
                required
                value={form.date}
                onChange={e => e.target.value && setDate(e.target.value)}
              />
            </label>
            {fieldErrors.date && <p className="field-error" role="alert">{fieldErrors.date}</p>}
          </fieldset>

          <fieldset className="field">
            <legend>Time</legend>
            {slotGroup('Lunch', LUNCH)}
            {slotGroup('Dinner', DINNER)}
            {form.date === today && <p className="hint">Past times are greyed out.</p>}
            {fieldErrors.time && <p className="field-error" role="alert">{fieldErrors.time}</p>}
          </fieldset>

          <fieldset className="field">
            <legend>Guests</legend>
            <div className="stepper">
              <button
                type="button"
                aria-label="Fewer guests"
                disabled={form.guests <= 1}
                onClick={() => update({ guests: form.guests - 1 })}
              >
                −
              </button>
              <output aria-live="polite">{form.guests}</output>
              <button
                type="button"
                aria-label="More guests"
                disabled={form.guests >= 50}
                onClick={() => update({ guests: form.guests + 1 })}
              >
                +
              </button>
            </div>
            {form.guests > 10 && <p className="hint">For groups over 10 we may call to confirm.</p>}
            {fieldErrors.guests && <p className="field-error" role="alert">{fieldErrors.guests}</p>}
          </fieldset>

          <fieldset className="field">
            <legend>Seating</legend>
            <div className="chips">
              <label className="chip">
                <input
                  type="radio"
                  name="area"
                  value="Anywhere"
                  checked={form.area === 'Anywhere'}
                  onChange={() => update({ area: 'Anywhere' })}
                />
                <span>Anywhere</span>
              </label>
              {AREAS.map(a => (
                <label className="chip" key={a}>
                  <input
                    type="radio"
                    name="area"
                    value={a}
                    checked={form.area === a}
                    onChange={() => update({ area: a })}
                  />
                  <span>{a}</span>
                </label>
              ))}
            </div>
            {fieldErrors.area && <p className="field-error" role="alert">{fieldErrors.area}</p>}
          </fieldset>

          <div className="form-row">
            <div className="field">
              <label htmlFor="customerName">Contact name</label>
              <input
                id="customerName"
                type="text"
                required
                placeholder="Full name"
                value={form.customerName}
                onChange={e => update({ customerName: e.target.value })}
              />
              {fieldErrors.customerName && <p className="field-error" role="alert">{fieldErrors.customerName}</p>}
            </div>
            <div className="field">
              <label htmlFor="phone">Phone number</label>
              <input
                id="phone"
                type="tel"
                required
                autoComplete="tel"
                placeholder="0912345678"
                value={form.phone}
                onChange={e => update({ phone: e.target.value })}
              />
              {fieldErrors.phone && <p className="field-error" role="alert">{fieldErrors.phone}</p>}
            </div>
          </div>

          {!user && (
            <div className="field">
              <label htmlFor="email">Email (optional)</label>
              <input
                id="email"
                type="email"
                autoComplete="email"
                placeholder="We'll send your confirmation here"
                value={form.email}
                onChange={e => update({ email: e.target.value })}
              />
              {fieldErrors.email && <p className="field-error" role="alert">{fieldErrors.email}</p>}
            </div>
          )}

          <div className="field">
            <label htmlFor="note">Note for the kitchen</label>
            <textarea
              id="note"
              placeholder="Allergies, high chair, birthday…"
              value={form.note}
              onChange={e => update({ note: e.target.value })}
            />
            {fieldErrors.note && <p className="field-error" role="alert">{fieldErrors.note}</p>}
          </div>

          {msg && <p className={`notice ${msg.ok ? 'ok' : 'error'}`} role="alert">{msg.text}</p>}

          <div style={{ display: 'flex', gap: '12px', alignItems: 'center' }}>
            <button className="btn" disabled={loading}>
              {loading ? 'Booking…' : user ? 'Book table' : 'Continue'}
            </button>
            {done && (
              <button type="button" className="btn secondary" onClick={resetForm}>
                Book another
              </button>
            )}
          </div>
        </form>

        <aside className={`slip${done ? ' confirmed' : ''}`} aria-label="Reservation summary">
          <p className="slip-title">{done ? 'Reservation Confirmed' : 'Your reservation'}</p>
          <p className="slip-guests">
            {form.guests}
            <small>{form.guests === 1 ? 'guest' : 'guests'}</small>
          </p>
          <hr className="slip-rule" />
          <dl>
            {result && (
              <div>
                <dt>Booking Code</dt>
                <dd style={{ letterSpacing: '0.04em' }}>{result.reservationCode}</dd>
              </div>
            )}
            {result?.tableNumber && (
              <div>
                <dt>Assigned Table</dt>
                <dd>Table #{result.tableNumber}</dd>
              </div>
            )}
            <div>
              <dt>Date</dt>
              <dd>{prettyDate}</dd>
            </div>
            <div>
              <dt>Time</dt>
              <dd>{form.time || 'Choose a time'}</dd>
            </div>
            <div>
              <dt>Seating</dt>
              <dd>{result ? result.area : form.area}</dd>
            </div>
          </dl>
          <p className="slip-name">
            {done && result
              ? `Under the name ${result.customerName}`
              : user
                ? `Under the name ${user.name}`
                : 'You will log in to confirm.'}
          </p>
        </aside>
      </div>
    </div>
  )
}
