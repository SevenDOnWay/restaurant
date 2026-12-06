import { useEffect, useRef, useState } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { useAuth } from './auth-context'
import AuthModal from './components/AuthModal'
import Navbar from './components/Navbar'
import Booking from './pages/Booking'
import Home from './pages/Home'
import Menu from './pages/Menu'
import UserManagement from './pages/UserManagement'
import RoleGuard from './components/RoleGuard'

export default function App() {
  const { user } = useAuth()
  const [authOpen, setAuthOpen] = useState(false)
  const [reason, setReason] = useState('')
  const afterLogin = useRef<(() => void) | null>(null)

  useEffect(() => {
    const params = new URLSearchParams(window.location.search)
    if (params.get('login') === '1' && !user) {
      setReason('Please log in to continue.')
      setAuthOpen(true)
      params.delete('login')
      const qs = params.toString()
      window.history.replaceState({}, '', window.location.pathname + (qs ? `?${qs}` : '') + window.location.hash)
    }
  }, [user])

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
      <Navbar onLogin={() => openAuth()} />
      <main>
        <Routes>
          <Route path="/" element={<Home />} />
          <Route path="/menu" element={<Menu />} />
          <Route path="/booking" element={<Booking openAuth={openAuth} />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
        <Route
          path="/admin/users"
          element={
            <RoleGuard role="ADMIN" exact>
              <UserManagement />
            </RoleGuard>
          }
        />
      </main>
      <AuthModal open={authOpen} reason={reason} onClose={closeAuth} onSuccess={onLoggedIn} />
    </>
  )
}
