import { useState } from 'react'
import type { UnpaidOrder, PaymentMethod } from '../../services/mockData'

type Props = {
  order: UnpaidOrder | null
  onClose: () => void
  onConfirmPayment: (orderId: string, method: PaymentMethod) => void
}

export default function PaymentModal({ order, onClose, onConfirmPayment }: Props) {
  const [selectedMethod, setSelectedMethod] = useState<PaymentMethod>('CASH')
  const [cashTendered, setCashTendered] = useState<number>(0)
  const [isProcessing, setIsProcessing] = useState(false)
  const [receiptSuccess, setReceiptSuccess] = useState(false)

  if (!order) return null

  const changeDue = Math.max(0, cashTendered - order.total)

  const quickAmounts = [
    Math.ceil(order.total / 10000) * 10000,
    Math.ceil(order.total / 50000) * 50000,
    100000,
    200000,
    500000,
  ].filter((v, i, arr) => v >= order.total && arr.indexOf(v) === i)

  const handlePay = () => {
    setIsProcessing(true)
    setTimeout(() => {
      setIsProcessing(false)
      setReceiptSuccess(true)
      setTimeout(() => {
        onConfirmPayment(order.orderId, selectedMethod)
        onClose()
      }, 1200)
    }, 600)
  }

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="payment-modal-card" onClick={e => e.stopPropagation()}>
        <div className="payment-modal-header">
          <div>
            <h3>Settle Bill — Table {order.tableNumber}</h3>
            <span className="modal-sub">Order #{order.orderId} • Server: {order.waiterName}</span>
          </div>
          <button type="button" className="close-btn" onClick={onClose}>
            ✕
          </button>
        </div>

        {receiptSuccess ? (
          <div className="receipt-success-view">
            <span className="success-icon">✅</span>
            <h4>Payment Successful!</h4>
            <p>
              Amount paid: <strong>{order.total.toLocaleString('vi-VN')}₫</strong> via {selectedMethod}
            </p>
            {selectedMethod === 'CASH' && cashTendered > order.total && (
              <div className="change-alert">Change Returned: {changeDue.toLocaleString('vi-VN')}₫</div>
            )}
            <small>Table {order.tableNumber} is now marked Available.</small>
          </div>
        ) : (
          <div className="payment-modal-body">
            {/* Amount display */}
            <div className="amount-banner">
              <span>Total Amount Due</span>
              <h2>{order.total.toLocaleString('vi-VN')}₫</h2>
            </div>

            {/* Method selection */}
            <div className="method-selection-group">
              <label>Select Payment Method:</label>
              <div className="method-button-grid">
                {[
                  { id: 'CASH', label: 'Cash', icon: '💵' },
                  { id: 'CARD', label: 'Credit Card', icon: '💳' },
                  { id: 'BANK_TRANSFER', label: 'Bank QR', icon: '📱' },
                  { id: 'E_WALLET', label: 'E-Wallet', icon: '⚡' },
                ].map(m => (
                  <button
                    key={m.id}
                    type="button"
                    className={`method-select-btn ${selectedMethod === m.id ? 'active' : ''}`}
                    onClick={() => {
                      setSelectedMethod(m.id as PaymentMethod)
                      if (m.id === 'CASH' && cashTendered === 0) setCashTendered(order.total)
                    }}
                  >
                    <span className="method-btn-icon">{m.icon}</span>
                    <span>{m.label}</span>
                  </button>
                ))}
              </div>
            </div>

            {/* Cash calculator if cash */}
            {selectedMethod === 'CASH' && (
              <div className="cash-calculator">
                <label>Cash Given by Customer:</label>
                <div className="quick-amount-pills">
                  {quickAmounts.map(amt => (
                    <button
                      key={amt}
                      type="button"
                      className={`amount-pill ${cashTendered === amt ? 'active' : ''}`}
                      onClick={() => setCashTendered(amt)}
                    >
                      {amt.toLocaleString('vi-VN')}₫
                    </button>
                  ))}
                </div>
                <div className="change-preview-row">
                  <span>Change to return:</span>
                  <strong className={changeDue >= 0 ? 'text-basil' : 'text-danger'}>
                    {changeDue.toLocaleString('vi-VN')}₫
                  </strong>
                </div>
              </div>
            )}

            {/* Action buttons */}
            <div className="modal-actions-row">
              <button type="button" className="btn-cancel" onClick={onClose}>
                Cancel
              </button>
              <button
                type="button"
                className="btn-confirm-pay"
                disabled={isProcessing || (selectedMethod === 'CASH' && cashTendered < order.total)}
                onClick={handlePay}
              >
                {isProcessing ? 'Processing...' : `Confirm & Close Bill (${order.total.toLocaleString('vi-VN')}₫)`}
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
