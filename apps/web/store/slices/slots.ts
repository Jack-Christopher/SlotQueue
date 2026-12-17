import { createAsyncThunk, createSlice, PayloadAction } from "@reduxjs/toolkit";
import type { Slot } from "@/lib/api";
import { getAvailability } from "@/lib/api";

interface SlotsState {
  items: Slot[];
  locationId: string | null;
  sport: string;
  resourceId: string | null;
  day: string | null;
  status: "idle" | "loading" | "succeeded" | "failed";
  error: string | null;
}

const initialState: SlotsState = {
  items: [],
  locationId: null,
  sport: "",
  resourceId: null,
  day: null,
  status: "idle",
  error: null,
};

export const loadAvailability = createAsyncThunk(
  "availability/load",
  async ({ slug, sport }: { slug: string; sport?: string }) =>
    getAvailability(slug, sport)
);

export const slotsSlice = createSlice({
  name: "availability",
  initialState,
  reducers: {
    setSlots(state, action: PayloadAction<Slot[]>) {
      state.items = action.payload;
      state.status = "succeeded";
      state.error = null;
    },
    setLoading(state) {
      state.status = "loading";
    },
    setError(state, action: PayloadAction<string>) {
      state.status = "failed";
      state.error = action.payload;
    },
    setAvailabilityFilters(state, action: PayloadAction<{ locationId?: string | null; sport?: string; resourceId?: string | null; day?: string | null }>) {
      state.locationId = action.payload.locationId ?? state.locationId;
      state.sport = action.payload.sport ?? state.sport;
      state.resourceId = action.payload.resourceId ?? state.resourceId;
      state.day = action.payload.day ?? state.day;
    },
  },
  extraReducers: (builder) => {
    builder
      .addCase(loadAvailability.pending, (state) => {
        state.status = "loading";
        state.error = null;
      })
      .addCase(loadAvailability.fulfilled, (state, action) => {
        state.items = action.payload;
        state.status = "succeeded";
      })
      .addCase(loadAvailability.rejected, (state, action) => {
        state.status = "failed";
        state.error = action.error.message ?? "No se pudo cargar la disponibilidad";
      });
  },
});

export const { setSlots, setLoading, setError, setAvailabilityFilters } = slotsSlice.actions;
export default slotsSlice.reducer;
