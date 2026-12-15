import React, { useEffect } from "react";
import { ScrollView, StyleSheet, Text, View } from "react-native";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { RootStackParamList } from "../navigation/types";
import { Button } from "../components/Button";
import { StatusBadge } from "../components/StatusBadge";
import { P2PCall } from "../native/P2PCall";
import { useCallStore } from "../store/callStore";
import { colors } from "../theme";

type Props = NativeStackScreenProps<RootStackParamList, "HostLobby">;

export function HostLobbyScreen({ navigation }: Props) {
  const s = useCallStore((st) => st.snapshot);

  // Server lives exactly as long as this screen.
  useEffect(() => {
    P2PCall.startLocalServer();
    return () => P2PCall.stopLocalServer();
  }, []);

  return (
    <ScrollView contentContainerStyle={styles.content}>
      <StatusBadge connection={s.connection} />

      <View style={styles.card}>
        <Text style={styles.label}>ROOM ID</Text>
        <Text style={styles.room} selectable>
          {s.roomId ?? "------"}
        </Text>

        <Text style={styles.label}>CONNECT ADDRESS</Text>
        {s.hostIps.length > 0 ? (
          s.hostIps.map((ip) => (
            <Text key={ip} style={styles.value} selectable>
              {ip}:{s.port}
            </Text>
          ))
        ) : (
          <Text style={styles.warn}>
            No Wi-Fi/hotspot address. Connect to Wi-Fi or turn on hotspot.
          </Text>
        )}
      </View>

      <View style={styles.card}>
        <Text style={styles.label}>CLIENT</Text>
        <Text style={styles.value}>
          {s.peerName ?? "Waiting for a client to join…"}
        </Text>
      </View>

      {s.connection === "failed" && (
        <Button title="Retry" onPress={P2PCall.startLocalServer} />
      )}
      <Button
        title="Stop server"
        variant="danger"
        onPress={() => navigation.goBack()}
      />
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  content: { padding: 20 },
  card: {
    backgroundColor: colors.card,
    borderRadius: 14,
    padding: 16,
    marginBottom: 14,
  },
  label: {
    color: colors.muted,
    fontSize: 12,
    letterSpacing: 1,
    marginTop: 6,
    marginBottom: 4,
  },
  room: {
    color: colors.text,
    fontSize: 40,
    fontWeight: "800",
    letterSpacing: 6,
    marginBottom: 10,
  },
  value: { color: colors.text, fontSize: 18, marginBottom: 4 },
  warn: { color: colors.warning, fontSize: 14 },
});
