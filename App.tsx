import React, { useEffect } from "react";
import { Alert, StatusBar, StyleSheet, View } from "react-native";
import { SafeAreaProvider } from "react-native-safe-area-context";
import { DarkTheme, NavigationContainer } from "@react-navigation/native";
import { RootNavigator } from "./src/navigation/RootNavigator";
import { CallOverlay } from "./src/screens/call/CallOverlay";
import { useCallStore } from "./src/store/callStore";
import { CALL_END_MESSAGES } from "./src/utils/constants";

export default function App() {
  const lastError = useCallStore((s) => s.lastError);
  const lastCallEnd = useCallStore((s) => s.lastCallEnd);

  // Exactly one native event subscription for the whole app.
  useEffect(() => useCallStore.getState().init(), []);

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
        <NavigationContainer theme={DarkTheme}>
          <RootNavigator />
        </NavigationContainer>
        <CallOverlay />
      </View>
    </SafeAreaProvider>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
});
