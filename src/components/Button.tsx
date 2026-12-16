import React from "react";
import {
  ActivityIndicator,
  Pressable,
  StyleSheet,
  Text,
  type StyleProp,
  type ViewStyle,
} from "react-native";
import { colors, radius } from "../theme";

type Variant = "primary" | "success" | "danger" | "outline" | "secondary";

interface Props {
  title: string;
  onPress: () => void;
  variant?: Variant;
  size?: "large" | "small";
  disabled?: boolean;
  loading?: boolean;
  style?: StyleProp<ViewStyle>;
}

const FILL: Record<Variant, ViewStyle> = {
  primary: { backgroundColor: colors.primary },
  success: { backgroundColor: colors.success },
  danger: { backgroundColor: colors.danger },
  outline: { borderWidth: 1.5, borderColor: colors.primary },
  secondary: { backgroundColor: colors.cardAlt },
};

const TEXT_COLOR: Record<Variant, string> = {
  primary: colors.onColor,
  success: colors.onColor,
  danger: colors.onColor,
  outline: colors.primary,
  secondary: colors.text,
};

export function Button({
  title,
  onPress,
  variant = "primary",
  size = "large",
  disabled,
  loading,
  style,
}: Props) {
  return (
    <Pressable
      onPress={onPress}
      disabled={disabled || loading}
      style={({ pressed }) => [
        styles.base,
        size === "small" ? styles.small : styles.large,
        FILL[variant],
        (pressed || disabled) && styles.dim,
        style,
      ]}
    >
      {loading ? (
        <ActivityIndicator color={TEXT_COLOR[variant]} />
      ) : (
        <Text
          style={[
            size === "small" ? styles.textSmall : styles.text,
            { color: TEXT_COLOR[variant] },
          ]}
        >
          {title}
        </Text>
      )}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  base: {
    borderRadius: radius.button,
    alignItems: "center",
    justifyContent: "center",
  },
  large: { height: 52, paddingHorizontal: 24 },
  small: { height: 44, paddingHorizontal: 16, borderRadius: 10 },
  dim: { opacity: 0.6 },
  text: { fontSize: 16, fontWeight: "700" },
  textSmall: { fontSize: 13, fontWeight: "700" },
});
