let isRefreshing = false
let refreshQueue: Array<(token: string | null) => void> = []

function processQueue(newToken: string | null) {
  refreshQueue.forEach(cb => cb(newToken))
  refreshQueue = []
}

export async function api<T>(path: string, options: RequestInit = {}): Promise<T> {
  const token = localStorage.getItem('token')
  const headers = new Headers(options.headers || {})
  if (!headers.has('Content-Type') && !(options.body instanceof FormData)) {
    headers.set('Content-Type', 'application/json')
  }
  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`)
  }

  const res = await fetch(`/api${path}`, {
    ...options,
    headers,
  })

  // Handle automatic token refresh when access token has expired (401)
  if (res.status === 401 && !path.startsWith('/auth/')) {
    const refreshToken = localStorage.getItem('refreshToken')
    if (refreshToken) {
      if (!isRefreshing) {
        isRefreshing = true
        try {
          const refreshRes = await fetch('/api/auth/refresh', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ refreshToken }),
          })

          if (refreshRes.ok) {
            const data = await refreshRes.json()
            localStorage.setItem('token', data.token)
            if (data.refreshToken) {
              localStorage.setItem('refreshToken', data.refreshToken)
            }
            processQueue(data.token)
            // Retry current request with new token
            const retryHeaders = new Headers(options.headers || {})
            if (!retryHeaders.has('Content-Type') && !(options.body instanceof FormData)) {
              retryHeaders.set('Content-Type', 'application/json')
            }
            retryHeaders.set('Authorization', `Bearer ${data.token}`)
            return api<T>(path, { ...options, headers: retryHeaders })
          } else {
            processQueue(null)
            window.dispatchEvent(new Event('auth:logout'))
          }
        } catch {
          processQueue(null)
          window.dispatchEvent(new Event('auth:logout'))
        } finally {
          isRefreshing = false
        }
      } else {
        // Wait for active refresh to finish
        return new Promise<T>((resolve, reject) => {
          refreshQueue.push(newToken => {
            if (newToken) {
              const retryHeaders = new Headers(options.headers || {})
              if (!retryHeaders.has('Content-Type') && !(options.body instanceof FormData)) {
                retryHeaders.set('Content-Type', 'application/json')
              }
              retryHeaders.set('Authorization', `Bearer ${newToken}`)
              api<T>(path, { ...options, headers: retryHeaders }).then(resolve).catch(reject)
            } else {
              reject(new Error('Session expired, please log in again'))
            }
          })
        })
      }
    }
  }

  if (!res.ok) {
    const err = await res.json().catch(() => ({}))
    throw new Error(err.message || `Error ${res.status}`)
  }
  return res.status === 204 ? (undefined as T) : res.json()
}
