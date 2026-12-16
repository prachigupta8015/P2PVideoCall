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
/** Why this phone left a room by itself (snapshot.leftReason). */
export const ROOM_LEFT_MESSAGES: Record<string, string> = {
  background:
    "NearCall was in the background for a while, so it closed the room. Any connected phone was told it left.",
  app_closed: "NearCall was closed, so it left the room.",
  host_left: "The host closed the room.",
};
