import type { ViewProps } from "react-native";
import { codegenNativeComponent } from "react-native";

export interface NativeProps extends ViewProps {
  streamType?: string; // 'local' | 'remote'
  mirror?: boolean;
  zOrderMediaOverlay?: boolean;
}

export default codegenNativeComponent<NativeProps>("RTCVideoView");
