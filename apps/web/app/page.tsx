"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";

export default function Home() {
  const router = useRouter();
  const [slug, setSlug] = useState("club-norte");
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    const s = slug.trim();
    if (!s) {
      setError("Ingresa un slug de club");
      return;
    }
    router.push(`/b/${s}`);
  };

  return (
    <div className="min-h-screen flex items-center justify-center bg-zinc-50 dark:bg-black">
      <form onSubmit={handleSubmit} className="rounded border border-zinc-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 p-8 w-full max-w-md shadow-sm">
        <h1 className="text-2xl font-bold text-zinc-900 dark:text-zinc-100 mb-2">SlotQueue</h1>
        <p className="text-sm text-zinc-500 dark:text-zinc-400 mb-6">Reserva un slot para tu club</p>
        <input
          type="text"
          value={slug}
          onChange={(e) => setSlug(e.target.value)}
          placeholder="club-norte"
          className="w-full rounded border border-zinc-300 dark:border-zinc-700 px-3 py-2 text-zinc-900 dark:text-white focus:outline-none focus:ring-2 focus:ring-blue-500 mb-4"
        />
        <button
          type="submit"
          className="w-full rounded bg-blue-600 px-4 py-2 text-white hover:bg-blue-700"
        >
          Entrar al club
        </button>
        {error && <p className="mt-3 text-sm text-red-600">{error}</p>}
      </form>
    </div>
  );
}
