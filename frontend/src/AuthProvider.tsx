import { useEffect, useState, type ReactNode } from 'react'
import { AuthContext, type User, type UserRole } from './auth-context.ts'
import { api } from './api'

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(() => {
    const raw = localStorage.getItem('user')
    if (!raw) return null
    try {
      return JSON.parse(raw)
    } catch {
      return null
    }
  })

  const login = (token: string, u: User, refreshToken?: string) => {
    const userWithRole: User = { ...u, role: u.role || 'ADMIN' }
    localStorage.setItem('token', token)
    if (refreshToken) {
      localStorage.setItem('refreshToken', refreshToken)
    }
    localStorage.setItem('user', JSON.stringify(userWithRole))
    setUser(userWithRole)
  }

  const logout = () => {
    const refreshToken = localStorage.getItem('refreshToken')
    if (refreshToken) {
      api('/auth/logout', {
        method: 'POST',
        body: JSON.stringify({ refreshToken }),
      }).catch(() => {})
    }
    localStorage.removeItem('token')
    localStorage.removeItem('refreshToken')
    localStorage.removeItem('user')
    setUser(null)
  }

  useEffect(() => {
    const onAuthLogout = () => {
      localStorage.removeItem('token')
      localStorage.removeItem('refreshToken')
      localStorage.removeItem('user')
      setUser(null)
    }
    window.addEventListener('auth:logout', onAuthLogout)
    return () => window.removeEventListener('auth:logout', onAuthLogout)
  }, [])

  const setRole = (role: UserRole) => {
    const updated: User = user
      ? { ...user, role }
      : { name: 'Demo Staff', email: 'staff@happybites.com', role }
    localStorage.setItem('user', JSON.stringify(updated))
    setUser(updated)
  }

  return (
    <AuthContext value={{ user, login, logout, setRole }}>
      {children}
    </AuthContext>
  )
}
