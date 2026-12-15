import type { EmitterSubscription } from "react-native";
import { create } from "zustand";
import { P2PCall, initialSnapshot, type CallSnapshot } from "../native/P2PCall";

interface AppError {
  code: string;
  message: string;
  at: number;
}

interface CallEnd {
  reason: string;
  at: number;
}

interface CallStore {
  snapshot: CallSnapshot;
  lastError: AppError | null;
  lastCallEnd: CallEnd | null;
  init: () => () => void;
  clearError: () => void;
  clearCallEnd: () => void;
}

let subscription: EmitterSubscription | null = null;

export const useCallStore = create<CallStore>((set) => ({
  snapshot: initialSnapshot,
  lastError: null,
  lastCallEnd: null,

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
          case "callEnded":
            set({ lastCallEnd: { reason: event.reason, at: Date.now() } });
            break;
          default:
            break;
        }
      });
    }
    return () => {
      subscription?.remove();
      subscription = null;
    };
  },

  clearError: () => set({ lastError: null }),
  clearCallEnd: () => set({ lastCallEnd: null }),
}));
