import React from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { RootStackParamList } from "../navigation/types";
import { useCallStore } from "../store/callStore";
import { colors, radius, space } from "../theme";

type Props = NativeStackScreenProps<RootStackParamList, "Home">;

export function HomeScreen({ navigation }: Props) {
  const insets = useSafeAreaInsets();
  const localIps = useCallStore((s) => s.snapshot.localIps);
  const ip = localIps[0];

  return (
    <View
      style={[
        styles.container,
        {
          paddingTop: insets.top + 40,
          paddingBottom: insets.bottom + 24,
          paddingLeft: insets.left + space.screen,
          paddingRight: insets.right + space.screen,
        },
      ]}
    >
      <Text style={styles.title}>NearCall</Text>
      <Text style={styles.subtitle}>
        Video call over local Wi-Fi. No internet needed.
      </Text>

      <View style={styles.cards}>
        <ActionCard
          title="Host a room"
          body="Start a local server and wait for a client to call."
          onPress={() => navigation.navigate("HostLobby")}
        />
        <ActionCard
          title="Join a room"
          body="Find a nearby host or enter its IP address."
          onPress={() => navigation.navigate("ClientDiscover")}
        />
      </View>

      <View style={styles.footerRow}>
        <View
          style={[
            styles.dot,
            { backgroundColor: ip ? colors.success : colors.warning },
          ]}
        />
        <Text style={styles.footer}>
          {ip
            ? `Wi-Fi connected · ${ip}`
            : "No Wi-Fi or hotspot. Connect both phones to the same network."}
        </Text>
      </View>
    </View>
  );
}

function ActionCard(props: { title: string; body: string; onPress: () => void }) {
  return (
    <Pressable
      onPress={props.onPress}
      style={({ pressed }) => [styles.card, pressed && styles.pressed]}
    >
      <Text style={styles.cardTitle}>{props.title}</Text>
      <Text style={styles.cardBody}>{props.body}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: colors.bg,
    paddingHorizontal: space.screen,
  },
  title: { color: colors.text, fontSize: 28, fontWeight: "800" },
  subtitle: { color: colors.muted, fontSize: 15, lineHeight: 20, marginTop: 10 },
  cards: { marginTop: 56, gap: 16 },
  card: {
    backgroundColor: colors.card,
    borderRadius: radius.card,
    minHeight: 140,
    paddingHorizontal: 16,
    justifyContent: "center",
  },
  pressed: { opacity: 0.75 },
  cardTitle: { color: colors.text, fontSize: 19, fontWeight: "700" },
  cardBody: { color: colors.muted, fontSize: 14, lineHeight: 19, marginTop: 6 },
  footerRow: {
    marginTop: "auto",
    flexDirection: "row",
    alignItems: "center",
  },
  dot: { width: 7, height: 7, borderRadius: 4, marginRight: 8 },
  footer: { color: colors.muted, fontSize: 13, flexShrink: 1 },
});
