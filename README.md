# Local P2P Video Calling (Android)

A peer-to-peer video calling app for **two Android devices on the same Wi-Fi network or hotspot**.
It's built with **React Native (New Architecture) + TypeScript + Kotlin + WebRTC**.

There is **no cloud of any kind**: no Firebase, no STUN/TURN and no external signaling server.
One phone (the **Host**) runs a tiny WebSocket signaling server, and the other phone (the **Client**) finds it on the LAN and calls it. Media flows directly between the two phones.

| | |
|---|---|
| 📦 APK | See [Releases](../../releases) → `p2p-video-call-v1.0.apk` |
| 🎥 Demo video | See [Releases](../../releases) → `demo.mp4` |
| Platform | Android 7.0+ (API 24) |

---

## Features

- **Host mode:** starts a local signaling server on port `8089`, generates a 6-character room ID, advertises itself with NSD (mDNS), and accepts or rejects incoming calls.
- **Client mode:** auto-discovers Hosts on the network, or connects manually with IP + room ID, then starts a video call.
- **Video call:** front/back camera switch, mute/unmute mic, camera on/off, and remote mute/camera indicators. Audio uses the speakerphone, or a headset when one is connected.
- **Resilience:** signaling auto-reconnects with backoff, a broken media path triggers an ICE restart with a 20 s grace period, and the call survives app backgrounding and audio interruptions.
- **Clean lifecycle:** one native event subscription, and every camera, mic, socket, NSD and timer resource is released in one place.

### Beyond the brief
- **QR join:** the Host lobby shows a QR code (`ip:port:room`); the Client can scan it instead of typing. Uses ZXing (offline).

---

## Quick start

### Install the APK
1. Download the APK from Releases onto **both** phones and install it (allow "install unknown apps").
2. Connect both phones to the **same Wi-Fi** network, or have one phone turn on its hotspot and the other join it.

### Make a call
1. **Phone A** → **Host a room**. It shows a room ID (e.g. `K7QP2M`) and its IP address(es).
2. **Phone B** → **Join a room**. The Host appears under "Hosts on this network"; tap it.
   If discovery is blocked on your network, type the Host's IP and the room ID manually and tap **Connect**.
3. Phone B → **Start video call** → grant camera and mic.
4. Phone A → **Accept** → grant camera and mic. You're in the call.

---

## Build from source

### Requirements
| Tool | Version |
|---|---|
| Node.js | ≥ 22.11 (`.nvmrc` = 24 → `nvm use`) |
| JDK | 21 |
| Android SDK | compileSdk 37, Build-Tools 37 |
| Android NDK | 28.2.13676358 |
| OS | Linux / macOS / Windows (no Mac needed; Android only) |

### Run (debug)
```bash
nvm use
npm install
npx react-native run-android
```

### Release APK
```bash
cd android
./gradlew assembleRelease
# -> android/app/build/outputs/apk/release/app-release.apk
```

---

## Architecture

**Kotlin owns all connection and call logic; React Native only renders state and sends user intents.**
Every native callback (sockets, NSD, network changes, WebRTC, audio focus, lifecycle) is posted onto **one single-threaded executor** inside `CallManager`. State is therefore never touched concurrently, so there are no locks and no races. After every change the module emits **one full state snapshot** to JS.

```mermaid
flowchart TB
  subgraph JS["React Native (TypeScript)"]
    UI["Screens<br/>Home · HostLobby · ClientDiscover<br/>CallOverlay: Incoming · Outgoing · InCall"]
    Store["zustand store<br/>(single event subscription)"]
    Wrapper["src/native/P2PCall.ts"]
    VV["&lt;RTCVideoView&gt; (Fabric component)"]
    UI --> Store
    UI -- "user intents" --> Wrapper
    Store -- "subscribe once" --> Wrapper
    UI --> VV
  end

  subgraph Native["Android (Kotlin)"]
    Module["P2PCallModule<br/>(TurboModule + LifecycleEventListener)"]
    CM["CallManager<br/>single-thread state machine"]
    Srv["SignalingServer<br/>(Host, Java-WebSocket :8089)"]
    Cli["SignalingClient<br/>(Client, reconnect + backoff)"]
    NSD["NsdHelper<br/>_p2pcall._tcp"]
    Eng["WebRtcEngine<br/>(one per call)"]
    Audio["AudioController<br/>(mode, route, focus)"]
    Svc["CallService<br/>(foreground service)"]
    Sinks["VideoSinks (local / remote)"]
    View["RTCVideoView<br/>(SurfaceViewRenderer)"]
    Module --> CM
    CM --> Srv & Cli & NSD & Eng & Audio & Svc
    Eng --> Sinks --> View
  end

  Wrapper -- "TurboModule calls" --> Module
  Module -- "P2PCallEvent<br/>(state / error / incomingCall / callEnded …)" --> Store
  VV -. "codegen" .- View
```

