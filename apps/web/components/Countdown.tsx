"use client";

import { useEffect, useState } from "react";

export interface CountdownProps {
  expiresAt: string | null;
  onExpire?: () => void;
}

export function Countdown({ expiresAt, onExpire }: CountdownProps) {
  const [seconds, setSeconds] = useState(0);

  useEffect(() => {
    if (!expiresAt) return;
    const target = new Date(expiresAt).getTime();
    const timer = setInterval(() => {
      const remaining = Math.max(0, Math.floor((target - Date.now()) / 1000));
      setSeconds(remaining);
      if (remaining <= 0) {
        clearInterval(timer);
        onExpire?.();
      }
    }, 1000);
    return () => clearInterval(timer);
  }, [expiresAt, onExpire]);

  const show = expiresAt ? seconds : 0;
  const m = Math.floor(show / 60);
  const s = show % 60;
  return (
    <div className="text-sm font-mono text-zinc-500 dark:text-zinc-400">
      Expira en {String(m).padStart(2, "0")}:{String(s).padStart(2, "0")}
    </div>
  );
}
