-- Un solo hold activo por slot en todo momento. Las filas released/expired no cuentan.
CREATE UNIQUE INDEX IF NOT EXISTS reservation_holds_one_active_per_slot
  ON reservation_holds (slot_id) WHERE status = 'active';