### Why this split
- **Single source of truth:** the JS UI cannot go out of sync, because it just renders the latest native snapshot.
- **Video never crosses the JS bridge:** frames go WebRTC → `ProxyVideoSink` → `SurfaceViewRenderer` entirely in native code. JS only places the view.
- **Lifecycle-safe:** sockets, WebRTC and the foreground service live in Kotlin, so a JS reload (`invalidate()`) releases everything deterministically.

---

## Signaling

Transport is a plain WebSocket (`ws://<host-ip>:8089`) carrying JSON messages `{ "type": ..., ... }`.
**The Client is always the offerer.** That includes ICE restarts, so there is never offer "glare".

### Connection + call flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant H as Host

  Note over H: startLocalServer()<br/>room = K7QP2M, NSD register
  C->>C: NSD discover _p2pcall._tcp (or manual IP)
  C->>H: WebSocket connect ws://ip:8089
  C->>H: hello {roomId, clientId, name}
  alt room ok
    H-->>C: welcome {name}
  else wrong room / busy
    H-->>C: reject {bad_room | room_full}
  end

  C->>H: call_request {name}
  Note over H: Incoming call UI
  alt accepted
    H-->>C: call_accept
    Note over H,C: both create camera/mic tracks + PeerConnection
    C->>H: offer {sdp}
    H-->>C: answer {sdp}
    C-)H: ice {candidate} …
    H-)C: ice {candidate} …
    Note over H,C: ICE connected → media flows P2P (DTLS-SRTP)
  else declined / busy
    H-->>C: call_reject {declined | busy}
  end

  C-)H: media_state {mic, cam, bg}
  H-)C: media_state {mic, cam, bg}
  C->>H: hangup {reason}
