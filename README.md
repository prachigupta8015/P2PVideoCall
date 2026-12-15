# Local P2P Video Calling Application

An Android-only peer-to-peer video calling application built using React Native, TypeScript, Kotlin, and WebRTC.

## Overview

This application enables two Android devices to establish real-time audio and video communication over the same local Wi-Fi network or mobile hotspot without relying on cloud-based services.

## Technology Stack

- React Native
- TypeScript
- Kotlin
- WebRTC
- Android Network Service Discovery (NSD)
- Local WebSocket Signaling

## Application Modes

- **Host:** Starts a local signaling server, generates a room ID, and accepts incoming video call requests.
- **Client:** Discovers or connects to the Host and initiates video calls.

## Project Status

Currently in initial development.

## Restrictions

- Android only
- No cloud backend
- No Firebase or Supabase
- No external signaling server
- Local network communication only

## Development

Setup and installation instructions will be added as development progresses.