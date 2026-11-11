import { useState, type ReactNode } from 'react'
import { AuthContext, type User, type UserRole } from './auth-context.ts'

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

  const login = (token: string, u: User) => {
    const userWithRole: User = { ...u, role: u.role || 'ADMIN' }
    localStorage.setItem('token', token)
    localStorage.setItem('user', JSON.stringify(userWithRole))
    setUser(userWithRole)
  }

  const logout = () => {
    localStorage.removeItem('token')
    localStorage.removeItem('user')
    setUser(null)
  }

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