```

### Message reference

| Type | Direction | Payload | Meaning |
|---|---|---|---|
| `hello` | C → H | `roomId, clientId, name` | Join a room (clientId lets a reconnect replace the old socket) |
| `welcome` | H → C | `name` | Joined |
| `reject` | H → C | `reason: bad_room \| room_full` | Join refused |
| `call_request` | C → H | `name` | Ring the Host |
| `call_cancel` | C → H | — | Caller gave up (or 30 s ring timeout) |
| `call_accept` | H → C | — | Host answered; Client now sends the offer |
| `call_reject` | H → C | `reason: declined \| busy` | Call refused |
| `offer` / `answer` | C → H / H → C | `sdp` | SDP exchange (also used for ICE restart) |
| `ice` | both | `candidate, sdpMid, sdpMLineIndex` | Trickle ICE (host candidates only) |
| `media_state` | both | `mic, cam, bg` | What the peer is actually sending, plus whether its app is in background |
| `ice_restart_request` | H → C | — | Host saw media break; asks the Client to re-offer |
| `hangup` | both | `reason` | Call ended |

### ICE without STUN/TURN
`RTCConfiguration(iceServers = [])` makes WebRTC use only **host candidates** (the phones' LAN IPs). That is enough when both devices share a subnet. The other settings are BUNDLE (`max-bundle`), RTCP-mux, no TCP candidates, and continual gathering, so a network change produces new candidates without user action.

---

## Native module API (Module 3)

`specs/NativeP2PCall.ts` (TurboModule, codegen) → `P2PCallModule.kt`

| Method | Description |
|---|---|
| `startLocalServer()` / `stopLocalServer()` | Host: start or stop the signaling server, room ID and NSD advert |
| `startDiscovery()` / `stopDiscovery()` | Client: NSD discovery of Hosts |
| `connectToHost(ip, port, roomId)` | Client: join a Host |
| `reconnect()` / `disconnect()` | Client: manual retry / leave |
| `startVideoCall()` | Client: ring the Host |
| `acceptCall()` / `rejectCall()` | Host: answer / decline |
| `endCall()` | Cancel, decline or hang up, depending on the state |
| `switchCamera()` · `toggleMicrophone()` · `toggleCamera()` | In-call controls |
| `getState()` | Synchronous snapshot (used once at startup) |

**Events:** all events go on a single `DeviceEventEmitter` channel, `P2PCallEvent`, with a `type` field:
`state` (full snapshot), `error {code, message}`, `peerConnected`, `peerDisconnected`, `incomingCall`, `callEnded {reason}`.

**Video component:** `<RTCVideoView streamType="local|remote" mirror zOrderMediaOverlay />` is a Fabric native component (`specs/RTCVideoViewNativeComponent.ts` → `RTCVideoViewManager.kt`).

---

## Lifecycle handling (Module 4)

| Situation | Behaviour |
|---|---|
| **Client loses signaling** | Reconnects automatically with backoff 1 → 2 → 4 → 8 → 8 … s, at most 8 attempts. NSD discovery runs in parallel, so a Host whose IP changed is found again. Wi-Fi returning or the app coming to the foreground triggers an immediate retry. While a call exists, retries never give up; the media timer decides instead. |
| **Host loses the Client socket** | A ringing call is ended. A connected call **continues**, because media is peer-to-peer, and the Client's reconnect replaces the socket (same `clientId`). |
| **Media path breaks (ICE disconnected/failed)** | UI shows *Reconnecting…*. After 2 s (immediately on `failed` or when a network appears) the Client does an **ICE restart** (`restartIce()` + new offer); the Host asks for one via `ice_restart_request`. It retries every 5 s. If media isn't back within **20 s**, the call ends with "The call dropped and could not reconnect." |
| **Call never connects** | Ringing times out after 30 s. Accepted but no media after 20 s ends the call with a "same network?" hint. |
| **App goes to background** | A **foreground service** (`camera microphone`) with an ongoing-call notification keeps the call alive. **Video pauses** (the camera is released, for privacy and battery) while **audio continues**. The peer sees "switched to another app. Video paused". Returning restores the camera. |
| **App swiped from Recents** | `CallService.onTaskRemoved` hangs up cleanly, and the peer is notified. |
| **Audio interruption** (GSM call, other VoIP app) | Audio focus is requested with `USAGE_VOICE_COMMUNICATION`. On loss the mic is muted, the peer sees "muted" and a local banner appears. On regain the call audio mode and route are restored and the mic is unmuted. Headset plug/unplug re-routes live. |
| **Permission denied** | Camera and mic are requested right before calling or accepting. "Denied" shows an explanation; "Don't ask again" offers **Open Settings**. Native code re-checks permissions and refuses to start media without them. Notification permission (Android 13+) is optional. |
| **Resource release** | `endCallInternal()` is the single exit for every call. It stops capture, detaches sinks, disposes the PeerConnection → tracks → sources → capturer → SurfaceTextureHelper, releases audio mode and focus, and stops the service. A `callSeq` counter makes late WebRTC callbacks from an old call no-ops. |
| **Duplicate listeners** | JS: one `DeviceEventEmitter` subscription for the whole app (a module-level guard in the store). Native: the lifecycle listener, network callback and NSD listeners are registered once and removed in `invalidate()` / `release()`. |
| **JS reload / app destroyed** | `P2PCallModule.invalidate()` → `CallManager.release()` hangs up, closes sockets, unregisters NSD and shuts down the executor. |

### State machines

```mermaid
stateDiagram-v2
  direction LR
  state "Connection (Client)" as conn {
    [*] --> idle
    idle --> connecting: connectToHost
    connecting --> connected: welcome
    connecting --> failed: error / reject
    connected --> reconnecting: socket closed
    reconnecting --> connected: welcome
    reconnecting --> failed: 8 attempts (no call)
  }
```

```mermaid
stateDiagram-v2
  direction LR
  [*] --> idle
  idle --> outgoing: startVideoCall (Client)
  idle --> incoming: call_request (Host)
  outgoing --> connecting: call_accept
  incoming --> connecting: acceptCall
  connecting --> active: ICE connected
  active --> reconnecting: ICE disconnected / failed
  reconnecting --> active: ICE restart OK
  reconnecting --> idle: 20 s grace expired
  outgoing --> idle: rejected / cancelled / 30 s
  incoming --> idle: declined / cancelled
  active --> idle: hangup
