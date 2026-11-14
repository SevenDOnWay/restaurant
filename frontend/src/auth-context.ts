import { createContext, useContext } from 'react'

export type UserRole = 'CUSTOMER' | 'ADMIN' | 'CASHIER' | 'COOK'

export type User = {
  name: string
  email: string
  role?: UserRole
}

export type AuthValue = {
  user: User | null
  login: (token: string, user: User, refreshToken?: string) => void
  logout: () => void
  setRole: (role: UserRole) => void
}

export const AuthContext = createContext<AuthValue | null>(null)

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth phải nằm trong AuthProvider')
  return ctx
}