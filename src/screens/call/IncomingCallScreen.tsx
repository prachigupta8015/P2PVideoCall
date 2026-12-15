import React from "react";
import { StyleSheet, Text, View } from "react-native";
import { Button } from "../../components/Button";
import { P2PCall } from "../../native/P2PCall";
import { useCallStore } from "../../store/callStore";
import { ensureCallPermissions } from "../../utils/permissions";
import { colors } from "../../theme";

export function IncomingCallScreen() {
  const peerName = useCallStore((s) => s.snapshot.peerName);

  const accept = async () => {
    if (await ensureCallPermissions()) {
      P2PCall.acceptCall();
    }
  };

  return (
    <View style={styles.container}>
      <Text style={styles.caption}>Incoming video call</Text>
      <Text style={styles.name}>{peerName ?? "Unknown device"}</Text>
      <View style={styles.actions}>
        <Button
          title="Decline"
          variant="danger"
          onPress={P2PCall.rejectCall}
          style={styles.action}
        />
        <Button
          title="Accept"
          onPress={accept}
          style={[styles.action, styles.accept]}
        />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, justifyContent: "center", padding: 24 },
  caption: { color: colors.muted, fontSize: 16, textAlign: "center" },
  name: {
    color: colors.text,
    fontSize: 30,
    fontWeight: "700",
    textAlign: "center",
    marginTop: 8,
  },
  actions: { flexDirection: "row", marginTop: 60, gap: 16 },
  action: { flex: 1 },
  accept: { backgroundColor: colors.success },
});
