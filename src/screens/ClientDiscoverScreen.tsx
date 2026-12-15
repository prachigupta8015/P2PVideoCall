import React, { useEffect, useState } from "react";
import {
  ActivityIndicator,
  Alert,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from "react-native";
import { Button } from "../components/Button";
import { StatusBadge } from "../components/StatusBadge";
import { P2PCall, type DiscoveredHost } from "../native/P2PCall";
import { useCallStore } from "../store/callStore";
import { colors } from "../theme";
import { ensureCallPermissions } from "../utils/permissions";

const IPV4 = /^(25[0-5]|2[0-4]\d|1?\d?\d)(\.(25[0-5]|2[0-4]\d|1?\d?\d)){3}$/;

export function ClientDiscoverScreen() {
  const s = useCallStore((st) => st.snapshot);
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

  const manualJoin = () => {
    const p = Number(port);
    if (!IPV4.test(ip.trim())) {
      return Alert.alert(
        "Invalid IP",
        "Enter an IPv4 address like 192.168.1.5",
      );
    }
    if (!Number.isInteger(p) || p < 1 || p > 65535) {
      return Alert.alert("Invalid port", "Port must be between 1 and 65535.");
    }
    if (room.trim().length !== 6) {
      return Alert.alert(
        "Invalid room ID",
        "The room ID shown on the host has 6 characters.",
      );
    }
    joinHost({ ip: ip.trim(), port: p, roomId: room.trim().toUpperCase() });
  };

  // ---------- Connected / connecting view ----------
  if (s.role === "client") {
    const detail =
      s.connection === "reconnecting"
        ? `attempt ${s.reconnectAttempt}/${s.maxReconnectAttempts}`
        : undefined;
    return (
      <View style={styles.content}>
        <StatusBadge connection={s.connection} detail={detail} />
        <View style={styles.card}>
          <Text style={styles.label}>HOST</Text>
          <Text style={styles.value}>{s.peerName ?? s.targetIp}</Text>
          <Text style={styles.muted}>
            {s.targetIp}:{s.targetPort} · Room {s.targetRoom}
          </Text>
        </View>
        {s.connection === "connected" && s.call === "idle" && (
          <Button
            title="Start video call"
            onPress={async () => {
              if (await ensureCallPermissions()) {
                P2PCall.startVideoCall();
              }
            }}
          />
        )}
        {(s.connection === "failed" || s.connection === "reconnecting") && (
          <Button title="Retry now" onPress={P2PCall.reconnect} />
        )}
        <Button
          title="Disconnect"
          variant="danger"
          onPress={P2PCall.disconnect}
        />
      </View>
    );
  }

  // ---------- Discovery view ----------
  return (
    <ScrollView
      contentContainerStyle={styles.content}
      keyboardShouldPersistTaps="handled"
    >
      <View style={styles.row}>
        <Text style={styles.section}>Hosts on this network</Text>
        {s.discovering && <ActivityIndicator color={colors.primary} />}
      </View>

      {s.hosts.length === 0 ? (
        <Text style={styles.muted}>
          Searching… make sure the host has started a room.
        </Text>
      ) : (
        s.hosts.map((h) => (
          <Pressable
            key={h.serviceName}
            style={styles.hostItem}
            onPress={() => joinHost(h)}
          >
            <Text style={styles.value}>{h.name}</Text>
            <Text style={styles.muted}>
              Room {h.roomId} · {h.ip}:{h.port}
            </Text>
          </Pressable>
        ))
      )}

      <Text style={[styles.section, styles.manualTitle]}>
        Or connect manually
      </Text>
      <TextInput
        style={styles.input}
        placeholder="Host IP (e.g. 192.168.1.5)"
        placeholderTextColor={colors.muted}
        value={ip}
        onChangeText={setIp}
        keyboardType="numeric"
        autoCorrect={false}
      />
      <TextInput
        style={styles.input}
        placeholder="Port"
        placeholderTextColor={colors.muted}
        value={port}
        onChangeText={setPort}
        keyboardType="number-pad"
      />
      <TextInput
        style={styles.input}
        placeholder="Room ID"
        placeholderTextColor={colors.muted}
        value={room}
        onChangeText={setRoom}
        autoCapitalize="characters"
        maxLength={6}
        autoCorrect={false}
      />
      <Button title="Connect" onPress={manualJoin} />
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  content: { padding: 20 },
  row: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    marginBottom: 10,
  },
  section: { color: colors.text, fontSize: 17, fontWeight: "600" },
  manualTitle: { marginTop: 28, marginBottom: 10 },
  card: {
    backgroundColor: colors.card,
    borderRadius: 14,
    padding: 16,
    marginBottom: 6,
  },
  hostItem: {
    backgroundColor: colors.card,
    borderRadius: 12,
    padding: 14,
    marginBottom: 10,
  },
  label: {
    color: colors.muted,
    fontSize: 12,
    letterSpacing: 1,
    marginBottom: 4,
  },
  value: { color: colors.text, fontSize: 17, fontWeight: "600" },
  muted: { color: colors.muted, fontSize: 14, marginTop: 2 },
  input: {
    backgroundColor: colors.card,
    color: colors.text,
    borderRadius: 10,
    borderWidth: 1,
    borderColor: colors.border,
    paddingHorizontal: 14,
    paddingVertical: 12,
    marginBottom: 10,
    fontSize: 16,
  },
});
