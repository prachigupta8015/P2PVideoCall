import React, { useEffect, useState } from "react";
import {
  ActivityIndicator,
  Alert,
  KeyboardAvoidingView,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Button } from "../components/Button";
import { StatusBadge } from "../components/StatusBadge";
import { P2PCall, type DiscoveredHost } from "../native/P2PCall";
import { useCallStore } from "../store/callStore";
import { colors, radius, space } from "../theme";
import { formatRoomId, normalizeRoomId, parseJoinCode } from "../utils/format";
import {
  ensureCallPermissions,
  ensureCameraPermission,
} from "../utils/permissions";
import { ROOM_LEFT_MESSAGES } from "../utils/constants";

const IPV4 = /^(25[0-5]|2[0-4]\d|1?\d?\d)(\.(25[0-5]|2[0-4]\d|1?\d?\d)){3}$/;

export function ClientDiscoverScreen() {
  const s = useCallStore((st) => st.snapshot);
  const insets = useSafeAreaInsets();
  const [ip, setIp] = useState("");
  const [port, setPort] = useState("8089");
  const [room, setRoom] = useState("");

  // Discovery + connection live exactly as long as this screen.
  useEffect(() => {
    P2PCall.startDiscovery();
    return () => {
      P2PCall.stopDiscovery();
      P2PCall.disconnect();
    };
  }, []);

  const joinHost = (h: Pick<DiscoveredHost, "ip" | "port" | "roomId">) =>
    P2PCall.connectToHost(h.ip, h.port, h.roomId);

  /** Typing an IP, or pasting the host's "ip:port:room" join code to fill all three fields. */
  const onIpChange = (text: string) => {
    const code = parseJoinCode(text);
    if (code) {
      setIp(code.ip);
      setPort(code.port);
      setRoom(formatRoomId(code.room));
    } else {
      setIp(text);
    }
  };

  /** Scan the QR on the host's lobby ("ip:port:room") and join straight away. */
  const scanToJoin = async () => {
    if (!(await ensureCameraPermission())) {
      return;
    }
    let text: string | null;
    try {
      text = await P2PCall.scanQrCode();
    } catch (e) {
      return Alert.alert("Scanner unavailable", (e as Error).message);
    }
    if (text === null) {
      return; // user closed the scanner
    }
    const code = parseJoinCode(text);
    if (!code) {
      return Alert.alert(
        "Not a NearCall code",
        "Scan the QR code shown in the host's lobby.",
      );
    }
    // Keep the fields in sync so a retry is one tap away.
    setIp(code.ip);
    setPort(code.port);
    setRoom(formatRoomId(code.room));
    joinHost({ ip: code.ip, port: Number(code.port), roomId: code.room });
  };

  const manualJoin = () => {
    const p = Number(port);
    const roomId = normalizeRoomId(room);
    if (!IPV4.test(ip.trim())) {
      return Alert.alert(
        "Invalid IP",
        "Enter an IPv4 address like 192.168.1.5",
      );
    }
    if (!Number.isInteger(p) || p < 1 || p > 65535) {
      return Alert.alert("Invalid port", "Port must be between 1 and 65535.");
    }
    if (roomId.length !== 6) {
      return Alert.alert(
        "Invalid room ID",
        "The room ID shown on the host has 6 characters.",
      );
    }
    joinHost({ ip: ip.trim(), port: p, roomId });
  };

  const top = { paddingTop: insets.top + 40 };
  const bottom = {
    paddingBottom: insets.bottom + 24,
    paddingLeft: insets.left,
    paddingRight: insets.right,
  };

  // ---------- Joined / joining ----------
  if (s.role === "client") {
    const detail =
      s.connection === "reconnecting"
        ? `${s.reconnectAttempt}/${s.maxReconnectAttempts}`
        : undefined;
    const canCall = s.connection === "connected" && s.call === "idle";
    return (
      <View style={[styles.screen, bottom]}>
        <View style={[styles.content, top]}>
          <Text style={styles.title}>Join a room</Text>
          <StatusBadge
            connection={s.connection}
            role="client"
            detail={detail}
            style={styles.badge}
          />
          <View style={styles.card}>
            <Row label="Host" value={s.peerName ?? "—"} />
            <Row label="IP address" value={s.targetIp ?? "—"} />
            <Row label="Port" value={String(s.targetPort)} />
            <Row label="Room ID" value={formatRoomId(s.targetRoom)} />
          </View>
          {s.connection === "connected" && (
            <Text style={styles.hint}>
              You're in the room. Start a call when you're ready.
            </Text>
          )}
        </View>

        <View style={styles.actions}>
          {canCall && (
            <Button
              title="Start video call"
              variant="success"
              onPress={async () => {
                if (await ensureCallPermissions()) {
                  P2PCall.startVideoCall();
                }
              }}
            />
          )}
          {(s.connection === "failed" || s.connection === "reconnecting") && (
            <Button
              title="Retry now"
              variant="outline"
              onPress={P2PCall.reconnect}
            />
          )}
          <Button
            title="Disconnect"
            variant="danger"
            onPress={P2PCall.disconnect}
          />
        </View>
      </View>
    );
  }

  // ---------- Discovery ----------
  // Edge-to-edge: the window is not resized for the keyboard, so lift the content ourselves.
  // KeyboardAvoidingView owns paddingBottom, so the safe-area padding lives on the inner View.
  return (
    <KeyboardAvoidingView style={styles.screen} behavior="padding">
      <View style={[styles.screen, bottom]}>
        <ScrollView
          contentContainerStyle={[styles.content, top]}
          keyboardShouldPersistTaps="handled"
        >
          <Text style={styles.title}>Join a room</Text>
          <View style={styles.scanRow}>
            <Text style={styles.subtitle}>
              {s.discovering
                ? "Scanning for nearby hosts…"
                : "Discovery stopped"}
            </Text>
            {s.discovering && (
              <ActivityIndicator size="small" color={colors.muted} />
            )}
          </View>

          {s.leftReason ? (
            <View style={styles.leftBanner}>
              <Text style={styles.leftText}>
                {ROOM_LEFT_MESSAGES[s.leftReason] ?? "You left the room."}
              </Text>
            </View>
          ) : null}

          {s.hosts.length === 0 ? (
            <View style={[styles.hostCard, styles.emptyCard]}>
              <Text style={styles.muted}>
                No hosts found yet. Make sure the other phone tapped "Host a
                room" and is on the same Wi-Fi.
              </Text>
            </View>
          ) : (
            s.hosts.map((h) => (
              <View key={h.serviceName} style={styles.hostCard}>
                <View style={styles.hostText}>
                  <Text style={styles.hostName} numberOfLines={1}>
                    {h.name} (Host)
                  </Text>
                  <Text style={styles.muted}>
                    {h.ip}:{h.port}
                  </Text>
                </View>
                <Button
                  title="Connect"
                  size="small"
                  onPress={() => joinHost(h)}
                />
              </View>
            ))
          )}

          <Text style={styles.section}>Scan to join</Text>
          <Button
            title="Scan host's QR code"
            variant="outline"
            onPress={scanToJoin}
          />

          <Text style={styles.section}>Or enter manually</Text>
          <Text style={styles.label}>IP address</Text>
          <TextInput
            style={styles.input}
            placeholder="192.168.1.24"
            placeholderTextColor={colors.muted}
            value={ip}
            onChangeText={onIpChange}
            keyboardType="numeric"
            autoCorrect={false}
          />
          <View style={styles.fieldRow}>
            <View style={styles.portField}>
              <Text style={styles.label}>Port</Text>
              <TextInput
                style={styles.input}
                placeholder="8089"
                placeholderTextColor={colors.muted}
                value={port}
                onChangeText={setPort}
                keyboardType="number-pad"
                maxLength={5}
              />
            </View>
            <View style={styles.roomField}>
              <Text style={styles.label}>Room ID</Text>
              <TextInput
                style={styles.input}
                placeholder="K74-Q2X"
                placeholderTextColor={colors.muted}
                value={room}
                onChangeText={setRoom}
                autoCapitalize="characters"
                maxLength={7}
                autoCorrect={false}
              />
            </View>
          </View>
        </ScrollView>

        <Button
          title="Connect to host"
          variant="success"
          onPress={manualJoin}
          style={styles.bottomButton}
        />
      </View>
    </KeyboardAvoidingView>
  );
}

