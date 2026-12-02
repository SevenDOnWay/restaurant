import { useCallback, useEffect, useState, type FormEvent } from 'react'
import '../styles/menu-admin.css'
import {
  createMenuItem, deleteMenuItem, getCategories, searchMenuItems, updateMenuItem,
  type Category, type MenuItem, type MenuItemInput, type Page,
} from '../services/menuService'

const emptyFilters = {
  keyword: '', categoryId: '', minPrice: '', maxPrice: '', available: '', vegetarian: '', spicy: '',
}

const emptyForm: MenuItemInput = {
  sku: '', name: '', description: '', categoryId: 0, price: 0, costPrice: 0,
  preparationTimeMinutes: 10, calories: null, vegetarian: false, spiceLevel: 0, available: true, imageUrl: '',
}

export default function MenuManagement() {
  const [categories, setCategories] = useState<Category[]>([])
  const [data, setData] = useState<Page<MenuItem> | null>(null)
  const [filters, setFilters] = useState(emptyFilters)
  const [sort1, setSort1] = useState('name:asc')
  const [sort2, setSort2] = useState('')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [editing, setEditing] = useState<{ id: number | null; values: MenuItemInput } | null>(null)
  const [deleting, setDeleting] = useState<MenuItem | null>(null)
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [version, setVersion] = useState(0)

  useEffect(() => {
    getCategories().then(setCategories).catch((e: Error) => setError(e.message))
  }, [])

  const query = useCallback(() => {
    const q = new URLSearchParams({ page: String(page), size: String(size) })
    Object.entries(filters).forEach(([key, value]) => { if (value) q.set(key, value) })
    q.append('sort', sort1)
    if (sort2) q.append('sort', sort2)
    return q
  }, [filters, sort1, sort2, page, size])

  useEffect(() => {
    let cancelled = false
    const timer = setTimeout(() => {
      searchMenuItems(query())
        .then(result => {
          if (cancelled) return
          // The last row of the last page may have just been deleted
          if (result.content.length === 0 && result.page > 0) setPage(result.page - 1)
          setData(result)
          setError('')
        })
        .catch((e: Error) => { if (!cancelled) setError(e.message) })
    }, 300)
    return () => { cancelled = true; clearTimeout(timer) }
  }, [query, version])

  useEffect(() => {
    if (!message) return
    const timer = setTimeout(() => setMessage(''), 3000)
    return () => clearTimeout(timer)
  }, [message])

  function setFilter(key: keyof typeof emptyFilters, value: string) {
    setFilters({ ...filters, [key]: value })
    setPage(0)
  }

  function setField<K extends keyof MenuItemInput>(key: K, value: MenuItemInput[K]) {
    setEditing(current => current && { ...current, values: { ...current.values, [key]: value } })
  }

  async function save(event: FormEvent) {
    event.preventDefault()
    if (!editing) return
    setBusy(true)
    setError('')
    try {
      if (editing.id === null) await createMenuItem(editing.values)
      else await updateMenuItem(editing.id, editing.values)
      setEditing(null)
      setMessage('Menu item saved')
      setVersion(v => v + 1)
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
    }
  }

  async function confirmDelete() {
    if (!deleting) return
    setBusy(true)
    try {
      await deleteMenuItem(deleting.id)
      setMessage(`Deleted ${deleting.name}`)
      setVersion(v => v + 1)
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setDeleting(null)
      setBusy(false)
    }
  }

  const sortOptions = [
    ['name:asc', 'Name A–Z'], ['name:desc', 'Name Z–A'], ['price:asc', 'Price low–high'],
    ['price:desc', 'Price high–low'], ['preparationTimeMinutes:asc', 'Fastest to prepare'],
    ['updatedAt:desc', 'Recently updated'],
  ]
  const yesNo = (key: 'available' | 'vegetarian' | 'spicy', label: string) => (
    <label>{label}
      <select value={filters[key]} onChange={e => setFilter(key, e.target.value)}>
        <option value="">All</option><option value="true">Yes</option><option value="false">No</option>
      </select>
    </label>
  )
  const first = data && data.totalElements > 0 ? data.page * data.size + 1 : 0
  const last = data ? data.page * data.size + data.content.length : 0
  const form = editing?.values

  return (
    <div className="menu-admin">
      <header>
        <h1>Menu management</h1>
        <button type="button" className="primary-button"
          onClick={() => { setError(''); setEditing({ id: null, values: { ...emptyForm, categoryId: categories[0]?.id ?? 0 } }) }}>
          Add item
        </button>
      </header>

      <div className="menu-admin-filters">
        <label>Search<input type="search" placeholder="Name or SKU" value={filters.keyword}
          onChange={e => setFilter('keyword', e.target.value)} /></label>
        <label>Category
          <select value={filters.categoryId} onChange={e => setFilter('categoryId', e.target.value)}>
            <option value="">All</option>
            {categories.map(c => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
        </label>
        <label>Min price<input type="number" min="0" value={filters.minPrice} onChange={e => setFilter('minPrice', e.target.value)} /></label>
        <label>Max price<input type="number" min="0" value={filters.maxPrice} onChange={e => setFilter('maxPrice', e.target.value)} /></label>
        {yesNo('available', 'Available')}
        {yesNo('vegetarian', 'Vegetarian')}
        {yesNo('spicy', 'Spicy')}
        <label>Sort by
          <select value={sort1} onChange={e => { setSort1(e.target.value); setPage(0) }}>
            {sortOptions.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        </label>
        <label>Then by
          <select value={sort2} onChange={e => { setSort2(e.target.value); setPage(0) }}>
            <option value="">None</option>
            {sortOptions.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        </label>
        <button type="button" onClick={() => { setFilters(emptyFilters); setPage(0) }}>Clear filters</button>
      </div>

      {error && !editing && <p className="menu-admin-error" role="alert">{error}</p>}
      {message && <p className="menu-admin-toast" role="status">{message}</p>}

      <div className="menu-admin-table">
        <table>
          <thead><tr><th>SKU</th><th>Name</th><th>Category</th><th>Price</th><th>Cost</th><th>Prep</th><th>Available</th><th>Actions</th></tr></thead>
          <tbody>
            {data?.content.map(item => (
              <tr key={item.id}>
                <td>{item.sku}</td><td>{item.name}</td><td>{item.categoryName}</td>
                <td>{item.price.toLocaleString('vi-VN')}₫</td><td>{item.costPrice.toLocaleString('vi-VN')}₫</td>
                <td>{item.preparationTimeMinutes} min</td><td>{item.available ? 'Yes' : 'No'}</td>
                <td>
                  <button type="button" onClick={() => { setError(''); setEditing({ id: item.id, values: item }) }}>Edit</button>
                  <button type="button" className="danger" onClick={() => setDeleting(item)}>Delete</button>
                </td>
              </tr>
            ))}
            {(!data || data.content.length === 0) && <tr><td colSpan={8}>{data ? 'No items match these filters.' : 'Loading…'}</td></tr>}
          </tbody>
        </table>
      </div>

      <footer>
        <span>Showing {first}–{last} of {data?.totalElements ?? 0}</span>
        <label>Per page
          <select value={size} onChange={e => { setSize(Number(e.target.value)); setPage(0) }}>
            {[10, 20, 50, 100].map(n => <option key={n}>{n}</option>)}
          </select>
        </label>
        <button type="button" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
        <button type="button" disabled={!data || page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
      </footer>

      {editing && form && (
        <div className="menu-admin-backdrop">
          <form className="menu-admin-dialog" onSubmit={save} role="dialog" aria-modal="true" aria-label="Menu item form">
            <h2>{editing.id === null ? 'Add item' : 'Edit item'}</h2>
            {error && <p className="menu-admin-error" role="alert">{error}</p>}
            <label>SKU<input required maxLength={9} pattern="[A-Z]{2,4}-[0-9]{3,4}" title="Example: ABC-001" placeholder="ABC-001" value={form.sku} onChange={e => setField('sku', e.target.value.toUpperCase())} /></label>
            <label>Name<input required maxLength={100} value={form.name} onChange={e => setField('name', e.target.value)} /></label>
            <label>Category
              <select required value={form.categoryId || ''} onChange={e => setField('categoryId', Number(e.target.value))}>
                <option value="" disabled>Select…</option>
                {categories.map(c => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </label>
            <label>Price<input type="number" required min="0.01" step="0.01" value={form.price} onChange={e => setField('price', Number(e.target.value))} /></label>
            <label>Cost price<input type="number" required min="0" max={form.price} step="0.01" value={form.costPrice} onChange={e => setField('costPrice', Number(e.target.value))} /></label>
            <label>Preparation (minutes)<input type="number" required min="1" max="180" value={form.preparationTimeMinutes} onChange={e => setField('preparationTimeMinutes', Number(e.target.value))} /></label>
            <label>Calories<input type="number" min="0" max="5000" value={form.calories ?? ''} onChange={e => setField('calories', e.target.value === '' ? null : Number(e.target.value))} /></label>
            <label>Spice level (0–5)<input type="number" required min="0" max="5" value={form.spiceLevel} onChange={e => setField('spiceLevel', Number(e.target.value))} /></label>
            <label>Image URL<input maxLength={500} value={form.imageUrl ?? ''} onChange={e => setField('imageUrl', e.target.value)} /></label>
            <label>Description<textarea maxLength={500} value={form.description ?? ''} onChange={e => setField('description', e.target.value)} /></label>
            <label className="check"><input type="checkbox" checked={form.vegetarian} onChange={e => setField('vegetarian', e.target.checked)} />Vegetarian</label>
            <label className="check"><input type="checkbox" checked={form.available} onChange={e => setField('available', e.target.checked)} />Available</label>
            <div className="actions">
              <button type="button" onClick={() => { setEditing(null); setError('') }}>Cancel</button>
              <button type="submit" className="primary-button" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
            </div>
          </form>
        </div>
      )}

      {deleting && (
        <div className="menu-admin-backdrop">
          <div className="menu-admin-dialog" role="alertdialog" aria-modal="true" aria-label="Confirm delete">
            <h2>Delete {deleting.name}?</h2>
            <p>It will disappear from the menu. Past orders are kept.</p>
            <div className="actions">
              <button type="button" onClick={() => setDeleting(null)}>Cancel</button>
              <button type="button" className="danger" disabled={busy} onClick={confirmDelete}>Delete</button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
