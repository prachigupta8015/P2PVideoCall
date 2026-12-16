import { X } from "lucide-react-native";
import React from "react";
import { StyleSheet, Text, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Avatar } from "../../components/Avatar";
import { RoundButton } from "../../components/RoundButton";
import { P2PCall } from "../../native/P2PCall";
import { useCallStore } from "../../store/callStore";
import { colors } from "../../theme";
import { formatRoomId } from "../../utils/format";

/** Same layout as the incoming screen, so the two phones mirror each other while ringing. */
export function OutgoingCallScreen() {
  const s = useCallStore((st) => st.snapshot);
  const insets = useSafeAreaInsets();

  const details = [
    s.targetIp,
    s.targetRoom ? `Room ${formatRoomId(s.targetRoom)}` : null,
  ]
    .filter(Boolean)
    .join(" · ");

  return (
    <View
      style={[
        styles.container,
        {
          paddingTop: insets.top + 100,
          paddingBottom: insets.bottom + 48,
          paddingLeft: insets.left,
          paddingRight: insets.right,
        },
      ]}
    >
      <Text style={styles.caption}>Calling…</Text>
      <View style={styles.avatar}>
        <Avatar name={s.peerName} ringColor={colors.primary} />
      </View>
      <Text style={styles.name}>{s.peerName ?? "Host"}</Text>
      {details ? <Text style={styles.details}>{details}</Text> : null}

      <View style={styles.actions}>
        <RoundButton
          icon={X}
          caption="Cancel"
          color={colors.danger}
          textColor={colors.text}
          onPress={P2PCall.endCall}
        />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, alignItems: "center", backgroundColor: colors.bg },
  caption: { color: colors.muted, fontSize: 15 },
  avatar: { marginTop: 36 },
  name: { color: colors.text, fontSize: 26, fontWeight: "800", marginTop: 28 },
  details: { color: colors.muted, fontSize: 14, marginTop: 8 },
  actions: { marginTop: "auto" },
});
