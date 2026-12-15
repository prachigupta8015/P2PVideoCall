import React, { useEffect, useRef } from "react";
import { Animated, Easing, StyleSheet, Text, View } from "react-native";
import { colors } from "../theme";
import { initialOf } from "../utils/format";

/** Peer initial in a circle, with a soft pulsing ring (ringing / calling screens). */
export function Avatar({ name, ringColor }: { name: string | null; ringColor: string }) {
  const pulse = useRef(new Animated.Value(0)).current;

  useEffect(() => {
    const loop = Animated.loop(
      Animated.timing(pulse, {
        toValue: 1,
        duration: 1600,
        easing: Easing.out(Easing.quad),
        useNativeDriver: true,
      }),
    );
    loop.start();
    return () => loop.stop();
  }, [pulse]);

  return (
    <View style={styles.wrap}>
      <View style={[styles.ring, styles.ringStatic, { borderColor: ringColor }]} />
      <Animated.View
        style={[
          styles.ring,
          {
            borderColor: ringColor,
            opacity: pulse.interpolate({ inputRange: [0, 1], outputRange: [0.5, 0] }),
            transform: [
              { scale: pulse.interpolate({ inputRange: [0, 1], outputRange: [1, 1.18] }) },
            ],
          },
        ]}
      />
      <View style={styles.circle}>
        <Text style={styles.initial}>{initialOf(name)}</Text>
      </View>
    </View>
  );
}

const RING = 164;
const CIRCLE = 112;

const styles = StyleSheet.create({
  wrap: {
    width: RING,
    height: RING,
    alignItems: "center",
    justifyContent: "center",
    alignSelf: "center",
  },
  ring: {
    position: "absolute",
    width: RING,
    height: RING,
    borderRadius: RING / 2,
    borderWidth: 1.5,
  },
  ringStatic: { opacity: 0.35 },
  circle: {
    width: CIRCLE,
    height: CIRCLE,
    borderRadius: CIRCLE / 2,
    backgroundColor: colors.cardAlt,
    alignItems: "center",
    justifyContent: "center",
  },
  initial: { color: colors.text, fontSize: 40, fontWeight: "700" },
});
