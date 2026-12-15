import {Alert, Linking, PermissionsAndroid} from 'react-native';

const CALL_PERMISSIONS = [
  PermissionsAndroid.PERMISSIONS.CAMERA,
  PermissionsAndroid.PERMISSIONS.RECORD_AUDIO,
];

/** Requests camera + mic. Handles "denied" and "never ask again" (-> Settings). */
export async function ensureCallPermissions(): Promise<boolean> {
  const result = await PermissionsAndroid.requestMultiple(CALL_PERMISSIONS);
  const denied = CALL_PERMISSIONS.filter(p => result[p] !== PermissionsAndroid.RESULTS.GRANTED);
  if (denied.length === 0) {
    return true;
  }
  const blocked = denied.some(p => result[p] === PermissionsAndroid.RESULTS.NEVER_ASK_AGAIN);
  if (blocked) {
    Alert.alert(
      'Permission blocked',
      'Camera and microphone are blocked for this app. Enable them in Settings to make video calls.',
      [
        {text: 'Cancel', style: 'cancel'},
        {text: 'Open Settings', onPress: () => Linking.openSettings()},
      ],
    );
  } else {
    Alert.alert('Permission needed', 'Camera and microphone access are required for video calls.');
  }
  return false;
}