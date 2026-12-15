import { createNativeStackNavigator } from "@react-navigation/native-stack";
import React from "react";
import { ClientDiscoverScreen } from "../screens/ClientDiscoverScreen";
import { HomeScreen } from "../screens/HomeScreen";
import { HostLobbyScreen } from "../screens/HostLobbyScreen";
import { colors } from "../theme";
import type { RootStackParamList } from "./types";

const Stack = createNativeStackNavigator<RootStackParamList>();

export function RootNavigator() {
  return (
    <Stack.Navigator
      screenOptions={{
        headerStyle: { backgroundColor: colors.bg },
        headerTintColor: colors.text,
        contentStyle: { backgroundColor: colors.bg },
      }}
    >
      <Stack.Screen
        name="Home"
        component={HomeScreen}
        options={{ title: "P2P Video Call" }}
      />
      <Stack.Screen
        name="HostLobby"
        component={HostLobbyScreen}
        options={{ title: "Host a room" }}
      />
      <Stack.Screen
        name="ClientDiscover"
        component={ClientDiscoverScreen}
        options={{ title: "Join a room" }}
      />
    </Stack.Navigator>
  );
}
