"use client";

import { useState } from "react";
import { API_BASE } from "@/lib/api";

export default function LoginPage() {
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  async function handleSubmit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setLoading(true);
    setError(null);
    const form = new FormData(event.currentTarget);
    const params = new URLSearchParams({
      slug: String(form.get("slug") || ""),
      email: String(form.get("email") || ""),
      password: String(form.get("password") || ""),
    });
    try {
      const response = await fetch(`${API_BASE}/app/login`, {
        method: "POST",
        body: params,
        credentials: "include",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
      });
      if (!response.ok) throw new Error("Correo, centro o contraseña incorrectos.");
      window.location.assign("/app");
    } catch (err) {
      setError(err instanceof Error ? err.message : "No se pudo iniciar sesión.");
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="max-w-md mx-auto px-4 py-16">
      <h1 className="text-3xl font-semibold">Acceso al panel</h1>
      <form className="mt-6 grid gap-3" onSubmit={handleSubmit}>
        <input className="border p-3" name="slug" placeholder="Centro" />
        <input className="border p-3" name="email" type="email" placeholder="Correo" />
        <input className="border p-3" name="password" type="password" placeholder="Contraseña" />
        <button className="bg-zinc-950 text-white p-3" type="submit" disabled={loading}>
          {loading ? "Entrando…" : "Entrar"}
        </button>
        {error && <p className="text-sm text-red-600">{error}</p>}
      </form>
    </main>
  );
}
