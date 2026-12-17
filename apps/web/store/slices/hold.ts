import { createSlice, PayloadAction } from "@reduxjs/toolkit";

interface HoldState {
  resourceId: string | null;
  slotId: string | null;
  token: string | null;
  email: string | null;
  status: "idle" | "held" | "confirmed" | "released" | "failed";
  expiresAt: string | null;
  error: string | null;
}

const initialState: HoldState = {
  resourceId: null,
  slotId: null,
  token: null,
  email: null,
  status: "idle",
  expiresAt: null,
  error: null,
};

export const holdSlice = createSlice({
  name: "bookingSession",
  initialState,
  reducers: {
    setHold(state, action: PayloadAction<{ resourceId?: string; slotId?: string; token: string; email: string; expiresAt: string }>) {
      state.resourceId = action.payload.resourceId ?? null;
      state.slotId = action.payload.slotId ?? null;
      state.token = action.payload.token;
      state.email = action.payload.email;
      state.status = "held";
      state.expiresAt = action.payload.expiresAt;
      state.error = null;
    },
    setConfirmed(state) {
      state.status = "confirmed";
      state.error = null;
    },
    setReleased(state) {
      state.status = "released";
      state.token = null;
      state.email = null;
      state.expiresAt = null;
      state.error = null;
    },
    conflictReceived(state) {
      state.status = "failed";
      state.error = "El slot acaba de ocuparse";
    },
    setError(state, action: PayloadAction<string>) {
      state.status = "failed";
      state.error = action.payload;
    },
    clearHold: () => initialState,
  },
});

export const { setHold, setConfirmed, setReleased, setError, clearHold, conflictReceived } = holdSlice.actions;
export default holdSlice.reducer;
