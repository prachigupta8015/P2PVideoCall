import React from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";
import { P2PCall } from "../native/P2PCall";
import { colors } from "../theme";

interface Props {
  micEnabled: boolean;
  camEnabled: boolean;
}

export function CallControls({ micEnabled, camEnabled }: Props) {
  return (
    <View style={styles.bar}>
      <Control
        label={micEnabled ? "Mute" : "Unmute"}
        active={!micEnabled}
        onPress={P2PCall.toggleMicrophone}
      />
      <Control
        label={camEnabled ? "Cam off" : "Cam on"}
        active={!camEnabled}
        onPress={P2PCall.toggleCamera}
      />
      <Control
        label="Flip"
        disabled={!camEnabled}
        onPress={P2PCall.switchCamera}
      />
      <Control label="End" danger onPress={P2PCall.endCall} />
    </View>
  );
}

function Control(props: {
  label: string;
  onPress: () => void;
  active?: boolean;
  danger?: boolean;
  disabled?: boolean;
}) {
  const { label, onPress, active, danger, disabled } = props;
  return (
    <Pressable
      onPress={onPress}
      disabled={disabled}
      style={({ pressed }) => [
        styles.btn,
        active && styles.btnActive,
        danger && styles.btnDanger,
        (pressed || disabled) && styles.btnDim,
      ]}
    >
      <Text style={[styles.label, active && styles.labelActive]}>{label}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  bar: {
    position: "absolute",
    left: 0,
    right: 0,
    bottom: 40,
    flexDirection: "row",
    justifyContent: "space-evenly",
  },
  btn: {
    width: 72,
    height: 72,
    borderRadius: 36,
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "rgba(255,255,255,0.18)",
  },
  btnActive: { backgroundColor: colors.text },
  btnDanger: { backgroundColor: colors.danger },
  btnDim: { opacity: 0.5 },
  label: { color: colors.text, fontSize: 13, fontWeight: "600" },
  labelActive: { color: colors.bg },
});
