import { createContext, useContext } from 'react'

export type User = { name: string; email: string }
export type AuthValue = {
  user: User | null
  login: (token: string, user: User, refreshToken?: string) => void
  logout: () => void
}

export const AuthContext = createContext<AuthValue | null>(null)

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth phải nằm trong AuthProvider')
  return ctx
}