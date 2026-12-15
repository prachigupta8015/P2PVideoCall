import React from "react";
import { StyleSheet, Text, View } from "react-native";
import type { Connection } from "../native/P2PCall";
import { colors } from "../theme";

const META: Record<Connection, { label: string; color: string }> = {
  idle: { label: "Idle", color: colors.muted },
  starting: { label: "Starting server…", color: colors.warning },
  listening: { label: "Waiting for a client", color: colors.primary },
  connecting: { label: "Connecting…", color: colors.warning },
  connected: { label: "Connected", color: colors.success },
  reconnecting: { label: "Reconnecting…", color: colors.warning },
  failed: { label: "Connection failed", color: colors.danger },
};

export function StatusBadge({
  connection,
  detail,
}: {
  connection: Connection;
  detail?: string;
}) {
  const meta = META[connection];
  return (
    <View style={[styles.badge, { borderColor: meta.color }]}>
      <View style={[styles.dot, { backgroundColor: meta.color }]} />
      <Text style={styles.text}>
        {meta.label}
        {detail ? ` · ${detail}` : ""}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  badge: {
    flexDirection: "row",
    alignItems: "center",
    alignSelf: "flex-start",
    borderWidth: 1,
    borderRadius: 999,
    paddingHorizontal: 12,
    paddingVertical: 6,
    marginBottom: 16,
  },
  dot: { width: 8, height: 8, borderRadius: 4, marginRight: 8 },
  text: { color: colors.text, fontSize: 14 },
});
