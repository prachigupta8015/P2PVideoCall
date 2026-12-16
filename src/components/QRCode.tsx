import React, { useMemo } from "react";
import { StyleSheet, View } from "react-native";
import qrcode from "qrcode-generator";

/**
 * QR code rendered with plain Views (pure-JS encoder, no native/SVG dependency).
 * Dark modules in a row are merged into one View, so a typical code is ~150 views, not ~1000.
 */
export function QRCode({ value, size = 180 }: { value: string; size?: number }) {
  const rows = useMemo(() => {
    const qr = qrcode(0, "M");
    qr.addData(value);
    qr.make();
    const n = qr.getModuleCount();
    const runs: { row: number; col: number; len: number }[] = [];
    for (let r = 0; r < n; r++) {
      let c = 0;
      while (c < n) {
        if (!qr.isDark(r, c)) {
          c++;
          continue;
        }
        const start = c;
        while (c < n && qr.isDark(r, c)) {
          c++;
        }
        runs.push({ row: r, col: start, len: c - start });
      }
    }
    return { n, runs };
  }, [value]);

  const cell = size / rows.n;
  return (
    <View style={{ width: size, height: size }}>
      {rows.runs.map((run) => (
        <View
          key={`${run.row}-${run.col}`}
          style={[
            styles.module,
            {
              top: run.row * cell,
              left: run.col * cell,
              width: run.len * cell + 0.5, // +0.5 hides hairline gaps between modules
              height: cell + 0.5,
            },
          ]}
        />
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  module: { position: "absolute", backgroundColor: "#111318" },
});
