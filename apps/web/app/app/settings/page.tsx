import { cookies } from "next/headers";

export const instant = false;

export default async function SettingsPage() {
  const cookieStore = await cookies();
  const base = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";
  let settings: any = null;
  try {
    const response = await fetch(`${base}/app/settings`, {
      headers: { Cookie: cookieStore.toString() },
      cache: "no-store",
    });
    if (response.ok) settings = await response.json();
  } catch {}
  return (
    <main className="max-w-5xl mx-auto px-4 py-10">
      <h1 className="text-3xl font-semibold">Plan y cuotas</h1>
      {settings && (
        <p className="mt-3">Plan {settings.plan} — {settings.monthlyPriceUsd} USD/mes — {settings.maxResources} recursos</p>
      )}
      <div className="mt-6 grid gap-3 sm:grid-cols-3">
        <div className="border p-4"><strong>Starter</strong><br />49 / mes</div>
        <div className="border p-4"><strong>Pro</strong><br />149 / mes</div>
        <div className="border p-4"><strong>Enterprise</strong><br />Desde 499 / mes</div>
      </div>
    </main>
  );
}
