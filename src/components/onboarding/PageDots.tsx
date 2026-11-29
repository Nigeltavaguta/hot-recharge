import { StyleSheet, View } from 'react-native';
import Animated, { interpolate, interpolateColor, useAnimatedStyle, type SharedValue } from 'react-native-reanimated';

import { useTheme } from '@/theme/useTheme';

interface PageDotsProps {
  count: number;
  scrollX: SharedValue<number>;
  pageWidth: number;
  onPhoto?: boolean;
}

export function PageDots({ count, scrollX, pageWidth, onPhoto }: PageDotsProps) {
  return (
    <View style={styles.row}>
      {Array.from({ length: count }, (_, i) => (
        <Dot key={i} index={i} scrollX={scrollX} pageWidth={pageWidth} onPhoto={onPhoto} />
      ))}
    </View>
  );
}

function Dot({ index, scrollX, pageWidth, onPhoto }: { index: number; scrollX: SharedValue<number>; pageWidth: number; onPhoto?: boolean }) {
  const theme = useTheme();
  const active = onPhoto ? '#FFFFFF' : theme.primary;
  const idle = onPhoto ? 'rgba(255,255,255,0.35)' : theme.border;
  const style = useAnimatedStyle(() => {
    const position = scrollX.value / pageWidth;
    const range = [index - 1, index, index + 1];
    return {
      width: interpolate(position, range, [8, 28, 8], 'clamp'),
      backgroundColor: interpolateColor(position, range, [idle, active, idle]),
    };
  });
  return <Animated.View style={[styles.dot, style]} />;
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  dot: { height: 8, borderRadius: 4 },
});
