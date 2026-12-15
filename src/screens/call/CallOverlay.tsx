import React, { useEffect } from "react";
import { BackHandler, StyleSheet, View } from "react-native";
import { useCallStore } from "../../store/callStore";
import { colors } from "../../theme";
import { InCallScreen } from "./InCallScreen";
import { IncomingCallScreen } from "./IncomingCallScreen";
import { OutgoingCallScreen } from "./OutgoingCallScreen";

/** Rendered ABOVE the navigator so lobby screens stay mounted during a call. */
export function CallOverlay() {
  const call = useCallStore((s) => s.snapshot.call);

  // Block hardware back during a call (it would pop the lobby and stop the server).
  useEffect(() => {
    if (call === "idle") {
      return undefined;
    }
    const sub = BackHandler.addEventListener("hardwareBackPress", () => true);
    return () => sub.remove();
  }, [call]);

  if (call === "idle") {
    return null;
  }
  
  return (
    <View style={styles.overlay}>
      {call === "incoming" ? (
        <IncomingCallScreen />
      ) : call === "outgoing" ? (
        <OutgoingCallScreen />
      ) : (
        <InCallScreen />
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  overlay: { ...StyleSheet.absoluteFill, backgroundColor: colors.bg },
});
