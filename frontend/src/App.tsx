
import { useEffect, useRef, useState } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { useAuth } from './auth-context'

import AuthModal from './components/AuthModal'
import Navbar from './components/Navbar'
import RoleGuard from './components/RoleGuard'

import Booking from './pages/Booking'
import Cart from './pages/Cart'
import Home from './pages/Home'
import Menu from './pages/Menu'
import UserManagement from './pages/UserManagement'
import CashierPOS from './pages/CashierPOS'

import AdminDashboard from './pages/AdminDashboard'
import InventoryManagement from './pages/InventoryManagement'
import MenuManagement from './pages/MenuManagement'
import KitchenKDS from './pages/KitchenKDS'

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

      window.history.replaceState(
        {},
        '',
        window.location.pathname +
          (qs ? `?${qs}` : '') +
          window.location.hash
      )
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
          {/* Public pages */}
          <Route path="/" element={<Home />} />

          <Route path="/menu" element={<Menu />} />
          <Route path="/cart" element={<Cart />} />
          <Route path="/booking" element={<Booking openAuth={openAuth} />} />

          {/* Admin Dashboard: ADMIN and MANAGER */}
          <Route
            path="/admin"
            element={
              <RoleGuard role="ADMIN">
                <AdminDashboard />
              </RoleGuard>
            }
          />

          {/* User Management: ADMIN only */}
          <Route
            path="/admin/users"
            element={
              <RoleGuard role="ADMIN" exact>
                <UserManagement />
              </RoleGuard>
            }
          />

          {/* Cashier POS: ADMIN, MANAGER, CASHIER */}
          <Route
            path="/pos"
            element={
              <RoleGuard role="CASHIER">
                <CashierPOS />
              </RoleGuard>
            }
          />

          {/* Stock Inventory: ADMIN and MANAGER */}
          <Route
            path="/inventory"
            element={
              <RoleGuard role="MANAGER">
                <InventoryManagement />
              </RoleGuard>
            }
          />

          {/* Menu Management: ADMIN and MANAGER */}
          <Route
            path="/menu-management"
            element={
              <RoleGuard role="MANAGER">
                <MenuManagement />
              </RoleGuard>
            }
          />

          {/* Kitchen Display: ADMIN, MANAGER and COOK */}
          <Route
            path="/kitchen"
            element={
              <RoleGuard role="COOK">
                <KitchenKDS />
              </RoleGuard>
            }
          />

          {/* Unknown routes */}
          <Route
            path="*"
            element={<Navigate to="/" replace />}
          />
        </Routes>
      </main>

      <AuthModal
        open={authOpen}
        reason={reason}
        onClose={closeAuth}
        onSuccess={onLoggedIn}
      />
    </>
  )
}
