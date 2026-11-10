import { useRef, useState } from 'react'
import { NavLink, Navigate, Route, Routes } from 'react-router-dom'
import { useAuth } from './auth-context'
import AuthModal from './components/AuthModal'
import Booking from './pages/Booking'

export default function App() {
  const { user, logout } = useAuth()
  const [authOpen, setAuthOpen] = useState(false)
  const [reason, setReason] = useState('')
  const afterLogin = useRef<(() => void) | null>(null)

  function openAuth(why = '', after?: () => void) {
    setReason(why)
    afterLogin.current = after ?? null
    setAuthOpen(true)
  }

  function closeAuth() {
    afterLogin.current = null
    setAuthOpen(false)
  }

  function onLoggedIn() {
    const next = afterLogin.current
    afterLogin.current = null
    setAuthOpen(false)
    next?.()
  }

  return (
    <>
      <nav className="nav">
        <NavLink to="/" end className="nav-link active">Book a table</NavLink>
        <span className="nav-spacer" />
        {user ? (
          <>
            <span className="nav-user">{user.name}</span>
            <button className="btn btn-ghost" onClick={logout}>Log out</button>
          </>
        ) : (
          <button className="btn btn-ghost" onClick={() => openAuth()}>Log in</button>
        )}
      </nav>

      <main>
        <Routes>
          <Route path="/" element={<Booking openAuth={openAuth} />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>

      <AuthModal open={authOpen} reason={reason} onClose={closeAuth} onSuccess={onLoggedIn} />
    </>
  )
}
