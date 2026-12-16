import React, { useEffect, useState } from "react";
import { ActivityIndicator, StyleSheet, Text, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Button } from "../../components/Button";
import { CallControls } from "../../components/CallControls";
import { Pill } from "../../components/StatusBadge";
import { VideoView } from "../../components/VideoView";
import { P2PCall } from "../../native/P2PCall";
import { useCallStore } from "../../store/callStore";
import { colors, radius } from "../../theme";
import { formatDuration } from "../../utils/format";

const STATUS: Record<string, { label: string; color: string }> = {
  connecting: { label: "Connecting…", color: colors.warning },
  active: { label: "Connected", color: colors.success },
  reconnecting: { label: "Reconnecting…", color: colors.warning },
};

/** Call duration, counted from the first time media connected (reconnects don't reset it). */
function useCallDuration(connected: boolean): string | null {
  const [startedAt, setStartedAt] = useState<number | null>(null);
  const [now, setNow] = useState(Date.now());

  useEffect(() => {
    if (connected && startedAt === null) {
      setStartedAt(Date.now());
    }
  }, [connected, startedAt]);

  useEffect(() => {
    if (startedAt === null) {
      return undefined;
    }
    const id = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(id);
  }, [startedAt]);

  return startedAt === null ? null : formatDuration(now - startedAt);
}

export function InCallScreen() {
  const s = useCallStore((st) => st.snapshot);
  const insets = useSafeAreaInsets();
  const peer = s.peerName ?? "Peer";
  const reconnecting = s.call === "reconnecting";
  const duration = useCallDuration(s.call === "active");
  const status = STATUS[s.call] ?? { label: s.call, color: colors.muted };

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

      {/* Top bar: status + timer */}
      <View
        style={[
          styles.topBar,
          {
            top: insets.top + 16,
            left: insets.left + 20,
            right: insets.right + 20,
          },
        ]}
      >
        <Pill label={status.label} color={status.color} />
        <Text style={styles.timer}>{duration ?? "00:00"}</Text>
      </View>

      {/* Notices */}
      <View
        style={[
          styles.notices,
          {
            top: insets.top + 64,
            left: insets.left + 20,
            right: insets.right + 140,
          },
        ]}
      >
        {!s.remoteMic && <Notice text={`${peer} is muted`} />}
        {s.audioInterrupted && (
          <Notice text="Your audio is paused by another call or app" />
        )}
      </View>

      {/* Local preview (picture-in-picture). TextureView-based, so overlays draw above it. */}
      {s.camEnabled ? (
        <VideoView
          streamType="local"
          mirror={s.frontCamera}
          style={[
            styles.pip,
            { top: insets.top + 64, right: insets.right + 20 },
          ]}
        />
      ) : (
        <View
          style={[
            styles.pip,
            styles.pipOff,
            { top: insets.top + 64, right: insets.right + 20 },
          ]}
        >
          <Text style={styles.pipText}>
            {s.camEnabled ? "You" : "Camera off"}
          </Text>
        </View>
      )}

      <CallControls
        micEnabled={s.micEnabled}
        camEnabled={s.camEnabled}
        bottomInset={insets.bottom}
      />

      {reconnecting && (
        <View style={styles.dim}>
          <ActivityIndicator size={56} color={colors.warning} />
          <Text style={styles.lostTitle}>Connection lost</Text>
          <Text style={styles.lostBody}>Reconnecting…</Text>
          <Button
            title="End call"
            variant="danger"
            size="small"
            onPress={P2PCall.endCall}
            style={styles.lostEnd}
          />
        </View>
      )}
    </View>
  );
}

function Notice({ text }: { text: string }) {
  return (
    <View style={styles.notice}>
      <Text style={styles.noticeText}>{text}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: "#14171D" },
  placeholder: {
    ...StyleSheet.absoluteFill,
    alignItems: "center",
    justifyContent: "center",
    paddingHorizontal: 32,
  },
  placeholderText: { color: colors.muted, fontSize: 16, textAlign: "center" },
  topBar: {
    position: "absolute",
    left: 20,
    right: 20,
    flexDirection: "row",
    justifyContent: "space-between",
    alignItems: "center",
  },
  timer: {
    color: colors.text,
    fontSize: 16,
    fontWeight: "700",
    fontVariant: ["tabular-nums"],
  },
  notices: { position: "absolute", left: 20, right: 140, gap: 8 },
  notice: {
    alignSelf: "flex-start",
    backgroundColor: "rgba(15,17,21,0.75)",
    borderRadius: radius.pill,
    paddingHorizontal: 12,
    paddingVertical: 6,
  },
  noticeText: { color: colors.warning, fontSize: 13, fontWeight: "600" },
  pip: {
    position: "absolute",
    right: 20,
    width: 100,
    height: 140,
    borderRadius: 14,
    overflow: "hidden",
  },
  pipOff: {
    backgroundColor: colors.cardAlt,
    borderWidth: 1,
    borderColor: colors.border,
    alignItems: "center",
    justifyContent: "center",
  },
  pipText: { color: colors.muted, fontSize: 13 },
  dim: {
    ...StyleSheet.absoluteFill,
    backgroundColor: "rgba(15,17,21,0.78)",
    alignItems: "center",
    justifyContent: "center",
  },
  lostTitle: {
    color: colors.text,
    fontSize: 20,
    fontWeight: "800",
    marginTop: 20,
  },
  lostBody: { color: colors.muted, fontSize: 15, marginTop: 8 },
  lostEnd: { marginTop: 20, paddingHorizontal: 28 },
});
