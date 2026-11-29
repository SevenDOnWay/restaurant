import { useState, useEffect, useCallback, type ReactNode } from 'react'
import { CartContext, type CartItem } from './cart-context'
import { useAuth } from './auth-context'
import { api } from './api'

const STORAGE_KEY = 'happybites_cart'

interface ApiCartItem {
  menuItemId: number
  name: string
  sku?: string
  price?: number
  currentPrice?: number
  imageUrl?: string | null
  quantity: number
  note?: string
  lineTotal?: number
}

interface ApiCartResponse {
  id: number
  customerId: number
  orderType: string
  status: string
  note?: string
  lineCount: number
  itemCount: number
  subtotal: number
  taxAmount: number
  totalAmount: number
  items: ApiCartItem[]
}

export function CartProvider({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  const isCustomer = Boolean(localStorage.getItem('token')) && (!user?.role || user.role.toUpperCase() === 'CUSTOMER')

  const [items, setItems] = useState<CartItem[]>(() => {
    try {
      const stored = localStorage.getItem(STORAGE_KEY)
      return stored ? JSON.parse(stored) : []
    } catch {
      return []
    }
  })

  // Sync server cart when logged in customer
  const refreshCart = useCallback(async () => {
    if (!isCustomer) return
    try {
      const res = await api<ApiCartResponse>('/cart')
      if (res && Array.isArray(res.items)) {
        setItems(
          res.items.map(i => ({
            id: i.menuItemId,
            name: i.name,
            price: Number(i.price ?? i.currentPrice ?? 0),
            imageUrl: i.imageUrl,
            quantity: i.quantity,
            note: i.note,
          }))
        )
      }
    } catch (err) {
      console.warn('Could not load cart from backend:', err)
    }
  }, [isCustomer])

  useEffect(() => {
    if (isCustomer) {
      refreshCart()
    }
  }, [isCustomer, refreshCart])

  // Persist to local storage for guest / fallback
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(items))
    } catch {
      // Ignore storage errors in private mode
    }
  }, [items])

  function addToCart(
    dish: { id: number | string; name: string; price: number; imageUrl?: string | null; category?: string },
    qty = 1
  ) {
    const numId = Number(dish.id)
    setItems(prev => {
      const existing = prev.find(i => String(i.id) === String(dish.id))
      if (existing) {
        return prev.map(i =>
          String(i.id) === String(dish.id) ? { ...i, quantity: i.quantity + qty } : i
        )
      }
      return [
        ...prev,
        {
          id: dish.id,
          name: dish.name,
          price: dish.price,
          imageUrl: dish.imageUrl,
          category: dish.category,
          quantity: qty,
        },
      ]
    })

    if (isCustomer && !isNaN(numId)) {
      api<ApiCartResponse>('/cart/items', {
        method: 'POST',
        body: JSON.stringify({ menuItemId: numId, quantity: qty }),
      })
        .then(res => {
          if (res?.items) {
            setItems(
              res.items.map(i => ({
                id: i.menuItemId,
                name: i.name,
                price: Number(i.price ?? i.currentPrice ?? 0),
                imageUrl: i.imageUrl,
                quantity: i.quantity,
                note: i.note,
              }))
            )
          }
        })
        .catch(err => console.error('Failed to sync added cart item:', err))
    }
  }

  function updateQuantity(id: number | string, delta: number) {
    const numId = Number(id)
    const existing = items.find(i => String(i.id) === String(id))
    const nextQty = existing ? existing.quantity + delta : 0

    setItems(prev =>
      prev
        .map(i => {
          if (String(i.id) === String(id)) {
            const q = i.quantity + delta
            return q > 0 ? { ...i, quantity: q } : null
          }
          return i
        })
        .filter((i): i is CartItem => i !== null)
    )

    if (isCustomer && !isNaN(numId)) {
      if (nextQty <= 0) {
        api<ApiCartResponse>(`/cart/items/${numId}`, { method: 'DELETE' }).catch(err =>
          console.error('Failed to sync item removal:', err)
        )
      } else {
        api<ApiCartResponse>(`/cart/items/${numId}`, {
          method: 'PUT',
          body: JSON.stringify({ quantity: nextQty }),
        }).catch(err => console.error('Failed to sync quantity update:', err))
      }
    }
  }

  function removeFromCart(id: number | string) {
    const numId = Number(id)
    setItems(prev => prev.filter(i => String(i.id) !== String(id)))

    if (isCustomer && !isNaN(numId)) {
      api<ApiCartResponse>(`/cart/items/${numId}`, { method: 'DELETE' }).catch(err =>
        console.error('Failed to sync item deletion:', err)
      )
    }
  }

  function updateNote(id: number | string, note: string) {
    const numId = Number(id)
    setItems(prev =>
      prev.map(i => (String(i.id) === String(id) ? { ...i, note } : i))
    )

    if (isCustomer && !isNaN(numId)) {
      const item = items.find(i => String(i.id) === String(id))
      const qty = item ? item.quantity : 1
      api<ApiCartResponse>(`/cart/items/${numId}`, {
        method: 'PUT',
        body: JSON.stringify({ quantity: qty, note }),
      }).catch(err => console.error('Failed to sync note update:', err))
    }
  }

  function clearCart() {
    setItems([])

    if (isCustomer) {
      api<ApiCartResponse>('/cart', { method: 'DELETE' }).catch(err =>
        console.error('Failed to sync clear cart:', err)
      )
    }
  }

  const totalCount = items.reduce((acc, item) => acc + (item.quantity || 1), 0)
  const subtotal = items.reduce((acc, item) => acc + (Number(item.price) || 0) * (item.quantity || 1), 0)
  const taxAmount = Math.round(subtotal * 0.08) // 8% VAT
  const totalAmount = subtotal + taxAmount

  return (
    <CartContext.Provider
      value={{
        items,
        totalCount,
        subtotal,
        taxAmount,
        totalAmount,
        addToCart,
        updateQuantity,
        removeFromCart,
        updateNote,
        clearCart,
        refreshCart,
      }}
    >
      {children}
    </CartContext.Provider>
  )
}
