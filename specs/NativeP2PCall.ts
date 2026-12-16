import type { TurboModule } from "react-native";
import { TurboModuleRegistry } from "react-native";

export interface Spec extends TurboModule {
  startLocalServer(): void;
  stopLocalServer(): void;
  startDiscovery(): void;
  stopDiscovery(): void;
  connectToHost(ip: string, port: number, roomId: string): void;
  reconnect(): void;
  disconnect(): void;
  startVideoCall(): void;
  acceptCall(): void;
  rejectCall(): void;
  endCall(): void;
  switchCamera(): void;
  toggleMicrophone(): void;
  toggleCamera(): void;
  getState(): Object;
  copyToClipboard(text: string): void;
  /** Keep the display awake (window flag). On while in a room, so a screen timeout doesn't count as "left the app". */
  setKeepScreenOn(on: boolean): void;
  /** Opens the camera QR scanner. Resolves with the scanned text, or null if cancelled. */
  scanQrCode(): Promise<string | null>;
}

export default TurboModuleRegistry.getEnforcing<Spec>("P2PCall");
