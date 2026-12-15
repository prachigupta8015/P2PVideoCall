import React, { useEffect } from "react";
import { Alert, StatusBar } from "react-native";
import { SafeAreaProvider } from "react-native-safe-area-context";
import { DarkTheme, NavigationContainer } from "@react-navigation/native";
import { RootNavigator } from "./src/navigation/RootNavigator";
import { useCallStore } from "./src/store/callStore";

export default function App() {
  const lastError = useCallStore((s) => s.lastError);

  // Exactly one native event subscription for the whole app.
  useEffect(() => useCallStore.getState().init(), []);

  useEffect(() => {
    if (lastError) {
      Alert.alert("Connection problem", lastError.message, [
        { text: "OK", onPress: () => useCallStore.getState().clearError() },
      ]);
    }
  }, [lastError]);

  return (
    <SafeAreaProvider>
      <StatusBar barStyle="light-content" />
      <NavigationContainer theme={DarkTheme}>
        <RootNavigator />
      </NavigationContainer>
    </SafeAreaProvider>
  );
}
