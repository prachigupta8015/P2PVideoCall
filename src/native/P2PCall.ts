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
}

export type P2PEvent =
  | ({ type: "state" } & CallSnapshot)
  | { type: "error"; code: string; message: string }
  | { type: "peerConnected"; name: string }
  | { type: "peerDisconnected"; reason: string };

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
};

const EVENT_NAME = "P2PCallEvent";

export const P2PCall = {
  startLocalServer: () => NativeP2PCall.startLocalServer(),
  stopLocalServer: () => NativeP2PCall.stopLocalServer(),
  startDiscovery: () => NativeP2PCall.startDiscovery(),
  stopDiscovery: () => NativeP2PCall.stopDiscovery(),
  connectToHost: (ip: string, port: number, roomId: string) =>
    NativeP2PCall.connectToHost(ip, port, roomId),
  reconnect: () => NativeP2PCall.reconnect(),
  disconnect: () => NativeP2PCall.disconnect(),
  getState: (): CallSnapshot => ({
    ...initialSnapshot,
    ...(NativeP2PCall.getState() as Partial<CallSnapshot>),
  }),
  addListener: (cb: (e: P2PEvent) => void): EmitterSubscription =>
    DeviceEventEmitter.addListener(EVENT_NAME, cb),
};
