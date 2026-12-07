import { api } from '../api'

/** Swagger UI served by the backend (springdoc). The spec it loads is ADMIN/MANAGER only. */
export const API_MAP_URL = '/swagger-ui/index.html'

/**
 * Opens the API map in a new tab. Swagger UI reuses the access token from localStorage,
 * so call an authenticated endpoint first: api() refreshes an expired token on the way.
 * The tab is opened before the request so the browser does not block it as a pop-up.
 */
export async function openApiMap(): Promise<void> {
  const tab = window.open('about:blank', '_blank')
  try {
    await api('/me')
  } catch (err) {
    tab?.close()
    throw err
  }
  if (tab) {
    tab.opener = null
    tab.location.href = API_MAP_URL
  } else {
    window.location.href = API_MAP_URL
  }
}
