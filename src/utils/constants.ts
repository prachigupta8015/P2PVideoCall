import { PermissionsAndroid } from "react-native";

/** Only reasons worth telling the user about; normal hang-ups end silently. */
export const CALL_END_MESSAGES: Record<string, string> = {
  declined: "The call was declined.",
  busy: "The other device is busy.",
  no_answer: "No answer.",
  cancelled: "The caller cancelled the call.",
  connect_timeout:
    "Could not connect the call. Make sure both devices are on the same network.",
  connection_failed: "The call connection failed.",
  peer_left: "The other device disconnected.",
  connection_lost: "The call dropped and could not reconnect.",
};

export const CALL_PERMISSIONS = [
  PermissionsAndroid.PERMISSIONS.CAMERA,
  PermissionsAndroid.PERMISSIONS.RECORD_AUDIO,
];

export const CONNECT_STATUS: Record<string, string> = {
  connecting: "Connecting…",
  active: "Connected",
  reconnecting: "Reconnecting…",
};