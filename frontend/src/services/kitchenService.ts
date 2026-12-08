import { api } from '../api'
import type { KitchenTicket } from '../types/restaurant'

export async function getKitchenTickets(): Promise<KitchenTicket[]> {
  return await api<KitchenTicket[]>('/kitchen/tickets')
}

export async function advanceLineItemStatus(itemId: string): Promise<KitchenTicket[]> {
  return await api<KitchenTicket[]>(`/kitchen/items/${itemId}/advance`, {
    method: 'PATCH',
  })
}

export async function bumpEntireTicket(orderId: string): Promise<KitchenTicket[]> {
  return await api<KitchenTicket[]>(`/kitchen/tickets/${orderId}/bump`, {
    method: 'POST',
  })
}

export type KitchenStreamCallbacks = {
  onTickets: (tickets: KitchenTicket[]) => void
  onStatusChange?: (connected: boolean) => void
  onError?: (message: string) => void
}

/** Subscribes to /api/kitchen/stream via fetch so Authorization header works without exposing JWT in URLs. */
export function subscribeKitchenStream({
  onTickets,
  onStatusChange,
  onError,
}: KitchenStreamCallbacks): () => void {
  const controller = new AbortController()
  let reconnectTimer: number | null = null
  let stopped = false

  async function tryRefreshToken(): Promise<string | null> {
    const refreshToken = localStorage.getItem('refreshToken')
    if (!refreshToken) return null
    try {
      const refreshRes = await fetch('/api/auth/refresh', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken }),
        signal: controller.signal,
      })
      if (!refreshRes.ok) return null
      const data = await refreshRes.json()
      localStorage.setItem('token', data.token)
      if (data.refreshToken) localStorage.setItem('refreshToken', data.refreshToken)
      return data.token
    } catch {
      return null
    }
  }

  function scheduleReconnect() {
    if (stopped || controller.signal.aborted) return
    reconnectTimer = window.setTimeout(() => {
      connect()
    }, 3000)
  }

  async function connect(retriedAuth = false) {
    if (stopped || controller.signal.aborted) return
    const token = localStorage.getItem('token')

    try {
      const res = await fetch('/api/kitchen/stream', {
        method: 'GET',
        headers: {
          Accept: 'text/event-stream',
          ...(token ? { Authorization: `Bearer ${token}` } : {}),
        },
        signal: controller.signal,
      })

      if (res.status === 401 && !retriedAuth) {
        const refreshed = await tryRefreshToken()
        if (refreshed) {
          return connect(true)
        }
        window.dispatchEvent(new Event('auth:logout'))
        onStatusChange?.(false)
        onError?.('Session expired. Please log in again.')
        return
      }

      if (!res.ok || !res.body) {
        onStatusChange?.(false)
        onError?.(`Stream error (${res.status})`)
        scheduleReconnect()
        return
      }

      onStatusChange?.(true)
      const reader = res.body.getReader()
      const decoder = new TextDecoder('utf-8')
      let buffer = ''

      while (!stopped) {
        const { done, value } = await reader.read()
        if (done) break

        buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n')
        let boundary = buffer.indexOf('\n\n')
        while (boundary !== -1) {
          const rawEvent = buffer.slice(0, boundary)
          buffer = buffer.slice(boundary + 2)
          handleRawEvent(rawEvent)
          boundary = buffer.indexOf('\n\n')
        }
      }

      onStatusChange?.(false)
      scheduleReconnect()
    } catch (err) {
      if (stopped || controller.signal.aborted) return
      onStatusChange?.(false)
      onError?.(err instanceof Error ? err.message : 'Kitchen SSE connection lost')
      scheduleReconnect()
    }
  }

  function handleRawEvent(rawEvent: string) {
    let eventName = 'message'
    const dataLines: string[] = []

    for (const line of rawEvent.split('\n')) {
      if (!line || line.startsWith(':')) continue // skip empty lines and SSE keepalive comments
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim()
      } else if (line.startsWith('data:')) {
        dataLines.push(line.slice(5).trimStart())
      }
    }

    if (dataLines.length === 0) return
    if (eventName === 'tickets' || eventName === 'message') {
      try {
        const parsed = JSON.parse(dataLines.join('\n')) as KitchenTicket[]
        if (Array.isArray(parsed)) {
          onTickets(parsed)
        }
      } catch {
        // ignore malformed chunk
      }
    }
  }

  connect()

  return () => {
    stopped = true
    if (reconnectTimer !== null) {
      clearTimeout(reconnectTimer)
    }
    controller.abort()
  }
}
