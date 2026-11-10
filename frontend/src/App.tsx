import { useRef, useState } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { useAuth } from './auth-context'
import AuthModal from './components/AuthModal'
import Home from './components/Home'
import Menu from './components/Menu'
import Navbar from './components/Navbar'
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
      <Navbar user={user} onLogin={() => openAuth()} onLogout={logout} />
      <main>
        <Routes>
          <Route path="/" element={<Home />} />
          <Route path="/menu" element={<Menu />} />
          <Route path="/booking" element={<Booking openAuth={openAuth} />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
      <AuthModal open={authOpen} reason={reason} onClose={closeAuth} onSuccess={onLoggedIn} />
    </>
  )
}
