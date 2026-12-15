import React from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";
import { colors } from "../theme";

/** Circular action button with an optional caption underneath (Reject / Accept / call controls). */
export function RoundButton({
  glyph,
  caption,
  color,
  textColor = colors.onColor,
  size = 72,
  onPress,
  disabled,
}: {
  glyph: string;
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
        style={({ pressed }) => [
          styles.circle,
          { width: size, height: size, borderRadius: size / 2, backgroundColor: color },
          (pressed || disabled) && styles.dim,
        ]}
      >
        <Text
          style={[
            styles.glyph,
            glyph.length > 1 ? styles.wordGlyph : { fontSize: size * 0.4 },
            { color: textColor },
          ]}
        >
          {glyph}
        </Text>
      </Pressable>
      {caption ? <Text style={styles.caption}>{caption}</Text> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { alignItems: "center" },
  circle: { alignItems: "center", justifyContent: "center" },
  dim: { opacity: 0.55 },
  glyph: { fontWeight: "700" },
  wordGlyph: { fontSize: 12 },
  caption: { color: colors.text, fontSize: 14, marginTop: 8 },
});
