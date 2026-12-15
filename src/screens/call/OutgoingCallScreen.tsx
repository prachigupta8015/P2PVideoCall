import React from "react";
import { ActivityIndicator, StyleSheet, Text, View } from "react-native";
import { Button } from "../../components/Button";
import { P2PCall } from "../../native/P2PCall";
import { useCallStore } from "../../store/callStore";
import { colors } from "../../theme";

export function OutgoingCallScreen() {
  const peerName = useCallStore((s) => s.snapshot.peerName);

  return (
    <View style={styles.container}>
      <ActivityIndicator size="large" color={colors.primary} />
      <Text style={styles.caption}>Calling…</Text>
      <Text style={styles.name}>{peerName ?? "Host"}</Text>
      <Button
        title="Cancel"
        variant="danger"
        onPress={P2PCall.endCall}
        style={styles.cancel}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, justifyContent: "center", padding: 24 },
  caption: {
    color: colors.muted,
    fontSize: 16,
    textAlign: "center",
    marginTop: 20,
  },
  name: {
    color: colors.text,
    fontSize: 30,
    fontWeight: "700",
    textAlign: "center",
    marginTop: 8,
  },
  cancel: { marginTop: 60 },
});
