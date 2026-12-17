import { createSlice, PayloadAction } from "@reduxjs/toolkit";

interface WaitlistOfferState {
  holdToken: string | null;
  slotId: string | null;
  expiresAt: string | null;
}

const initialState: WaitlistOfferState = {
  holdToken: null,
  slotId: null,
  expiresAt: null,
};

const waitlistOfferSlice = createSlice({
  name: "waitlistOffer",
  initialState,
  reducers: {
    offerReceived(state, action: PayloadAction<{ holdToken: string; slotId: string; expiresAt: string }>) {
      state.holdToken = action.payload.holdToken;
      state.slotId = action.payload.slotId;
      state.expiresAt = action.payload.expiresAt;
    },
    offerCleared: () => initialState,
  },
});

export const { offerReceived, offerCleared } = waitlistOfferSlice.actions;
export default waitlistOfferSlice.reducer;