```

---

## Project structure

```
specs/
  NativeP2PCall.ts                 TurboModule spec (codegen)
  RTCVideoViewNativeComponent.ts   Fabric video view spec (codegen)
src/
  native/P2PCall.ts                typed wrapper + event types
  store/callStore.ts               zustand store, single subscription
  navigation/                      native-stack navigator
  screens/                         Home, HostLobby, ClientDiscover
  screens/call/                    CallOverlay, Incoming, Outgoing, InCall
  components/                      VideoView, CallControls, Button, StatusBadge
  utils/permissions.ts             camera/mic/notification permissions
android/app/src/main/java/com/p2pvideocall/call/
  P2PCallModule.kt / P2PCallPackage.kt   RN bridge
  CallManager.kt                   state machine (connection + call + lifecycle)
  SignalingServer.kt / SignalingClient.kt / SignalingProtocol.kt
  NsdHelper.kt / NetUtils.kt       discovery, local IPs
  WebRtcEngine.kt                  PeerConnection, capturer, tracks
  EglProvider.kt / ProxyVideoSink.kt / RTCVideoView.kt / RTCVideoViewManager.kt
  AudioController.kt               audio mode, routing, focus
  CallService.kt                   foreground service during calls
```

---

## Dependencies

| Dependency | Version | Why |
|---|---|---|
| react-native | 0.89.0 | New Architecture (TurboModules + Fabric) |
| react | 19.3.0 | |
| typescript | 6.x | |
| @react-navigation/native + native-stack | 7.x | Navigation |
| react-native-screens / safe-area-context | 4.x / 5.x | Navigation deps, insets |
| zustand | 5.x | Tiny state store for native snapshots |
| qrcode-generator | 2.x | Draws the Host lobby QR code |
| `com.journeyapps:zxing-android-embedded` | 4.3.0 | QR scanner on the Join screen (offline) |
| `io.getstream:stream-webrtc-android` | 1.3.10 | Prebuilt Google WebRTC for Android (no STUN/TURN used) |
| `org.java-websocket:Java-WebSocket` | 1.6.0 | WebSocket server (Host) and client (Client) |
| Android NSD (`NsdManager`) | platform | mDNS discovery, no extra library |

No Firebase, no Supabase, no cloud SDKs, and no third-party RN WebRTC wrapper. The WebRTC integration is written in Kotlin.

---

## Known limitations

- **Same network only.** Without STUN/TURN, both phones must be on the same subnet. It won't work across the internet, across routers, or between networks behind different NATs.
- **AP / client isolation.** Some public or guest Wi-Fi networks block device-to-device traffic. Use a phone hotspot instead.
- **NSD can be blocked.** Some routers drop multicast (mDNS). Manual IP + room ID always works.
- **VPNs** on either phone can hide the LAN route; turn them off.
- **Host in background between calls.** The signaling server runs in the app process. Outside a call (no foreground service) an aggressive OEM battery manager may kill it. During a call the foreground service protects it.
- **Signaling is unencrypted** (`ws://`, LAN only). Media itself is always encrypted end-to-end by WebRTC (DTLS-SRTP). The room ID is a join code, not authentication.
- **1:1 only.** One Client per Host room.
- **Video pauses in background** by design (privacy and battery); audio continues.
- **Android only.** No iOS build.

---

## Testing checklist

- [ ] Discovery: Host appears on the Client within a few seconds; manual IP join works
- [ ] Wrong room ID → "Room ID does not match"; a second Client → "already connected"
- [ ] Call → accept / decline / caller cancels / 30 s no answer
- [ ] Mute, camera off, switch camera; the peer sees the indicators
- [ ] Wi-Fi off 5 s mid-call → *Reconnecting…* → recovers; off > 20 s → call ends with a message
- [ ] Home button mid-call → peer sees "Video paused", audio continues, notification shown
- [ ] Incoming GSM call mid-call → mic muted, restored afterwards
- [ ] Swipe the app away mid-call → peer gets "other device disconnected"
- [ ] Deny permissions / "Don't ask again" → explanation / Open Settings
- [ ] Host stops server → Client goes to reconnecting, then failed
