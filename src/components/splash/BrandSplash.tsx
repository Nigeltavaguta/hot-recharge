import { Image } from 'expo-image';
import { LinearGradient } from 'expo-linear-gradient';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useState } from 'react';
import { ActivityIndicator, StyleSheet, View } from 'react-native';
import Animated, {
  Easing,
  FadeIn,
  interpolate,
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withTiming,
} from 'react-native-reanimated';

import { palette, space } from '@/theme/colors';
import { fonts } from '@/theme/fonts';

const logo = require('../../../assets/images/splash-logo.png');

/** Must match the expo-splash-screen `imageWidth` and image in app.json. */
const LOGO_WIDTH = 148;
const LOGO_HEIGHT = 60;

const INTRO_MS = 750;
const EXIT_MS = 320;

interface BrandSplashProps {
  ready: boolean;
  onShown: () => void;
  onDone: () => void;
}

export function BrandSplash({ ready, onShown, onDone }: BrandSplashProps) {
  const reduceMotion = useReducedMotion();
  const intro = useSharedValue(0);
  const exit = useSharedValue(0);
  const [introDone, setIntroDone] = useState(false);

  useEffect(() => {
    const duration = reduceMotion ? 0 : INTRO_MS;
    intro.value = withTiming(1, { duration, easing: Easing.out(Easing.cubic) });
    const timer = setTimeout(() => setIntroDone(true), duration);
    return () => clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (!ready || !introDone) return;
    const duration = reduceMotion ? 0 : EXIT_MS;
    exit.value = withTiming(1, { duration, easing: Easing.in(Easing.quad) });
    const timer = setTimeout(onDone, duration);
    return () => clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ready, introDone]);

  const rootStyle = useAnimatedStyle(() => ({ opacity: 1 - exit.value }));
  const gradientStyle = useAnimatedStyle(() => ({ opacity: intro.value }));
  const glowStyle = useAnimatedStyle(() => ({
    opacity: interpolate(intro.value, [0, 1], [0, 1]),
    transform: [{ scale: interpolate(intro.value, [0, 1], [0.6, 1]) }],
  }));
  const logoStyle = useAnimatedStyle(() => ({
    transform: [
      { translateY: interpolate(intro.value, [0, 1], [0, -space.xl]) },
      { scale: interpolate(intro.value, [0, 1], [1, 1.08]) + exit.value * 0.06 },
    ],
  }));
  const taglineStyle = useAnimatedStyle(() => ({
    opacity: interpolate(intro.value, [0.35, 1], [0, 1], 'clamp'),
    transform: [{ translateY: interpolate(intro.value, [0.35, 1], [10, 0], 'clamp') }],
  }));

  return (
    <Animated.View
      style={[StyleSheet.absoluteFill, styles.root, rootStyle]}
      onLayout={onShown}
      pointerEvents={ready && introDone ? 'none' : 'auto'}
      accessible
      accessibilityLabel="HOT Recharge. Your essentials. One app.">
      <StatusBar style="light" />
      <Animated.View style={[StyleSheet.absoluteFill, gradientStyle]}>
        <LinearGradient
          colors={[palette.orange, palette.red, palette.redDark]}
          locations={[0, 0.45, 1]}
          start={{ x: 0, y: 0 }}
          end={{ x: 1, y: 1 }}
          style={StyleSheet.absoluteFill}
        />
      </Animated.View>

      <View style={styles.center}>
        <Animated.View style={[styles.glow, glowStyle]} />
        <Animated.View style={[styles.glowInner, glowStyle]} />
        <Animated.View style={logoStyle}>
          <Image source={logo} style={styles.logo} contentFit="contain" />
        </Animated.View>
        <Animated.Text style={[styles.tagline, taglineStyle]} maxFontSizeMultiplier={1.4}>
          Your essentials. One app.
        </Animated.Text>
        {introDone && !ready && (
          <Animated.View entering={FadeIn.delay(400).duration(300)} style={styles.loader}>
            <ActivityIndicator color={palette.white} />
          </Animated.View>
        )}
      </View>
    </Animated.View>
  );
}

const GLOW = 260;

const styles = StyleSheet.create({
  root: { backgroundColor: palette.red, zIndex: 10, elevation: 10 },
  center: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  glow: {
    position: 'absolute',
    width: GLOW,
    height: GLOW,
    borderRadius: GLOW / 2,
    backgroundColor: 'rgba(255,255,255,0.07)',
  },
  glowInner: {
    position: 'absolute',
    width: GLOW * 0.68,
    height: GLOW * 0.68,
    borderRadius: (GLOW * 0.68) / 2,
    backgroundColor: 'rgba(255,255,255,0.08)',
  },
  logo: { width: LOGO_WIDTH, height: LOGO_HEIGHT },
  tagline: {
    position: 'absolute',
    top: '50%',
    marginTop: LOGO_HEIGHT / 2 + space.md,
    color: palette.white,
    fontFamily: fonts.semibold,
    fontSize: 16,
    letterSpacing: 0.3,
  },
  loader: { position: 'absolute', bottom: '18%' },
});
