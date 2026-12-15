import React from "react";
import { StyleSheet, View } from "react-native";
import { P2PCall } from "../native/P2PCall";
import { colors } from "../theme";
import { RoundButton } from "./RoundButton";

interface Props {
  micEnabled: boolean;
  camEnabled: boolean;
  bottomInset: number;
}

/** Mute · Cam · Flip · End. A white button means "this is currently off". */
export function CallControls({ micEnabled, camEnabled, bottomInset }: Props) {
  return (
    <View style={[styles.bar, { bottom: bottomInset + 48 }]}>
      <RoundButton
        size={56}
        glyph={micEnabled ? "Mute" : "Unmute"}
        color={micEnabled ? colors.cardAlt : colors.text}
        textColor={micEnabled ? colors.text : colors.onColor}
        onPress={P2PCall.toggleMicrophone}
      />
      <RoundButton
        size={56}
        glyph={camEnabled ? "Cam" : "Cam on"}
        color={camEnabled ? colors.cardAlt : colors.text}
        textColor={camEnabled ? colors.text : colors.onColor}
        onPress={P2PCall.toggleCamera}
      />
      <RoundButton
        size={56}
        glyph="Flip"
        color={colors.cardAlt}
        textColor={colors.text}
        disabled={!camEnabled}
        onPress={P2PCall.switchCamera}
      />
      <RoundButton size={56} glyph="End" color={colors.danger} onPress={P2PCall.endCall} />
    </View>
  );
}

const styles = StyleSheet.create({
  bar: {
    position: "absolute",
    left: 0,
    right: 0,
    flexDirection: "row",
    justifyContent: "center",
    gap: 16,
  },
});
