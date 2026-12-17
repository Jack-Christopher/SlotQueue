import { cookies } from "next/headers";

export const instant = false;

export default async function BookingsPage() {
  const cookieStore = await cookies();
  const base = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";
  let items: any[] = [];
  try {
    const response = await fetch(`${base}/app/bookings`, {
      headers: { Cookie: cookieStore.toString() },
      cache: "no-store",
    });
    if (response.ok) items = await response.json();
  } catch {}
  return (
    <main className="max-w-5xl mx-auto px-4 py-10">
      <h1 className="text-3xl font-semibold">Reservas</h1>
      <div className="mt-6 grid gap-2">
        {items.map((item) => (
          <div key={item.id} className="border p-3 flex gap-3 items-center">
            <span>{item.email} — {item.status}</span>
          </div>
        ))}
      </div>
    </main>
  );
}
