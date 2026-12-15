import React from "react";
import { StyleSheet, Text, View } from "react-native";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { RootStackParamList } from "../navigation/types";
import { Button } from "../components/Button";
import { useCallStore } from "../store/callStore";
import { colors } from "../theme";

type Props = NativeStackScreenProps<RootStackParamList, "Home">;

export function HomeScreen({ navigation }: Props) {
  const deviceName = useCallStore((s) => s.snapshot.deviceName);
  return (
    <View style={styles.container}>
      <Text style={styles.title}>Local P2P Video Call</Text>
      <Text style={styles.subtitle}>
        Both phones must be on the same Wi-Fi network or hotspot. No internet or
        server needed.
      </Text>
      <Text style={styles.device}>This device: {deviceName}</Text>
      <Button
        title="Host a room"
        onPress={() => navigation.navigate("HostLobby")}
      />
      <Button
        title="Join a room"
        variant="secondary"
        onPress={() => navigation.navigate("ClientDiscover")}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    padding: 24,
    justifyContent: "center",
  },
  title: {
    color: colors.text,
    fontSize: 28,
    fontWeight: "700",
  },
  subtitle: {
    color: colors.muted,
    fontSize: 15,
    marginTop: 8,
    lineHeight: 21,
  },
  device: {
    color: colors.muted,
    fontSize: 13,
    marginTop: 24,
    marginBottom: 8,
  },
});
