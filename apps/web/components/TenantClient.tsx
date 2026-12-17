"use client";

import { useEffect, useState } from "react";
import { useDispatch, useSelector } from "react-redux";
import { ApiError, confirmHold, listOffers } from "@/lib/api";
import { clearHold, setConfirmed } from "@/store/slices/hold";
import { offerCleared, offerReceived } from "@/store/slices/waitlistOffer";
import { loadAvailability, setAvailabilityFilters } from "@/store/slices/slots";
import type { RootState, AppDispatch } from "@/store";
import { SlotGrid } from "@/components/SlotGrid";
import { Countdown } from "@/components/Countdown";

export default function TenantClient({ slug }: { slug: string }) {
  const dispatch: AppDispatch = useDispatch();
  const slots = useSelector((state: RootState) => state.availability.items);
  const hold = useSelector((state: RootState) => state.bookingSession);
  const waitlistOffer = useSelector((state: RootState) => state.waitlistOffer);
  const [waitlistEmail, setWaitlistEmail] = useState("");
  const [confirmError, setConfirmError] = useState<string | null>(null);
  const [sport, setSport] = useState("");

  useEffect(() => {
    if (!waitlistEmail) return;
    const poll = async () => {
      try {
        const offers = await listOffers(slug, waitlistEmail);
        if (Array.isArray(offers) && offers.length > 0) {
          const offer = offers[0];
          dispatch(offerReceived({
            holdToken: offer.holdToken,
            slotId: offer.slotId,
            expiresAt: offer.expiresAt,
          }));
        }
      } catch {}
    };
    poll();
    const timer = setInterval(poll, 3000);
    return () => clearInterval(timer);
  }, [slug, waitlistEmail, dispatch]);

  const handleConfirm = async () => {
    if (!hold.token) return;
    setConfirmError(null);
    try {
      await confirmHold(slug, hold.token, `confirm-${hold.token}-${Date.now()}`);
      dispatch(setConfirmed());
    } catch (err) {
      if (err instanceof ApiError && err.status === 410) {
        dispatch(clearHold());
        dispatch(offerCleared());
        setConfirmError("El hold venció. Vuelve a elegir un slot.");
      } else if (err instanceof ApiError && err.status === 402) {
        setConfirmError("La cuota del centro impide confirmar esta reserva.");
      } else {
        setConfirmError("No se pudo confirmar la reserva.");
      }
    }
  };

  useEffect(() => {
    let mounted = true;

    const load = async () => {
      if (!mounted) return;
      try {
        await dispatch(loadAvailability({ slug, sport })).unwrap();
      } catch (err) {
        // The availability slice records the rejected status and error.
      }
    };

    load();
    const timer = setInterval(load, 8000);
    return () => {
      mounted = false;
      clearInterval(timer);
    };
  }, [slug, sport, dispatch]);

  return (
    <div className="min-h-screen bg-zinc-50 dark:bg-zinc-900 text-zinc-900 dark:text-zinc-100">
      <header className="border-b border-zinc-200 dark:border-zinc-800 bg-white/50 dark:bg-black/50 sticky top-0 z-10 backdrop-blur">
        <div className="max-w-6xl mx-auto px-4 py-3 flex items-center gap-3">
          <span className="font-semibold text-blue-600 dark:text-blue-400">SlotQueue</span>
          <span className="text-xs text-zinc-500 dark:text-zinc-400 uppercase tracking-wider">/{slug}</span>
          <span className="ml-auto text-xs text-zinc-400">Actualizando cada 8s</span>
          <select
            value={sport}
            onChange={(event) => {
              setSport(event.target.value);
              dispatch(setAvailabilityFilters({ sport: event.target.value }));
            }}
            className="border rounded px-2 py-1 text-xs"
            aria-label="Filtrar deporte"
          >
            <option value="">Todos los deportes</option>
            <option value="tennis">Tenis</option>
            <option value="padel">Pádel</option>
            <option value="pool">Piscina</option>
            <option value="basketball">Básquet</option>
          </select>
        </div>
      </header>
      <main className="max-w-6xl mx-auto px-4 py-6">
        {slots.length === 0 && hold.status === "idle" && (
          <p className="text-zinc-500 dark:text-zinc-400">Cargando slots…</p>
        )}
        {hold.status === "held" && hold.token && hold.expiresAt && (
          <div className="mb-6 rounded border border-blue-200 bg-blue-50 p-4 flex items-center gap-3">
            <span className="text-sm font-medium text-blue-900">Reserva activa</span>
            <Countdown expiresAt={hold.expiresAt} onExpire={() => dispatch(clearHold())} />
            <span className="ml-auto text-xs text-blue-700">Token: {hold.token}</span>
            <button
              onClick={() => dispatch(clearHold())}
              className="ml-3 text-xs underline text-blue-600 hover:text-blue-800"
            >
              Descartar
            </button>
            <button
              onClick={handleConfirm}
              className="ml-2 rounded bg-blue-600 px-3 py-1.5 text-xs font-semibold text-white"
            >
              Confirmar reserva
            </button>
          </div>
        )}
        {waitlistOffer.holdToken && waitlistOffer.expiresAt && (
          <div className="mb-6 rounded border border-emerald-200 bg-emerald-50 p-4">
            <div className="flex items-center gap-3">
              <span className="text-sm font-medium text-emerald-900">Tu slot quedó disponible</span>
              <Countdown
                expiresAt={waitlistOffer.expiresAt}
                onExpire={() => dispatch(offerCleared())}
              />
              <button
                onClick={async () => {
                  if (!waitlistOffer.holdToken) return;
                  try {
                    await confirmHold(slug, waitlistOffer.holdToken,
                      `offer-confirm-${waitlistOffer.holdToken}-${Date.now()}`);
                    dispatch(offerCleared());
                  } catch (err) {
                    if (err instanceof ApiError && err.status === 410) {
                      dispatch(offerCleared());
                    }
                  }
                }}
                className="ml-auto rounded bg-emerald-700 px-3 py-1.5 text-xs font-semibold text-white"
              >
                Confirmar oferta
              </button>
            </div>
          </div>
        )}
        {confirmError && (
          <p className="mb-4 text-sm text-red-600">{confirmError}</p>
        )}
        <SlotGrid
          slots={slots}
          slug={slug}
          onWaitlisted={(email) => setWaitlistEmail(email)}
          onConflict={() => dispatch(loadAvailability({ slug, sport }))}
        />
      </main>
    </div>
  );
}