function Row({ label, value }: { label: string; value: string }) {
  return (
    <View style={styles.row}>
      <Text style={styles.rowLabel}>{label}</Text>
      <Text style={styles.rowValue}>{value}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  content: { paddingHorizontal: space.screen, paddingBottom: 24 },
  title: { color: colors.text, fontSize: 26, fontWeight: "800" },
  subtitle: { color: colors.muted, fontSize: 15 },
  scanRow: {
    flexDirection: "row",
    alignItems: "center",
    gap: 8,
    marginTop: 12,
    marginBottom: 12,
  },
  badge: { marginTop: 14, marginBottom: 16 },
  hostCard: {
    backgroundColor: colors.card,
    borderRadius: radius.card,
    padding: 16,
    marginBottom: 12,
    flexDirection: "row",
    alignItems: "center",
  },
  emptyCard: { paddingVertical: 20 },
  leftBanner: {
    backgroundColor: colors.card,
    borderLeftWidth: 3,
    borderLeftColor: colors.warning,
    borderRadius: 10,
    padding: 12,
    marginBottom: 12,
  },
  leftText: { color: colors.text, fontSize: 14, lineHeight: 19 },
  hostText: { flex: 1, marginRight: 12 },
  hostName: { color: colors.text, fontSize: 17, fontWeight: "700" },
  muted: { color: colors.muted, fontSize: 14, marginTop: 2, lineHeight: 19 },
  section: {
    color: colors.text,
    fontSize: 16,
    fontWeight: "700",
    marginTop: 18,
    marginBottom: 12,
  },
  label: { color: colors.muted, fontSize: 13, marginBottom: 6 },
  input: {
    backgroundColor: colors.card,
    color: colors.text,
    borderRadius: 10,
    borderWidth: 1,
    borderColor: colors.border,
    paddingHorizontal: 12,
    height: 44,
    marginBottom: 14,
    fontSize: 16,
  },
  fieldRow: { flexDirection: "row", gap: 12 },
  portField: { width: 100 },
  roomField: { flex: 1 },
  card: {
    backgroundColor: colors.card,
    borderRadius: radius.card,
    padding: 16,
  },
  row: {
    flexDirection: "row",
    justifyContent: "space-between",
    paddingVertical: 6,
  },
  rowLabel: { color: colors.muted, fontSize: 15 },
  rowValue: { color: colors.text, fontSize: 15, fontWeight: "700" },
  hint: { color: colors.muted, fontSize: 14, marginTop: 16 },
  actions: { marginTop: "auto", paddingHorizontal: space.screen, gap: 12 },
  bottomButton: { marginHorizontal: space.screen },
});
