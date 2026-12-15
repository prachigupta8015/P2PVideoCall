import { create } from "zustand";
import type { EmitterSubscription } from "react-native";
import { P2PCall, initialSnapshot, type CallSnapshot } from "../native/P2PCall";

interface AppError {
  code: string;
  message: string;
  at: number;
}

interface CallStore {
  snapshot: CallSnapshot;
  lastError: AppError | null;
  /** Idempotent: guarantees exactly ONE native subscription. Returns cleanup. */
  init: () => () => void;
  clearError: () => void;
}

let subscription: EmitterSubscription | null = null;

export const useCallStore = create<CallStore>((set) => ({
  snapshot: initialSnapshot,
  lastError: null,

  init: () => {
    if (!subscription) {
      set({ snapshot: P2PCall.getState() });
      subscription = P2PCall.addListener((event) => {
        switch (event.type) {
          case "state": {
            const { type: _type, ...snapshot } = event;
            set({ snapshot });
            break;
          }
          case "error":
            set({
              lastError: {
                code: event.code,
                message: event.message,
                at: Date.now(),
              },
            });
            break;
          default:
            break; // peerConnected / peerDisconnected are already reflected in state
        }
      });
    }
    return () => {
      subscription?.remove();
      subscription = null;
    };
  },

  clearError: () => set({ lastError: null }),
}));
