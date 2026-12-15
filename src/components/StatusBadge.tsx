import React from "react";
import { StyleSheet, Text, View, type StyleProp, type ViewStyle } from "react-native";
import type { Connection, Role } from "../native/P2PCall";
import { colors, radius } from "../theme";

/** Filled pill with dark text, as in the designs ("Waiting for client", "Connected"). */
export function Pill({
  label,
  color,
  style,
}: {
  label: string;
  color: string;
  style?: StyleProp<ViewStyle>;
}) {
  return (
    <View style={[styles.pill, { backgroundColor: color }, style]}>
      <Text style={styles.text}>{label}</Text>
    </View>
  );
}

function meta(connection: Connection, role: Role): { label: string; color: string } {
  switch (connection) {
    case "starting":
      return { label: "Starting server…", color: colors.warning };
    case "listening":
      return { label: "Waiting for client", color: colors.warning };
    case "connecting":
      return { label: "Connecting…", color: colors.warning };
    case "connected":
      return {
        label: role === "host" ? "Client connected" : "Connected",
        color: colors.success,
      };
    case "reconnecting":
      return { label: "Reconnecting…", color: colors.warning };
    case "failed":
      return { label: "Connection failed", color: colors.danger };
    default:
      return { label: "Idle", color: colors.muted };
  }
}

export function StatusBadge({
  connection,
  role = "none",
  detail,
  style,
}: {
  connection: Connection;
  role?: Role;
  detail?: string;
  style?: StyleProp<ViewStyle>;
}) {
  const m = meta(connection, role);
  return (
    <Pill
      label={detail ? `${m.label} ${detail}` : m.label}
      color={m.color}
      style={style}
    />
  );
}

const styles = StyleSheet.create({
  pill: {
    alignSelf: "flex-start",
    borderRadius: radius.pill,
    paddingHorizontal: 12,
    paddingVertical: 6,
  },
  text: { color: colors.onColor, fontSize: 13, fontWeight: "700" },
});
