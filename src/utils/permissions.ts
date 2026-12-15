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
