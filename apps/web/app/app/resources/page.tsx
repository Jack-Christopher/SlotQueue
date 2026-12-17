"use client";

import { useEffect, useState } from "react";
import { panelRequest } from "@/lib/api";

export default function ResourcesPage() {
  const [items, setItems] = useState<any[]>([]);
  useEffect(() => { panelRequest("/app/resources").then(setItems).catch(() => setItems([])); }, []);
  return (
    <main className="max-w-5xl mx-auto px-4 py-10">
      <h1 className="text-3xl font-semibold">Recursos</h1>
      <div className="mt-6 grid gap-2">
        {items.map((item) => (
          <div key={item.id} className="border p-3">
            {item.sport} — {item.slotMinutes} min — sede {item.locationId}
          </div>
        ))}
      </div>
    </main>
  );
}
