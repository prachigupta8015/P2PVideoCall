import { Alert, Linking, PermissionsAndroid, Platform } from "react-native";
import { CALL_PERMISSIONS } from "./constants";

/** Requests camera + mic. Handles "denied" and "never ask again" (-> Settings). */
export async function ensureCallPermissions(): Promise<boolean> {
  const result = await PermissionsAndroid.requestMultiple(CALL_PERMISSIONS);
  const denied = CALL_PERMISSIONS.filter(
    (p) => result[p] !== PermissionsAndroid.RESULTS.GRANTED,
  );
  if (denied.length === 0) {
    if (Platform.OS === "android" && Platform.Version >= 33) {
      await PermissionsAndroid.request(
        PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS,
      ).catch(() => undefined);
    }
    return true;
  }
  const blocked = denied.some(
    (p) => result[p] === PermissionsAndroid.RESULTS.NEVER_ASK_AGAIN,
  );
  if (blocked) {
    Alert.alert(
      "Permission blocked",
      "Camera and microphone are blocked for this app. Enable them in Settings to make video calls.",
      [
        { text: "Cancel", style: "cancel" },
        { text: "Open Settings", onPress: () => Linking.openSettings() },
      ],
    );
  } else {
    Alert.alert(
      "Permission needed",
      "Camera and microphone access are required for video calls.",
    );
  }
  return false;
}

/** Camera only, for the QR scanner on the Join screen. */
export async function ensureCameraPermission(): Promise<boolean> {
  const result = await PermissionsAndroid.request(
    PermissionsAndroid.PERMISSIONS.CAMERA,
  );
  if (result === PermissionsAndroid.RESULTS.GRANTED) {
    return true;
  }
  if (result === PermissionsAndroid.RESULTS.NEVER_ASK_AGAIN) {
    Alert.alert(
      "Camera blocked",
      "Camera access is blocked for NearCall. Enable it in Settings to scan the host's QR code, or enter the details manually.",
      [
        { text: "Cancel", style: "cancel" },
        { text: "Open Settings", onPress: () => Linking.openSettings() },
      ],
    );
  } else {
    Alert.alert(
      "Camera needed",
      "Camera access is needed to scan the QR code. You can also enter the details manually.",
    );
  }
  return false;
}
