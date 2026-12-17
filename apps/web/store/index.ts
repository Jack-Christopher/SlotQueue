import { configureStore } from "@reduxjs/toolkit";
import slotsReducer from "./slices/slots";
import holdReducer from "./slices/hold";
import waitlistOfferReducer from "./slices/waitlistOffer";

export const store = configureStore({
  reducer: {
    availability: slotsReducer,
    bookingSession: holdReducer,
    waitlistOffer: waitlistOfferReducer,
  },
});

export type RootState = ReturnType<typeof store.getState>;
export type AppDispatch = typeof store.dispatch;
