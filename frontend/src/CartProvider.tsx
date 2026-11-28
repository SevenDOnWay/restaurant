import { useState, useEffect, type ReactNode } from 'react'
import { CartContext, type CartItem } from './cart-context'

const STORAGE_KEY = 'happybites_cart'

export function CartProvider({ children }: { children: ReactNode }) {
  const [items, setItems] = useState<CartItem[]>(() => {
    try {
      const stored = localStorage.getItem(STORAGE_KEY)
      return stored ? JSON.parse(stored) : []
    } catch {
      return []
    }
  })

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
  }

  function updateQuantity(id: number | string, delta: number) {
    setItems(prev =>
      prev
        .map(i => {
          if (String(i.id) === String(id)) {
            const nextQty = i.quantity + delta
            return nextQty > 0 ? { ...i, quantity: nextQty } : null
          }
          return i
        })
        .filter((i): i is CartItem => i !== null)
    )
  }

  function removeFromCart(id: number | string) {
    setItems(prev => prev.filter(i => String(i.id) !== String(id)))
  }

  function updateNote(id: number | string, note: string) {
    setItems(prev =>
      prev.map(i => (String(i.id) === String(id) ? { ...i, note } : i))
    )
  }

  function clearCart() {
    setItems([])
  }

  const totalCount = items.reduce((acc, item) => acc + item.quantity, 0)
  const subtotal = items.reduce((acc, item) => acc + item.price * item.quantity, 0)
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
      }}
    >
      {children}
    </CartContext.Provider>
  )
}
