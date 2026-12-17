"use client";

import { useState, useCallback } from "react";
import { ApiError, createHold, joinWaitlist } from "@/lib/api";
import { useDispatch } from "react-redux";
import type { AppDispatch } from "@/store";
import { setHold, setError as setHoldError, conflictReceived } from "@/store/slices/hold";

export interface HoldFormProps {
  slug: string;
  slotId: string;
  onConfirmed: (result: { holdToken: string; expiresAt: string }) => void;
  onWaitlisted?: (email: string) => void;
  onConflict?: () => void;
}

export function HoldForm({ slug, slotId, onConfirmed, onWaitlisted, onConflict }: HoldFormProps) {
  const [email, setEmail] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const dispatch: AppDispatch = useDispatch();

  const handleSubmit = useCallback(async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      const key = `hold-${slotId}-${email}-${Date.now()}`;
      const result = await createHold(slug, { slotId, email }, key);
      dispatch(setHold({ slotId, token: result.holdToken, email, expiresAt: result.expiresAt }));
      onConfirmed({ holdToken: result.holdToken, expiresAt: result.expiresAt });
    } catch (err) {
      let message = "No se pudo retener el slot";
      if (err instanceof ApiError && err.status === 409) {
        dispatch(conflictReceived());
        onConflict?.();
        try {
          await joinWaitlist(slug, slotId, email);
          onWaitlisted?.(email);
          message = "Acaba de ocuparse. Te agregamos a la lista de espera.";
        } catch {
          message = "Acaba de ocuparse. No se pudo agregar a la lista de espera.";
        }
      } else if (err instanceof ApiError && err.status === 402) {
        message = "La cuota del centro impide confirmar esta reserva.";
      } else if (err instanceof ApiError && err.status === 410) {
        message = "El hold venció. Elige otro slot.";
      } else {
        message = err instanceof Error ? err.message : "No se pudo crear la reserva";
      }
      setError(message);
      dispatch(setHoldError(message));
    } finally {
      setLoading(false);
    }
  }, [slug, slotId, email, onConfirmed, onWaitlisted, onConflict, dispatch]);

  return (
    <form onSubmit={handleSubmit} className="flex flex-col gap-2">
      <input
        type="email"
        value={email}
        onChange={(e) => setEmail(e.target.value)}
        placeholder="Tu correo"
        className="rounded border border-zinc-300 dark:border-zinc-700 px-3 py-2 text-zinc-900 dark:text-white focus:outline-none focus:ring-2 focus:ring-blue-500"
        required
      />
      <button
        type="submit"
        disabled={loading}
        className="rounded bg-blue-600 px-4 py-2 text-white disabled:opacity-50 hover:bg-blue-700"
      >
        {loading ? "Reservando…" : "Reservar slot"}
      </button>
      {error && <p className="text-sm text-red-600">{error}</p>}
    </form>
  );
}
