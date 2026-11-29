import { useState, useEffect, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useCart } from '../cart-context'
import { useAuth } from '../auth-context'
import { api, getErrorMessage } from '../api'
import { createKitchenTicketFromOrder } from '../services/kitchenService'
import '../styles/cart.css'

interface CheckoutResponse {
  orderId: number
  orderCode: string
  totalAmount: number
  itemCount: number
}

export default function Cart() {
  const { items, totalCount, subtotal, taxAmount, totalAmount, updateQuantity, removeFromCart, updateNote, clearCart } = useCart()
  const { user } = useAuth()
  const navigate = useNavigate()

  const isStaff = Boolean(user && user.role !== 'CUSTOMER')

  const [orderType, setOrderType] = useState<'DELIVERY' | 'TAKEAWAY'>('DELIVERY')
  const [customerName, setCustomerName] = useState(user?.name || '')
  const [phone, setPhone] = useState('')
  const [deliveryAddress, setDeliveryAddress] = useState('')
  const [generalNote, setGeneralNote] = useState('')

  const [isSubmitting, setIsSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const [placedOrder, setPlacedOrder] = useState<{
    orderId?: number
    code: string
    ticketId?: string
    orderType: string
    customerName: string
    deliveryAddress?: string
    totalAmount: number
    itemCount: number
    items: Array<{
      id: number | string
      name: string
      price: number
      quantity: number
      note?: string
      imageUrl?: string | null
    }>
  } | null>(null)

  useEffect(() => {
    if (user?.name && !customerName) {
      setCustomerName(user.name)
    }
  }, [user, customerName])

  async function handleCheckout(e: FormEvent) {
    e.preventDefault()
    if (items.length === 0) return
    setError(null)

    if (!user) {
      navigate('/login?redirect=/cart')
      return
    }

    if (isStaff) {
      setError('Staff accounts cannot place customer delivery or takeaway orders. Please sign in as a customer.')
      return
    }

    if (orderType === 'DELIVERY' && (!deliveryAddress.trim() || !phone.trim())) {
      setError('Delivery address and phone number are required for delivery orders.')
      return
    }

    try {
      setIsSubmitting(true)

      // 1. Update cart metadata (orderType and note)
      await api('/cart', {
        method: 'PATCH',
        body: JSON.stringify({
          orderType,
          note: generalNote.trim() || undefined,
        }),
      })

      // 2. Execute atomic checkout via fn_checkout_cart
      const checkoutRes = await api<CheckoutResponse>('/cart/checkout', {
        method: 'POST',
        body: JSON.stringify({
          recipientName: customerName.trim() || user.name,
          recipientPhone: phone.trim() || undefined,
          deliveryAddress: orderType === 'DELIVERY' ? deliveryAddress.trim() : undefined,
        }),
      })

      // Snapshot purchased items before clearing
      const purchasedItems = items.map(item => ({
        id: item.id,
        name: item.name,
        price: Number(item.price) || 0,
        quantity: Number(item.quantity) || 1,
        note: item.note,
        imageUrl: item.imageUrl,
      }))

      // Create ticket for kitchen KDS display
      const ticket = createKitchenTicketFromOrder({
        orderCode: checkoutRes.orderCode,
        orderType,
        customerName: customerName.trim() || user.name,
        items: purchasedItems.map(i => ({
          name: i.name,
          quantity: i.quantity,
          note: i.note,
        })),
      })

      setPlacedOrder({
        orderId: checkoutRes.orderId,
        code: checkoutRes.orderCode,
        ticketId: ticket.ticketId,
        orderType,
        customerName: customerName.trim() || user.name,
        deliveryAddress: orderType === 'DELIVERY' ? deliveryAddress.trim() : undefined,
        totalAmount: checkoutRes.totalAmount,
        itemCount: purchasedItems.reduce((acc, it) => acc + it.quantity, 0),
        items: purchasedItems,
      })

      clearCart()
    } catch (err) {
      setError(getErrorMessage(err, 'Failed to complete checkout. Please try again.'))
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <div className="page cart-page">
      <div className="cart-container">
        {/* Breadcrumb / Top Bar */}
        <div className="cart-header">
          <div>
            <span className="eyebrow">YOUR TRAY</span>
            <h1>Shopping Cart</h1>
            <p className="page-desc">Review your selected items and configure your order.</p>
          </div>
          {items.length > 0 && (
            <button type="button" className="btn-ghost-sm" onClick={clearCart} title="Remove all items from cart">
              Clear All ({totalCount})
            </button>
          )}
        </div>

        {/* Error Alert */}
        {error && (
          <div className="auth-alert auth-alert-error" style={{ marginBottom: '20px' }}>
            <span>⚠️</span>
            <div>{error}</div>
          </div>
        )}

        {/* Empty State */}
        {items.length === 0 && !placedOrder && (
          <div className="cart-empty-state">
            <div className="empty-cart-icon" aria-hidden="true">🛒</div>
            <h2>Your cart is empty</h2>
            <p>Looks like you haven't added any dishes yet. Explore our mouth-watering burgers, chicken, and sides.</p>
            <Link to="/menu" className="primary-button" style={{ marginTop: '16px' }}>
              Explore Menu <span>→</span>
            </Link>
          </div>
        )}

        {/* Order Confirmed Success Card */}
        {placedOrder && (
          <div className="cart-success-card">
            <div className="success-badge">✓ ORDER CONFIRMED</div>
            <h2>Thank you for your order!</h2>
            <p className="success-code">Order Code: <strong>{placedOrder.code}</strong></p>
            <div className="order-summary-box">
              <div><strong>Type:</strong> {placedOrder.orderType === 'DELIVERY' ? '🛵 Delivery' : '🛍️ Takeaway'}</div>
              <div><strong>Customer:</strong> {placedOrder.customerName}</div>
              {placedOrder.deliveryAddress && (
                <div><strong>Address:</strong> {placedOrder.deliveryAddress}</div>
              )}
              <div><strong>Total:</strong> {(placedOrder.totalAmount || 0).toLocaleString('vi-VN')}₫ (incl. 8% VAT)</div>
            </div>

            {/* Clear Itemized Dishes Breakdown */}
            {placedOrder.items && placedOrder.items.length > 0 && (
              <div className="confirmed-items-card">
                <h3>Ordered Dishes ({placedOrder.items.length})</h3>
                <div className="confirmed-items-list">
                  {placedOrder.items.map(item => (
                    <div key={item.id} className="confirmed-item-row">
                      <div className="confirmed-item-left">
                        {item.imageUrl ? (
                          <img src={item.imageUrl} alt={item.name} className="confirmed-item-thumb" />
                        ) : (
                          <span className="confirmed-item-icon">🍔</span>
                        )}
                        <div>
                          <div className="confirmed-item-title">
                            <strong>{item.quantity}x</strong> {item.name}
                          </div>
                          {item.note && (
                            <div className="confirmed-item-note">Note: {item.note}</div>
                          )}
                        </div>
                      </div>
                      <div className="confirmed-item-price">
                        {(item.price * item.quantity).toLocaleString('vi-VN')}₫
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            )}

            <p className="note-alert" style={{ background: '#f0fdf4', borderColor: '#bbf7d0', color: '#166534' }}>
              🎉 <em>Your order {placedOrder.ticketId ? `(#${placedOrder.ticketId}) ` : ''}has been recorded in the database and sent to the Kitchen Display System (KDS)!</em>
            </p>
            <div style={{ display: 'flex', gap: '12px', marginTop: '20px' }}>
              <button type="button" className="secondary-button" onClick={() => setPlacedOrder(null)}>
                Start New Order
              </button>
              <Link to="/menu" className="primary-button">
                Back to Menu
              </Link>
            </div>
          </div>
        )}

        {/* Active Cart Layout */}
        {items.length > 0 && (
          <div className="cart-grid">
            {/* Left: Items List */}
            <div className="cart-items-column">
              <div className="cart-items-list">
                {items.map(item => {
                  const unitPrice = Number(item.price) || 0
                  const qty = Number(item.quantity) || 1
                  const lineTotal = unitPrice * qty
                  return (
                    <article className="cart-item-card" key={item.id}>
                      <div className="cart-item-main">
                        {item.imageUrl ? (
                          <img src={item.imageUrl} alt={item.name} className="cart-item-img" />
                        ) : (
                          <div className="cart-item-placeholder" aria-hidden="true">🍔</div>
                        )}

                        <div className="cart-item-details">
                          <div className="cart-item-title-row">
                            <h3>{item.name}</h3>
                            <button
                              type="button"
                              className="btn-remove-item"
                              onClick={() => removeFromCart(item.id)}
                              aria-label={`Remove ${item.name} from cart`}
                              title="Remove item"
                            >
                              ✕
                            </button>
                          </div>

                          <div className="cart-item-unit-price">
                            {unitPrice.toLocaleString('vi-VN')}₫ each
                          </div>

                          <div className="cart-item-actions">
                            {/* Quantity Stepper */}
                            <div className="cart-stepper" role="group" aria-label={`Quantity for ${item.name}`}>
                              <button
                                type="button"
                                className="stepper-btn"
                                onClick={() => updateQuantity(item.id, -1)}
                                aria-label="Decrease quantity"
                              >
                                −
                              </button>
                              <span className="stepper-val">{item.quantity}</span>
                              <button
                                type="button"
                                className="stepper-btn"
                                onClick={() => updateQuantity(item.id, 1)}
                                aria-label="Increase quantity"
                              >
                                +
                              </button>
                            </div>

                            <div className="cart-line-total">
                              {lineTotal.toLocaleString('vi-VN')}₫
                            </div>
                          </div>

                          {/* Item Note */}
                          <input
                            type="text"
                            className="cart-item-note-input"
                            value={item.note || ''}
                            onChange={e => updateNote(item.id, e.target.value)}
                            placeholder="Special requests (e.g. no pickles, extra sauce)..."
                            maxLength={100}
                          />
                        </div>
                      </div>
                    </article>
                  )
                })}
              </div>
            </div>

            {/* Right: Checkout & Summary */}
            <div className="cart-summary-column">
              <form onSubmit={handleCheckout} className="cart-summary-card">
                <h2>Order Summary</h2>

                {/* Delivery vs Takeaway Toggle */}
                <div className="order-type-tabs">
                  <button
                    type="button"
                    className={`order-type-btn ${orderType === 'DELIVERY' ? 'active' : ''}`}
                    onClick={() => setOrderType('DELIVERY')}
                  >
                    🛵 Delivery
                  </button>
                  <button
                    type="button"
                    className={`order-type-btn ${orderType === 'TAKEAWAY' ? 'active' : ''}`}
                    onClick={() => setOrderType('TAKEAWAY')}
                  >
                    🛍️ Takeaway
                  </button>
                </div>

                <div className="summary-fields">
                  <div className="form-group">
                    <label htmlFor="cart-name">Recipient Name *</label>
                    <input
                      id="cart-name"
                      type="text"
                      className="input"
                      placeholder="e.g. Nguyen Van A"
                      value={customerName}
                      onChange={e => setCustomerName(e.target.value)}
                      required
                    />
                  </div>

                  <div className="form-group">
                    <label htmlFor="cart-phone">Phone Number {orderType === 'DELIVERY' ? '*' : '(Optional)'}</label>
                    <input
                      id="cart-phone"
                      type="tel"
                      className="input"
                      placeholder="e.g. 0912345678"
                      value={phone}
                      onChange={e => setPhone(e.target.value)}
                      required={orderType === 'DELIVERY'}
                    />
                  </div>

                  {orderType === 'DELIVERY' && (
                    <div className="form-group">
                      <label htmlFor="cart-address">Delivery Address *</label>
                      <input
                        id="cart-address"
                        type="text"
                        className="input"
                        placeholder="House number, street, ward, district..."
                        value={deliveryAddress}
                        onChange={e => setDeliveryAddress(e.target.value)}
                        required
                      />
                    </div>
                  )}

                  <div className="form-group">
                    <label htmlFor="cart-general-note">Order Instructions</label>
                    <input
                      id="cart-general-note"
                      type="text"
                      className="input"
                      placeholder="e.g. Please ring bell, leave at gate..."
                      value={generalNote}
                      onChange={e => setGeneralNote(e.target.value)}
                    />
                  </div>
                </div>

                <div className="summary-divider" />

                <div className="summary-totals">
                  <div className="summary-row">
                    <span>Subtotal ({totalCount} items)</span>
                    <strong>{(subtotal || 0).toLocaleString('vi-VN')}₫</strong>
                  </div>
                  <div className="summary-row">
                    <span>VAT (8%)</span>
                    <span>{(taxAmount || 0).toLocaleString('vi-VN')}₫</span>
                  </div>
                  <div className="summary-row summary-grand-total">
                    <span>Grand Total</span>
                    <strong>{(totalAmount || 0).toLocaleString('vi-VN')}₫</strong>
                  </div>
                </div>

                {!user && (
                  <div className="cart-auth-notice" style={{ padding: '12px', background: '#fef3c7', borderRadius: '8px', marginBottom: '14px', fontSize: '13px', color: '#92400e' }}>
                    🔒 Please log in as a customer to checkout.
                  </div>
                )}

                {isStaff && (
                  <div className="cart-auth-notice" style={{ padding: '12px', background: '#fee2e2', borderRadius: '8px', marginBottom: '14px', fontSize: '13px', color: '#991b1b' }}>
                    ⚠️ Logged in as staff ({user?.role}). Carts are reserved for customer accounts.
                  </div>
                )}

                <button
                  type="submit"
                  className="primary-button cart-checkout-btn"
                  disabled={isSubmitting || isStaff}
                >
                  {isSubmitting
                    ? 'Placing Order...'
                    : !user
                    ? 'Log in to Checkout →'
                    : `Place Order (${(totalAmount || 0).toLocaleString('vi-VN')}₫) →`}
                </button>
              </form>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
