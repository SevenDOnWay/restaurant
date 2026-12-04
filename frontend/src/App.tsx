import { useEffect, useRef, useState } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { useAuth } from './auth-context'
import AuthModal from './components/AuthModal'
import Navbar from './components/Navbar'
import RoleGuard from './components/RoleGuard'
import Booking from './pages/Booking'
import Home from './pages/Home'
import Menu from './pages/Menu'
import MenuManagement from './pages/MenuManagement'
import AdminDashboard from './pages/AdminDashboard'
import CashierPOS from './pages/CashierPOS'
import KitchenKDS from './pages/KitchenKDS'
import InventoryManagement from './pages/InventoryManagement'
import UserManagement from './pages/UserManagement'

export default function App() {
  const { user, logout } = useAuth()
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
      <Navbar user={user} onLogin={() => openAuth()} onLogout={logout} />
      <main>
        <Routes>
          <Route path="/" element={<Home />} />
          <Route path="/menu" element={<Menu />} />
          <Route path="/booking" element={<Booking openAuth={openAuth} />} />
          <Route
            path="/admin"
            element={
              <RoleGuard role="ADMIN">
                <AdminDashboard />
              </RoleGuard>
            }
          />
          <Route
            path="/inventory"
            element={
              <RoleGuard role="ADMIN">
                <InventoryManagement />
              </RoleGuard>
            }
          />
          <Route
            path="/admin/users"
            element={
              <RoleGuard role="ADMIN" exact>
                <UserManagement />
              </RoleGuard>
            }
          />
          <Route
            path="/menu-management"
            element={
              <RoleGuard role="ADMIN">
                <MenuManagement />
              </RoleGuard>
            }
          />
          <Route
            path="/pos"
            element={
              <RoleGuard role="CASHIER">
                <CashierPOS />
              </RoleGuard>
            }
          />
          <Route
            path="/kitchen"
            element={
              <RoleGuard role="COOK">
                <KitchenKDS />
              </RoleGuard>
            }
          />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
      <AuthModal open={authOpen} reason={reason} onClose={closeAuth} onSuccess={onLoggedIn} />
    </>
  )
}
