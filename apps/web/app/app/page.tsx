"use client";

import { useEffect, useState } from "react";
import { panelRequest } from "@/lib/api";

export default function AppHome() {
  const [data, setData] = useState<{day:string;confirmed:number;slots:number}|null>(null);
  useEffect(() => {
    panelRequest("/app/occupancy").then(setData).catch(() => setData(null));
  }, []);
  return (
    <main className="max-w-5xl mx-auto px-4 py-10">
      <h1 className="text-3xl font-semibold">Ocupación de hoy</h1>
      {data && (
        <p className="mt-3 text-zinc-600">
          {data.confirmed} confirmadas de {data.slots} franjas
        </p>
      )}
      <p className="mt-3 text-zinc-600">Abre el panel desde los enlaces de administración.</p>
      <nav className="mt-8 grid gap-3 sm:grid-cols-2">
        <a className="border p-4" href="/app/resources">Recursos</a>
        <a className="border p-4" href="/app/bookings">Reservas</a>
        <a className="border p-4" href="/app/waitlist">Lista de espera</a>
        <a className="border p-4" href="/app/rules">Reglas</a>
        <a className="border p-4" href="/app/settings">Configuración</a>
      </nav>
    </main>
  );
}
