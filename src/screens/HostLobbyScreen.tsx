import React, { useEffect } from "react";
import { ScrollView, StyleSheet, Text, ToastAndroid, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { RootStackParamList } from "../navigation/types";
import { Button } from "../components/Button";
import { QRCode } from "../components/QRCode";
import { StatusBadge } from "../components/StatusBadge";
import { P2PCall } from "../native/P2PCall";
import { useCallStore } from "../store/callStore";
import { colors, radius, space } from "../theme";
import { formatRoomId } from "../utils/format";
import { ROOM_LEFT_MESSAGES } from "../utils/constants";

type Props = NativeStackScreenProps<RootStackParamList, "HostLobby">;

export function HostLobbyScreen({ navigation }: Props) {
  const s = useCallStore((st) => st.snapshot);
  const insets = useSafeAreaInsets();

  // Server lives exactly as long as this screen.
  useEffect(() => {
    P2PCall.startLocalServer();
    return () => P2PCall.stopLocalServer();
  }, []);

  const ip = s.hostIps[0];
  const room = formatRoomId(s.roomId);
  // Same "ip:port:room" format the Join screen accepts when pasted.
  const joinCode = ip && s.roomId ? `${ip}:${s.port}:${s.roomId}` : null;

  const copyDetails = () => {
    if (!joinCode) {
      return;
    }
    P2PCall.copyToClipboard(
      `Join my NearCall room\nRoom ID: ${room}\nIP address: ${ip}\nPort: ${s.port}\nQuick join: ${joinCode}`,
    );
    ToastAndroid.show("Room details copied", ToastAndroid.SHORT);
  };

  // The app left the room by itself (it sat in the background): offer a fresh room, not a dead lobby.
  if (s.role === "none" && s.leftReason) {
    return (
      <View
        style={[
          styles.screen,
          {
            paddingTop: insets.top + 40,
            paddingBottom: insets.bottom + 24,
            paddingLeft: insets.left,
            paddingRight: insets.right,
          },
        ]}
      >
        <View style={styles.content}>
          <Text style={styles.title}>Host lobby</Text>
          <View style={[styles.card, styles.closedCard]}>
            <Text style={styles.closedTitle}>Room closed</Text>
            <Text style={styles.closedBody}>
              {ROOM_LEFT_MESSAGES[s.leftReason] ?? "The room was closed."}
            </Text>
          </View>
        </View>
        <View style={styles.closedActions}>
          <Button title="Start a new room" onPress={P2PCall.startLocalServer} />
          <Button title="Back" variant="outline" onPress={() => navigation.goBack()} />
        </View>
      </View>
    );
  }

  return (
    <View
      style={[
        styles.screen,
        { paddingBottom: insets.bottom + 24, paddingLeft: insets.left, paddingRight: insets.right },
      ]}
    >
      <ScrollView
        contentContainerStyle={[styles.content, { paddingTop: insets.top + 40 }]}
      >
        <Text style={styles.title}>Host lobby</Text>
        <StatusBadge connection={s.connection} role="host" style={styles.badge} />

        <View style={styles.card}>
          <Row label="Room ID" value={room} />
          {s.hostIps.length > 0 ? (
            s.hostIps.map((addr, i) => (
              <Row key={addr} label={i === 0 ? "IP address" : "Also on"} value={addr} />
            ))
          ) : (
            <Text style={styles.warn}>
              No Wi-Fi or hotspot address. Connect to Wi-Fi or turn on hotspot.
            </Text>
          )}
          <Row label="Port" value={String(s.port)} />
          {s.peerName && s.connection === "connected" ? (
            <Row label="Client" value={s.peerName} />
          ) : null}
          <Button
            title="Copy details"
            variant="outline"
            onPress={copyDetails}
            disabled={!joinCode}
            style={styles.copy}
          />
        </View>

        <View style={[styles.card, styles.qrCard]}>
          {joinCode ? (
            <>
              <View style={styles.qrPaper}>
                <QRCode value={joinCode} size={168} />
              </View>
              <Text style={styles.qrCaption}>{joinCode}</Text>
            </>
          ) : (
            <Text style={styles.qrCaption}>QR code appears once the server is running</Text>
          )}
        </View>

        {s.connection === "failed" && (
          <Button title="Retry" onPress={P2PCall.startLocalServer} style={styles.retry} />
        )}
      </ScrollView>

      <Button
        title="Stop server"
        variant="danger"
        onPress={() => navigation.goBack()}
        style={styles.stop}
      />
    </View>
  );
}

function Row({ label, value }: { label: string; value: string }) {
  return (
    <View style={styles.row}>
      <Text style={styles.rowLabel}>{label}</Text>
      <Text style={styles.rowValue} selectable>
        {value}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  content: { paddingHorizontal: space.screen, paddingBottom: 24 },
  title: { color: colors.text, fontSize: 26, fontWeight: "800" },
  badge: { marginTop: 14, marginBottom: 16 },
  closedCard: { marginTop: 20 },
  closedTitle: { color: colors.text, fontSize: 18, fontWeight: "700" },
  closedBody: { color: colors.muted, fontSize: 14, lineHeight: 20, marginTop: 6 },
  closedActions: { marginTop: "auto", paddingHorizontal: space.screen, gap: 12 },
  card: {
    backgroundColor: colors.card,
    borderRadius: radius.card,
    padding: 16,
    marginBottom: 16,
  },
  row: {
    flexDirection: "row",
    justifyContent: "space-between",
    alignItems: "center",
    paddingVertical: 6,
  },
  rowLabel: { color: colors.muted, fontSize: 15 },
  rowValue: { color: colors.text, fontSize: 15, fontWeight: "700" },
  warn: { color: colors.warning, fontSize: 14, paddingVertical: 6 },
  copy: { marginTop: 12 },
  qrCard: { alignItems: "center", paddingVertical: 24 },
  qrPaper: { backgroundColor: "#FFFFFF", padding: 12, borderRadius: 12 },
  qrCaption: { color: colors.muted, fontSize: 13, marginTop: 12, textAlign: "center" },
  retry: { marginBottom: 12 },
  stop: { marginHorizontal: space.screen },
});
