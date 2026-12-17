export const API_BASE = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";

export class ApiError extends Error {
  status: number;
  body: unknown;

  constructor(status: number, body: unknown) {
    super(typeof body === "string" ? body : `HTTP ${status}`);
    this.status = status;
    this.body = body;
  }
}

async function request(input: RequestInfo | URL, init?: RequestInit): Promise<Response> {
  const res = await fetch(input, {
    ...init,
    headers: { "Content-Type": "application/json", ...(init?.headers ?? {}) },
    cache: "no-store",
  });
  if (!res.ok) {
    const text = await res.text().catch(() => "");
    let body: unknown = text;
    try { body = text ? JSON.parse(text) : null; } catch {}
    throw new ApiError(res.status, body);
  }
  return res;
}

export interface Slot {
  id: string;
  startsAt: string;
  endsAt: string;
}

export async function listSlots(slug: string): Promise<Slot[]> {
  const res = await request(`${API_BASE}/public/${encodeURIComponent(slug)}/slots`);
  return (await res.json()) as Slot[];
}

export interface HoldRequest { slotId: string; email: string; }

export async function createHold(slug: string, body: HoldRequest, idempotencyKey?: string) {
  const traceparent = typeof document !== "undefined"
    ? document.documentElement.dataset.traceparent
    : undefined;
  const res = await request(`${API_BASE}/public/${encodeURIComponent(slug)}/holds`, {
    method: "POST",
    body: JSON.stringify(body),
    headers: {
      ...(idempotencyKey ? { "Idempotency-Key": idempotencyKey } : {}),
      ...(traceparent ? { "traceparent": traceparent } : {}),
    },
  });
  return res.json();
}

export async function confirmHold(slug: string, token: string, idempotencyKey?: string) {
  const res = await request(`${API_BASE}/public/${encodeURIComponent(slug)}/holds/${encodeURIComponent(token)}/confirm`, {
    method: "POST",
    headers: idempotencyKey ? { "Idempotency-Key": idempotencyKey } : {},
  });
  return res.json();
}

export async function releaseHold(slug: string, token: string) {
  const res = await request(`${API_BASE}/public/${encodeURIComponent(slug)}/holds/${encodeURIComponent(token)}`, {
    method: "DELETE",
  });
  return res.json();
}

export async function joinWaitlist(slug: string, slotId: string, email: string) {
  const res = await request(`${API_BASE}/public/${encodeURIComponent(slug)}/waitlist?slotId=${encodeURIComponent(slotId)}&email=${encodeURIComponent(email)}`, {
    method: "POST",
  });
  return res.json();
}

export async function listOffers(slug: string, email: string) {
  const res = await request(`${API_BASE}/public/${encodeURIComponent(slug)}/me/offers?email=${encodeURIComponent(email)}`);
  return res.json();
}

export async function getAvailability(slug: string, sport?: string) {
  const params = new URLSearchParams();
  if (sport) params.set("sport", sport);
  const res = await request(`${API_BASE}/public/${encodeURIComponent(slug)}/availability?${params.toString()}`);
  return res.json();
}

export async function panelRequest(path: string, init?: RequestInit) {
  const res = await fetch(`${API_BASE}${path}`, {
    ...init,
    credentials: "include",
    headers: { "Content-Type": "application/json", ...(init?.headers ?? {}) },
    cache: "no-store",
  });
  if (!res.ok) throw new ApiError(res.status, await res.text());
  return res.json();
}
