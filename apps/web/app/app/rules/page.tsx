"use client";

import { useEffect, useState } from "react";
import { panelRequest } from "@/lib/api";

export default function RulesPage() {
  const [locationId, setLocationId] = useState("");
  const [items, setItems] = useState<any[]>([]);
  useEffect(() => {
    if (!locationId) return;
    panelRequest(`/app/rules?locationId=${locationId}`).then(setItems).catch(() => setItems([]));
  }, [locationId]);
  return (
    <main className="max-w-5xl mx-auto px-4 py-10">
      <h1 className="text-3xl font-semibold">Reglas de prioridad</h1>
      <input className="mt-6 border p-2" value={locationId} onChange={(e) => setLocationId(e.target.value)} placeholder="UUID de sede" />
      <div className="mt-4 grid gap-2">
        {items.map((item) => (
          <div key={item.id} className="border p-3">{item.type} — peso {item.weight}</div>
        ))}
      </div>
    </main>
  );
}
