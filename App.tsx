import React, { useCallback, useEffect, useState } from "react";
import { Alert, StatusBar, StyleSheet, View } from "react-native";
import { SafeAreaProvider } from "react-native-safe-area-context";
import { DarkTheme, NavigationContainer } from "@react-navigation/native";
import { RootNavigator } from "./src/navigation/RootNavigator";
import { CallOverlay } from "./src/screens/call/CallOverlay";
import { SplashScreen } from "./src/screens/SplashScreen";
import { useCallStore } from "./src/store/callStore";
import { P2PCall } from "./src/native/P2PCall";
import { CALL_END_MESSAGES } from "./src/utils/constants";
import { colors } from "./src/theme";

export default function App() {
  const lastError = useCallStore((s) => s.lastError);
  const lastCallEnd = useCallStore((s) => s.lastCallEnd);
  const inRoom = useCallStore((s) => s.snapshot.role !== "none");
  const [splashDone, setSplashDone] = useState(false);
  const finishSplash = useCallback(() => setSplashDone(true), []);

  // Exactly one native event subscription for the whole app.
  useEffect(() => useCallStore.getState().init(), []);

  // While hosting or joined (incl. calls) keep the display on: a screen timeout would otherwise
  // count as "in background" and close the room after 30 s.
  useEffect(() => P2PCall.setKeepScreenOn(inRoom), [inRoom]);

  useEffect(() => {
    if (lastError) {
      Alert.alert("Problem", lastError.message, [
        { text: "OK", onPress: () => useCallStore.getState().clearError() },
      ]);
    }
  }, [lastError]);

  useEffect(() => {
    if (!lastCallEnd) {
      return;
    }
    const message = CALL_END_MESSAGES[lastCallEnd.reason];
    if (message) {
      Alert.alert("Call ended", message);
    }
    useCallStore.getState().clearCallEnd();
  }, [lastCallEnd]);

  return (
    <SafeAreaProvider>
      <StatusBar barStyle="light-content" />
      <View style={styles.root}>
        {splashDone ? (
          <>
            <NavigationContainer theme={DarkTheme}>
              <RootNavigator />
            </NavigationContainer>
            <CallOverlay />
          </>
        ) : (
          <SplashScreen onDone={finishSplash} />
        )}
      </View>
    </SafeAreaProvider>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, backgroundColor: colors.bg },
});
