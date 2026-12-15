import React from 'react';
import type {StyleProp, ViewStyle} from 'react-native';
import RTCVideoView from '../../specs/RTCVideoViewNativeComponent';

interface Props {
  streamType: 'local' | 'remote';
  mirror?: boolean;
  zOrderMediaOverlay?: boolean;
  style?: StyleProp<ViewStyle>;
}

export function VideoView({streamType, mirror = false, zOrderMediaOverlay = false, style}: Props) {
  return (
    <RTCVideoView
      streamType={streamType}
      mirror={mirror}
      zOrderMediaOverlay={zOrderMediaOverlay}
      style={style}
    />
  );
}