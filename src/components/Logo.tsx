import React from "react";
import { StyleSheet, View } from "react-native";
import { colors } from "../theme";

/**
 * NearCall mark: two linked rings (two peers) + a play arrow (video).
 * Drawn with plain Views, so no SVG dependency. Proportions match the launcher icon.
 */
export function Logo({ size = 128, boxed = true }: { size?: number; boxed?: boolean }) {
  const r = size * 0.165;
  const stroke = size * 0.06;
  const cy = size / 2;
  const tri = size * 0.075;

  const ring = (cx: number, color: string) => (
    <View
      style={[
        styles.ring,
        {
          left: cx - r,
          top: cy - r,
          width: r * 2,
          height: r * 2,
          borderRadius: r,
          borderWidth: stroke,
          borderColor: color,
        },
      ]}
    />
  );

  return (
    <View
      style={[
        { width: size, height: size },
        boxed && { backgroundColor: colors.card, borderRadius: size * 0.22 },
      ]}
    >
      {ring(size * 0.4, colors.primary)}
      {ring(size * 0.6, colors.success)}
      {/* right-pointing triangle via the border trick */}
      <View
        style={[
          styles.triangle,
          {
            left: size * 0.475,
            top: cy - tri,
            borderTopWidth: tri,
            borderBottomWidth: tri,
            borderLeftWidth: tri,
          },
        ]}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  ring: { position: "absolute" },
  triangle: {
    position: "absolute",
    width: 0,
    height: 0,
    borderTopColor: "transparent",
    borderBottomColor: "transparent",
    borderLeftColor: "#FFFFFF",
  },
});
