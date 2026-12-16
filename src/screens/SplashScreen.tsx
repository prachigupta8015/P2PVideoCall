import React, { useEffect, useRef } from "react";
import { Animated, Easing, StyleSheet, Text, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Logo } from "../components/Logo";
import { colors } from "../theme";

const DURATION_MS = 1400;

export function SplashScreen({ onDone }: { onDone: () => void }) {
  const progress = useRef(new Animated.Value(0)).current;
  const insets = useSafeAreaInsets();

  useEffect(() => {
    const anim = Animated.timing(progress, {
      toValue: 1,
      duration: DURATION_MS,
      easing: Easing.inOut(Easing.cubic),
      useNativeDriver: false, // animates width
    });
    anim.start(({ finished }) => finished && onDone());
    return () => anim.stop();
  }, [onDone, progress]);

  return (
    <View style={styles.container}>
      <View style={styles.center}>
        <Logo size={128} />
        <Text style={styles.title}>NearCall</Text>
        <Text style={styles.tagline}>
          Video calls over local Wi-Fi.{"\n"}No internet needed.
        </Text>
      </View>
      <View style={[styles.track, { bottom: insets.bottom + 72 }]}>
        <Animated.View
          style={[
            styles.bar,
            {
              width: progress.interpolate({
                inputRange: [0, 1],
                outputRange: ["0%", "100%"],
              }),
            },
          ]}
        />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: colors.bg,
    alignItems: "center",
    justifyContent: "center",
  },
  center: { alignItems: "center" },
  title: {
    color: colors.text,
    fontSize: 34,
    fontWeight: "800",
    marginTop: 24,
  },
  tagline: {
    color: colors.muted,
    fontSize: 15,
    lineHeight: 20,
    textAlign: "center",
    marginTop: 14,
  },
  track: {
    position: "absolute",
    width: 120,
    height: 4,
    borderRadius: 2,
    backgroundColor: colors.cardAlt,
    overflow: "hidden",
  },
  bar: { height: 4, borderRadius: 2, backgroundColor: colors.primary },
});
