"use client";

import { useState } from "react";
import type { Slot } from "@/lib/api";
import { HoldForm } from "./HoldForm";

export interface SlotGridProps {
  slots: Slot[];
  slug: string;
  onWaitlisted?: (email: string) => void;
  onConflict?: () => void;
}

export function SlotGrid({ slots, slug, onWaitlisted, onConflict }: SlotGridProps) {
  const [selected, setSelected] = useState<string | null>(null);
  const [retaining, setRetaining] = useState<string | null>(null);

  return (
    <section className="mt-8">
      <h2 className="text-lg font-semibold text-zinc-900 dark:text-zinc-100 mb-4">Slots disponibles</h2>
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
        {slots.length === 0 ? (
          <p className="text-zinc-500 dark:text-zinc-400">No hay slots disponibles.</p>
        ) : (
          slots.map((s) => {
            const starts = new Date(s.startsAt).toLocaleString("es-CO", {
              weekday: "short",
              day: "numeric",
              hour: "2-digit",
              minute: "2-digit",
            });
            return (
              <article
                key={s.id}
                className={`rounded border p-4 flex flex-col justify-between ${
                  selected === s.id ? "border-blue-600 bg-blue-50" : "border-zinc-200 dark:border-zinc-700 dark:bg-zinc-900"
                }`}
              >
                <div>
                  <div className="text-xs font-medium text-zinc-500 dark:text-zinc-400 uppercase tracking-wider">{starts}</div>
                  <div className="text-sm font-semibold text-zinc-900 dark:text-zinc-100 mt-1">{new Date(s.startsAt).toLocaleTimeString("es-CO", { hour: "2-digit", minute: "2-digit" })}</div>
                </div>
                <button
                  onClick={() => {
                    setRetaining(s.id);
                    setSelected(selected === s.id ? null : s.id);
                    setTimeout(() => setRetaining(null), 300);
                  }}
                  disabled={selected !== null && selected !== s.id}
                  className={`mt-3 rounded px-3 py-1.5 text-xs font-semibold transition-colors ${
                    selected === s.id ? "bg-blue-600 text-white" : "bg-zinc-100 text-zinc-600 dark:bg-zinc-800 dark:text-zinc-300 hover:bg-zinc-200 dark:hover:bg-zinc-700"
                  }`}
                >
                  {retaining === s.id ? "Reteniendo…" : selected === s.id ? "Seleccionado" : "Elegir"}
                </button>
                {selected === s.id && (
                  <div className="mt-3 pt-3 border-t border-zinc-200 dark:border-zinc-700">
                    <HoldForm
                      slug={slug}
                      slotId={s.id}
                      onConfirmed={() => setSelected(null)}
                      onWaitlisted={onWaitlisted}
                      onConflict={onConflict}
                    />
                  </div>
                )}
              </article>
            );
          })
        )}
      </div>
    </section>
  );
}
