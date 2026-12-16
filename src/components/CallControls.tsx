import React from "react";
import { StyleSheet, View } from "react-native";
import {
  Mic,
  MicOff,
  PhoneOff,
  SwitchCamera,
  Video,
  VideoOff,
} from "lucide-react-native";
import { P2PCall } from "../native/P2PCall";
import { colors } from "../theme";
import { RoundButton } from "./RoundButton";

interface Props {
  micEnabled: boolean;
  camEnabled: boolean;
  bottomInset: number;
}

/**
 * Mic · Camera · Flip · End. Each icon shows the CURRENT state (Mic = live, MicOff = muted);
 * a white button means "this is currently off", matching the usual call-app convention.
 */
export function CallControls({ micEnabled, camEnabled, bottomInset }: Props) {
  return (
    <View style={[styles.bar, { bottom: bottomInset + 48 }]}>
      <RoundButton
        size={56}
        icon={micEnabled ? Mic : MicOff}
        label={micEnabled ? "Mute microphone" : "Unmute microphone"}
        color={micEnabled ? colors.cardAlt : colors.text}
        textColor={micEnabled ? colors.text : colors.onColor}
        onPress={P2PCall.toggleMicrophone}
      />
      <RoundButton
        size={56}
        icon={camEnabled ? Video : VideoOff}
        label={camEnabled ? "Turn camera off" : "Turn camera on"}
        color={camEnabled ? colors.cardAlt : colors.text}
        textColor={camEnabled ? colors.text : colors.onColor}
        onPress={P2PCall.toggleCamera}
      />
      <RoundButton
        size={56}
        icon={SwitchCamera}
        label="Switch camera"
        color={colors.cardAlt}
        textColor={colors.text}
        disabled={!camEnabled}
        onPress={P2PCall.switchCamera}
      />
      <RoundButton
        size={56}
        icon={PhoneOff}
        label="End call"
        color={colors.danger}
        textColor={colors.text}
        onPress={P2PCall.endCall}
      />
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
