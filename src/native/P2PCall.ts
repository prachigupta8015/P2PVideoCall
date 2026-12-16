import { DeviceEventEmitter, type EmitterSubscription } from "react-native";
import NativeP2PCall from "../../specs/NativeP2PCall";

export type Role = "none" | "host" | "client";
export type Connection =
  | "idle"
  | "starting"
  | "listening"
  | "connecting"
  | "connected"
  | "reconnecting"
  | "failed";
export type CallState =
  | "idle"
  | "outgoing"
  | "incoming"
  | "connecting"
  | "active"
  | "reconnecting";

export interface DiscoveredHost {
  serviceName: string;
  name: string;
  roomId: string;
  ip: string;
  port: number;
}

export interface CallSnapshot {
  role: Role;
  connection: Connection;
  deviceName: string;
  roomId: string | null;
  port: number;
  hostIps: string[];
  peerName: string | null;
  targetIp: string | null;
  targetPort: number;
  targetRoom: string | null;
  reconnectAttempt: number;
  maxReconnectAttempts: number;
  discovering: boolean;
  hosts: DiscoveredHost[];
  call: CallState;
  micEnabled: boolean;
  camEnabled: boolean;
  frontCamera: boolean;
  remoteMic: boolean;
  remoteCam: boolean;
  iceState: string;
  audioInterrupted: boolean; 
  remoteBackground: boolean;
  localIps: string[];
  peerIp: string | null;
  /** Why this device last left a room by itself: "background" | "app_closed" | "host_left". */
  leftReason: string | null;
}

export type P2PEvent =
  | ({ type: "state" } & CallSnapshot)
  | { type: "error"; code: string; message: string }
  | { type: "peerConnected"; name: string }
  | { type: "peerDisconnected"; reason: string }
  | { type: "incomingCall"; name: string }
  | { type: "callEnded"; reason: string }
  | { type: "roomLeft"; reason: string };

export const initialSnapshot: CallSnapshot = {
  role: "none",
  connection: "idle",
  deviceName: "",
  roomId: null,
  port: 8089,
  hostIps: [],
  peerName: null,
  targetIp: null,
  targetPort: 8089,
  targetRoom: null,
  reconnectAttempt: 0,
  maxReconnectAttempts: 8,
  discovering: false,
  hosts: [],
  call: "idle",
  micEnabled: true,
  camEnabled: true,
  frontCamera: true,
  remoteMic: true,
  remoteCam: true,
  iceState: "new",
  audioInterrupted: false,
  remoteBackground: false,
  localIps: [],
  peerIp: null,
  leftReason: null,
};

const EVENT_NAME = "P2PCallEvent";

export const P2PCall = {
  // connection
  startLocalServer: () => NativeP2PCall.startLocalServer(),
  stopLocalServer: () => NativeP2PCall.stopLocalServer(),
  startDiscovery: () => NativeP2PCall.startDiscovery(),
  stopDiscovery: () => NativeP2PCall.stopDiscovery(),
  connectToHost: (ip: string, port: number, roomId: string) =>
    NativeP2PCall.connectToHost(ip, port, roomId),
  reconnect: () => NativeP2PCall.reconnect(),
  disconnect: () => NativeP2PCall.disconnect(),
  // call
  startVideoCall: () => NativeP2PCall.startVideoCall(),
  acceptCall: () => NativeP2PCall.acceptCall(),
  rejectCall: () => NativeP2PCall.rejectCall(),
  endCall: () => NativeP2PCall.endCall(),
  switchCamera: () => NativeP2PCall.switchCamera(),
  toggleMicrophone: () => NativeP2PCall.toggleMicrophone(),
  toggleCamera: () => NativeP2PCall.toggleCamera(),
  copyToClipboard: (text: string) => NativeP2PCall.copyToClipboard(text),
  setKeepScreenOn: (on: boolean) => NativeP2PCall.setKeepScreenOn(on),
  scanQrCode: (): Promise<string | null> => NativeP2PCall.scanQrCode(),
  // state + events
  getState: (): CallSnapshot => ({
    ...initialSnapshot,
    ...(NativeP2PCall.getState() as Partial<CallSnapshot>),
  }),
  addListener: (cb: (e: P2PEvent) => void): EmitterSubscription =>
    DeviceEventEmitter.addListener(EVENT_NAME, cb),
};
