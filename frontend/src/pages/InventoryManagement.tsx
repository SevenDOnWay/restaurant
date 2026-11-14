import { useState, useEffect, useMemo } from 'react'
import { Link } from 'react-router-dom'
import {
  getLowStockItems,
  restockItem,
  resetLowStock,
} from '../services/dashboardService'
import type { LowStockItem } from '../services/mockData'
import '../styles/inventory.css'

type SortField = 'stock' | 'reorder' | 'deficit' | 'status' | 'name' | 'category'
type SortOrder = 'ASC' | 'DESC'

export default function InventoryManagement() {
  const [items, setItems] = useState<LowStockItem[]>([])
  const [searchTerm, setSearchTerm] = useState('')
  const [selectedCategory, setSelectedCategory] = useState('All')
  const [selectedStatus, setSelectedStatus] = useState('All')
  const [sortField, setSortField] = useState<SortField>('status')
  const [sortOrder, setSortOrder] = useState<SortOrder>('ASC')
  const [customQuantities, setCustomQuantities] = useState<Record<string, number>>({})
  const [toastNotice, setToastNotice] = useState<string | null>(null)
  const [loading, setLoading] = useState<boolean>(false)
  const [error, setError] = useState<string | null>(null)

  async function loadData() {
    setLoading(true)
    setError(null)
    try {
      const data = await getLowStockItems()
      setItems(data)
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'Failed to retrieve inventory items from server'
      setError(msg)
      setItems([])
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadData()
  }, [])

  function showToast(msg: string) {
    setToastNotice(msg)
    setTimeout(() => setToastNotice(null), 3000)
  }

  async function handleRestock(itemId: string, amount: number, itemName: string) {
    if (amount <= 0 || isNaN(amount)) return
    try {
      const updated = await restockItem(itemId, amount)
      setItems(updated)
      showToast(`Restocked ${itemName} (+${amount})`)
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'Restock request failed'
      showToast(`Error: ${msg}`)
      console.error('Restock error:', err)
    }
  }

  async function handleReset() {
    setLoading(true)
    setError(null)
    try {
      const reset = await resetLowStock()
      setItems(reset)
      showToast('Inventory re-synced with live ledger state')
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'Sync request failed'
      setError(msg)
    } finally {
      setLoading(false)
    }
  }

  function toggleSort(field: SortField) {
    if (sortField === field) {
      setSortOrder(prev => (prev === 'ASC' ? 'DESC' : 'ASC'))
    } else {
      setSortField(field)
      setSortOrder('ASC')
    }
  }

  // Summary counts
  const stats = useMemo(() => {
    let critical = 0
    let low = 0
    let sufficient = 0

    items.forEach(i => {
      if (i.stockQuantity >= i.reorderLevel) {
        sufficient++
      } else {
        const ratio = i.reorderLevel > 0 ? i.stockQuantity / i.reorderLevel : 1
        if (ratio <= 0.35) critical++
        else low++
      }
    })

    return { total: items.length, critical, low, sufficient }
  }, [items])

  // Categories list
  const categories = useMemo(() => {
    const set = new Set(items.map(i => i.category))
    return ['All', ...Array.from(set)]
  }, [items])

  // Filtered and sorted items
  const processedItems = useMemo(() => {
    return items
      .filter(item => {
        // Search term filter
        if (searchTerm.trim()) {
          const q = searchTerm.toLowerCase()
          const matchName = item.itemName.toLowerCase().includes(q)
          const matchSup = item.supplier.toLowerCase().includes(q)
          if (!matchName && !matchSup) return false
        }

        // Category filter
        if (selectedCategory !== 'All' && item.category !== selectedCategory) {
          return false
        }

        // Status filter
        const isHealthy = item.stockQuantity >= item.reorderLevel
        const isCritical = !isHealthy && item.stockQuantity / item.reorderLevel <= 0.35

        if (selectedStatus === 'Critical' && !isCritical) return false
        if (selectedStatus === 'Low Stock' && (isHealthy || isCritical)) return false
        if (selectedStatus === 'Sufficient' && !isHealthy) return false

        return true
      })
      .sort((a, b) => {
        const aHealthy = a.stockQuantity >= a.reorderLevel
        const bHealthy = b.stockQuantity >= b.reorderLevel
        const aCritical = !aHealthy && a.stockQuantity / a.reorderLevel <= 0.35
        const bCritical = !bHealthy && b.stockQuantity / b.reorderLevel <= 0.35

        // Status rank: 1: Critical, 2: Low, 3: Sufficient
        const aStatusRank = aCritical ? 1 : aHealthy ? 3 : 2
        const bStatusRank = bCritical ? 1 : bHealthy ? 3 : 2

        const aDeficit = !aHealthy ? a.reorderLevel - a.stockQuantity : 0
        const bDeficit = !bHealthy ? b.reorderLevel - b.stockQuantity : 0

        let cmp = 0

        switch (sortField) {
          case 'stock':
            cmp = a.stockQuantity - b.stockQuantity
            break
          case 'reorder':
            cmp = a.reorderLevel - b.reorderLevel
            break
          case 'deficit':
            cmp = bDeficit - aDeficit // High deficit first by default
            break
          case 'status':
            cmp = aStatusRank - bStatusRank
            break
          case 'name':
            cmp = a.itemName.localeCompare(b.itemName)
            break
          case 'category':
            cmp = a.category.localeCompare(b.category)
            break
        }

        return sortOrder === 'ASC' ? cmp : -cmp
      })
  }, [items, searchTerm, selectedCategory, selectedStatus, sortField, sortOrder])

  return (
    <div className="page inventory-page">
      {/* Top Bar */}
      <div className="inventory-top-bar">
        <div>
          <span className="eyebrow">SUPPLY CHAIN | KITCHEN INVENTORY</span>
          <h1>Stock Inventory Management</h1>
          <p className="page-desc">
            Monitor real-time inventory reserves, set custom replenishment thresholds, and trigger restock orders.
          </p>
        </div>

        <div className="top-bar-actions">
          {toastNotice && <span className="pos-notice-toast">{toastNotice}</span>}
          <Link to="/admin" className="secondary-button">
            Back to Dashboard
          </Link>
          <button 
            type="button" 
            className="btn-ghost-sm" 
            onClick={handleReset}
            disabled={loading}
          >
            {loading ? 'Syncing...' : 'Sync Live Ledger'}
          </button>
        </div>
      </div>

      {/* Error state display if backend call fails */}
      {error ? (
        <div className="dash-error-panel" role="alert">
          <div className="dash-error-header">
            <span className="badge-pill-danger">Service Unavailable</span>
            <h3>Unable to Load Stock Inventory</h3>
          </div>
          <p className="dash-error-message">
            <strong>Error details:</strong> {error}
          </p>
          <p className="dash-error-help">
            The frontend could not connect to <code>/api/inventory/items</code>. Please ensure the Spring Boot server is running on <code>http://localhost:8080</code> and connected to the Neon PostgreSQL database.
          </p>
          <button 
            type="button" 
            className="primary-button" 
            onClick={loadData}
            disabled={loading}
          >
            {loading ? 'Connecting...' : 'Retry Connection'}
          </button>
        </div>
      ) : (
        <>
          {/* Summary KPI Cards */}
      <div className="inventory-stats-strip">
        <div className="inv-stat-card">
          <span className="inv-stat-label">Total Tracked Items</span>
          <strong className="inv-stat-val">{stats.total} SKUs</strong>
        </div>
        <div className="inv-stat-card">
          <span className="inv-stat-label">Critical Alerts (&le; 35%)</span>
          <strong className="inv-stat-val text-danger">{stats.critical} Items</strong>
        </div>
        <div className="inv-stat-label">
          <div className="inv-stat-card">
            <span className="inv-stat-label">Low Stock Reserves</span>
            <strong className="inv-stat-val text-warning">{stats.low} Items</strong>
          </div>
        </div>
        <div className="inv-stat-card">
          <span className="inv-stat-label">Sufficient Stock</span>
          <strong className="inv-stat-val text-basil">{stats.sufficient} Items</strong>
        </div>
      </div>

      {/* Search & Filter Controls Card */}
      <div className="inventory-controls-card">
        <div className="inv-search-row">
          <input
            type="search"
            className="inv-search-input"
            placeholder="Search by ingredient name, category, or supplier..."
            value={searchTerm}
            onChange={e => setSearchTerm(e.target.value)}
          />

          <div className="inv-sort-select-wrap">
            <label htmlFor="inv-sort-select">Order By:</label>
            <select
              id="inv-sort-select"
              className="inv-select"
              value={`${sortField}-${sortOrder}`}
              onChange={e => {
                const [f, o] = e.target.value.split('-') as [SortField, SortOrder]
                setSortField(f)
                setSortOrder(o)
              }}
            >
              <option value="status-ASC">Status (Critical first)</option>
              <option value="status-DESC">Status (Sufficient first)</option>
              <option value="stock-ASC">Current Stock (Lowest first)</option>
              <option value="stock-DESC">Current Stock (Highest first)</option>
              <option value="deficit-ASC">Deficit (Highest first)</option>
              <option value="reorder-DESC">Reorder Level (High to Low)</option>
              <option value="name-ASC">Item Name (A to Z)</option>
              <option value="category-ASC">Category (A to Z)</option>
            </select>
          </div>
        </div>

        {/* Category Filter Pills */}
        <div className="filter-pills-row">
          <span className="filter-section-label">Category:</span>
          {categories.map(cat => (
            <button
              key={cat}
              type="button"
              className={`inv-filter-btn ${selectedCategory === cat ? 'active' : ''}`}
              onClick={() => setSelectedCategory(cat)}
            >
              {cat}
            </button>
          ))}
        </div>

        {/* Status Filter Pills */}
        <div className="filter-pills-row">
          <span className="filter-section-label">Status:</span>
          {['All', 'Critical', 'Low Stock', 'Sufficient'].map(st => (
            <button
              key={st}
              type="button"
              className={`inv-filter-btn ${selectedStatus === st ? 'active' : ''}`}
              onClick={() => setSelectedStatus(st)}
            >
              {st}
            </button>
          ))}
        </div>
      </div>

      {/* Main Table */}
      <div className="inv-table-card">
        <div className="inv-table-card-header">
          <h3>Stock Ledger ({processedItems.length} items shown)</h3>
        </div>

        <div className="table-responsive">
          <table className="inv-table">
            <thead>
              <tr>
                <th
                  className="sortable-th"
                  onClick={() => toggleSort('name')}
                  title="Click to sort by Name"
                >
                  Item & Supplier
                  {sortField === 'name' && (
                    <span className="sort-indicator">{sortOrder === 'ASC' ? '▲' : '▼'}</span>
                  )}
                </th>
                <th
                  className="sortable-th"
                  onClick={() => toggleSort('category')}
                  title="Click to sort by Category"
                >
                  Category
                  {sortField === 'category' && (
                    <span className="sort-indicator">{sortOrder === 'ASC' ? '▲' : '▼'}</span>
                  )}
                </th>
                <th
                  className="sortable-th"
                  onClick={() => toggleSort('stock')}
                  title="Click to sort by Current Stock"
                >
                  Current Stock
                  {sortField === 'stock' && (
                    <span className="sort-indicator">{sortOrder === 'ASC' ? '▲' : '▼'}</span>
                  )}
                </th>
                <th
                  className="sortable-th"
                  onClick={() => toggleSort('reorder')}
                  title="Click to sort by Reorder Level"
                >
                  Reorder Level & Deficit
                  {sortField === 'reorder' && (
                    <span className="sort-indicator">{sortOrder === 'ASC' ? '▲' : '▼'}</span>
                  )}
                </th>
                <th
                  className="sortable-th"
                  onClick={() => toggleSort('status')}
                  title="Click to sort by Status"
                >
                  Status
                  {sortField === 'status' && (
                    <span className="sort-indicator">{sortOrder === 'ASC' ? '▲' : '▼'}</span>
                  )}
                </th>
                <th>Restock Action</th>
              </tr>
            </thead>
            <tbody>
              {processedItems.length === 0 ? (
                <tr>
                  <td colSpan={6} className="empty-inventory-state">
                    No inventory items match the current search or filters.
                  </td>
                </tr>
              ) : (
                processedItems.map(item => {
                  const isHealthy = item.stockQuantity >= item.reorderLevel
                  const ratio = item.reorderLevel > 0 ? item.stockQuantity / item.reorderLevel : 1
                  const isCritical = !isHealthy && ratio <= 0.35
                  const deficit = !isHealthy ? item.reorderLevel - item.stockQuantity : null
                  const customQty = customQuantities[item.id] ?? 50

                  return (
                    <tr key={item.id} className={isCritical ? 'row-critical' : ''}>
                      <td>
                        <strong>{item.itemName}</strong>
                        <div className="sub-text">Supplier: {item.supplier}</div>
                        <div className="last-restocked-date">
                          Last Restocked: {item.lastRestocked}
                        </div>
                      </td>
                      <td>
                        <span className="category-tag">{item.category}</span>
                      </td>
                      <td>
                        <strong
                          className={`stock-number ${
                            isHealthy ? 'text-basil' : isCritical ? 'text-danger' : 'text-warning'
                          }`}
                        >
                          {item.stockQuantity}
                        </strong>{' '}
                        <small>{item.unit}</small>
                      </td>
                      <td>
                        <div>
                          <strong>{item.reorderLevel}</strong> <small>{item.unit}</small>
                        </div>
                        {deficit !== null ? (
                          <div className="sub-text text-danger">Deficit: -{deficit}</div>
                        ) : (
                          <div className="sub-text text-basil">Deficit: --</div>
                        )}
                      </td>
                      <td>
                        <span
                          className={`status-pill ${
                            isHealthy ? 'pill-ok' : isCritical ? 'pill-critical' : 'pill-warning'
                          }`}
                        >
                          {isHealthy ? 'SUFFICIENT' : isCritical ? 'CRITICAL' : 'LOW'}
                        </span>
                      </td>
                      <td>
                        <div className="restock-action-cell">
                          {/* Quick preset buttons */}
                          {[10, 25, 50, 100].map(qty => (
                            <button
                              key={qty}
                              type="button"
                              className="quick-amount-btn"
                              onClick={() => handleRestock(item.id, qty, item.itemName)}
                              title={`Add ${qty} ${item.unit}`}
                            >
                              +{qty}
                            </button>
                          ))}

                          {/* Custom amount input */}
                          <div className="custom-restock-wrap">
                            <input
                              type="number"
                              min={1}
                              className="custom-qty-input"
                              value={customQty}
                              onChange={e =>
                                setCustomQuantities({
                                  ...customQuantities,
                                  [item.id]: parseInt(e.target.value) || 0,
                                })
                              }
                            />
                            <button
                              type="button"
                              className="custom-apply-btn"
                              onClick={() =>
                                handleRestock(item.id, customQty, item.itemName)
                              }
                            >
                              Add
                            </button>
                          </div>
                        </div>
                      </td>
                    </tr>
                  )
                })
              )}
            </tbody>
          </table>
        </div>
      </div>
      </>
      )}
    </div>
  )
}
