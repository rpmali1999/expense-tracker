const TOKEN_KEY = 'et_token';

export const getToken = () => localStorage.getItem(TOKEN_KEY);

export const setToken = (token) => {
  if (token) localStorage.setItem(TOKEN_KEY, token);
  else localStorage.removeItem(TOKEN_KEY);
};

// Change the currency here (ISO 4217 code).
const CURRENCY = 'INR';
const formatter = new Intl.NumberFormat(undefined, { style: 'currency', currency: CURRENCY });
export const money = (value) => formatter.format(Number(value) || 0);

export const currentMonth = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
};

export const today = () => {
  const d = new Date();
  return `${currentMonth()}-${String(d.getDate()).padStart(2, '0')}`;
};

export async function api(path, { method = 'GET', body, params } = {}) {
  const query = params
    ? '?' + new URLSearchParams(Object.entries(params).filter(([, v]) => v !== '' && v != null))
    : '';
  const headers = {};
  const isForm = body instanceof FormData;
  // For file uploads the browser sets the multipart Content-Type (with boundary) itself.
  if (body && !isForm) headers['Content-Type'] = 'application/json';
  if (getToken()) headers.Authorization = `Bearer ${getToken()}`;

  const res = await fetch(`/api${path}${query}`, {
    method,
    headers,
    body: body ? (isForm ? body : JSON.stringify(body)) : undefined,
  });

  if (res.status === 401 && getToken()) {
    setToken(null);
    window.dispatchEvent(new Event('et-logout'));
  }
  if (!res.ok) {
    let message = res.statusText || 'Request failed';
    try {
      message = (await res.json()).error || message;
    } catch {
      /* response had no JSON body */
    }
    throw new Error(message);
  }
  return res.status === 204 ? null : res.json();
}
