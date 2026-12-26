const TOKEN_KEY = 'room-booking-token';

export class ApiError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

export const isLoggedIn = () => localStorage.getItem(TOKEN_KEY) !== null;

export function logOut() {
  localStorage.removeItem(TOKEN_KEY);
}

export async function logIn(email, password) {
  // Drop an old token first: the server refuses a bad token even on the login URL
  logOut();
  const { token } = await request('/api/auth/login', { method: 'POST', body: { email, password } });
  localStorage.setItem(TOKEN_KEY, token);
}

export async function request(path, { method = 'GET', body } = {}) {
  const headers = {};
  const token = localStorage.getItem(TOKEN_KEY);
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body) headers['Content-Type'] = 'application/json';

  let response;
  try {
    response = await fetch(path, { method, headers, body: body && JSON.stringify(body) });
  } catch {
    throw new ApiError('OFFLINE', 'Can’t reach the server. Check your internet connection and try again.');
  }
  if (response.status === 204) return null;

  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new ApiError(data.code ?? 'UNKNOWN', data.detail ?? 'Something went wrong on the server. Try again.');
  }
  return data;
}
