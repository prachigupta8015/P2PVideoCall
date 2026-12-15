import { createNativeStackNavigator } from "@react-navigation/native-stack";
import React from "react";
import { ClientDiscoverScreen } from "../screens/ClientDiscoverScreen";
import { HomeScreen } from "../screens/HomeScreen";
import { HostLobbyScreen } from "../screens/HostLobbyScreen";
import { colors } from "../theme";
import type { RootStackParamList } from "./types";

const Stack = createNativeStackNavigator<RootStackParamList>();

/** Titles live inside each screen (large in-content headings), so native headers are hidden. */
export function RootNavigator() {
  return (
    <Stack.Navigator
      screenOptions={{
        headerShown: false,
        contentStyle: { backgroundColor: colors.bg },
        animation: "slide_from_right",
      }}
    >
      <Stack.Screen name="Home" component={HomeScreen} />
      <Stack.Screen name="HostLobby" component={HostLobbyScreen} />
      <Stack.Screen name="ClientDiscover" component={ClientDiscoverScreen} />
    </Stack.Navigator>
  );
}
