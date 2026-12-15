import React from "react";
import { StyleSheet, Text, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { VideoView } from "../../components/VideoView";
import { CallControls } from "../../components/CallControls";
import { useCallStore } from "../../store/callStore";
import { colors } from "../../theme";
import { CONNECT_STATUS } from "../../utils/constants";

export function InCallScreen() {
  const s = useCallStore((st) => st.snapshot);
  const insets = useSafeAreaInsets();
  const peer = s.peerName ?? "Peer";

  return (
    <View style={styles.container}>
      {/* Remote video (full screen) or placeholder */}
      {s.remoteCam ? (
        <VideoView streamType="remote" style={StyleSheet.absoluteFill} />
      ) : (
        <View style={styles.placeholder}>
          <Text style={styles.placeholderText}>
            {s.remoteBackground
              ? `${peer} switched to another app. Video paused`
              : `${peer} turned off the camera`}
          </Text>
        </View>
      )}

      {/* Top bar */}
      <View style={[styles.topBar, { paddingTop: insets.top + 12 }]}>
        <Text style={styles.peer}>{peer}</Text>
        <Text style={styles.status}>{CONNECT_STATUS[s.call] ?? s.call}</Text>
        {!s.remoteMic && <Text style={styles.muted}>{peer} is muted</Text>}
        {s.audioInterrupted && (
          <Text style={styles.muted}>
            Your audio is paused by another call or app
          </Text>
        )}
      </View>

      {/* Local preview (picture-in-picture) */}
      {s.camEnabled ? (
        <VideoView
          streamType="local"
          mirror={s.frontCamera}
          zOrderMediaOverlay
          style={[styles.pip, { top: insets.top + 80 }]}
        />
      ) : (
        <View style={[styles.pip, styles.pipOff, { top: insets.top + 80 }]}>
          <Text style={styles.pipOffText}>Camera off</Text>
        </View>
      )}

      <CallControls micEnabled={s.micEnabled} camEnabled={s.camEnabled} />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: "#000" },
  placeholder: {
    ...StyleSheet.absoluteFill,
    alignItems: "center",
    justifyContent: "center",
  },
  placeholderText: { color: colors.muted, fontSize: 16 },
  topBar: { position: "absolute", left: 0, right: 0, alignItems: "center" },
  peer: { color: colors.text, fontSize: 20, fontWeight: "700" },
  status: { color: colors.muted, fontSize: 14, marginTop: 2 },
  muted: { color: colors.warning, fontSize: 13, marginTop: 4 },
  pip: {
    position: "absolute",
    right: 16,
    width: 110,
    height: 160,
    borderRadius: 12,
    overflow: "hidden",
  },
  pipOff: {
    backgroundColor: colors.card,
    alignItems: "center",
    justifyContent: "center",
  },
  pipOffText: { color: colors.muted, fontSize: 12 },
});
