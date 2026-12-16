import React from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";
import type { LucideIcon } from "lucide-react-native";
import { colors } from "../theme";

/** Circular action button (Lucide icon) with an optional caption underneath. */
export function RoundButton({
  icon: Icon,
  label,
  caption,
  color,
  textColor = colors.text,
  size = 72,
  onPress,
  disabled,
}: {
  icon: LucideIcon;
  /** Screen-reader name, e.g. "Mute microphone". Defaults to the caption. */
  label?: string;
  caption?: string;
  color: string;
  textColor?: string;
  size?: number;
  onPress: () => void;
  disabled?: boolean;
}) {
  return (
    <View style={styles.wrap}>
      <Pressable
        onPress={onPress}
        disabled={disabled}
        accessibilityRole="button"
        accessibilityLabel={label ?? caption}
        accessibilityState={{ disabled: !!disabled }}
        hitSlop={8}
        style={({ pressed }) => [
          styles.circle,
          {
            width: size,
            height: size,
            borderRadius: size / 2,
            backgroundColor: color,
          },
          (pressed || disabled) && styles.dim,
        ]}
      >
        <Icon
          color={textColor}
          size={Math.round(size * 0.42)}
          strokeWidth={2.2}
        />
      </Pressable>
      {caption ? <Text style={styles.caption}>{caption}</Text> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { alignItems: "center" },
  circle: { alignItems: "center", justifyContent: "center" },
  dim: { opacity: 0.55 },
  caption: { color: colors.text, fontSize: 14, marginTop: 8 },
});
