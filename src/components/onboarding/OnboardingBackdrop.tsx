import { Image } from 'expo-image';
import { LinearGradient } from 'expo-linear-gradient';
import { StyleSheet, View } from 'react-native';
import Animated, { useAnimatedStyle, type SharedValue } from 'react-native-reanimated';

import { palette } from '@/theme/colors';
import type { OnboardingKind } from '@/viewmodels/useOnboardingViewModel';

/** Licences: THIRD_PARTY_NOTICES.md. `null` falls back to the brand gradient. */
const PHOTOS: Record<OnboardingKind, number | null> = {
  essentials: require('../../../assets/images/onboarding-1.jpg'),
  activity: require('../../../assets/images/onboarding-2.jpg'),
  secure: require('../../../assets/images/onboarding-3.jpg'),
};

/** Extra width each side for parallax. */
const BLEED = 0.08;
const PHOTO_SHARE = 0.55;

interface OnboardingBackdropProps {
  kind: OnboardingKind;
  width: number;
  height: number;
  offset: SharedValue<number>;
}

export function OnboardingBackdrop({ kind, width, height, offset }: OnboardingBackdropProps) {
  const photo = PHOTOS[kind];
  const parallax = useAnimatedStyle(() => ({ transform: [{ translateX: offset.value * BLEED }] }));
  const photoHeight = Math.round(height * PHOTO_SHARE);

  return (
    <View style={styles.root} pointerEvents="none">
      {photo !== null ? (
        <Animated.View style={[styles.layer, { width: width * (1 + BLEED * 2), left: -width * BLEED, height: photoHeight }, parallax]}>
          <Image source={photo} style={StyleSheet.absoluteFill} contentFit="cover" contentPosition="top" accessible={false} />
          <View style={[StyleSheet.absoluteFill, styles.wash]} />
        </Animated.View>
      ) : (
        <Animated.View style={[styles.layer, styles.full, { width: width * (1 + BLEED * 2), left: -width * BLEED }, parallax]}>
          <Fallback />
        </Animated.View>
      )}
      <LinearGradient
        colors={['rgba(10,2,2,0.45)', 'rgba(10,2,2,0)']}
        locations={[0, 1]}
        style={[styles.edge, styles.top]}
      />
      <LinearGradient
        colors={['rgba(18,3,3,0)', 'rgba(18,3,3,0.55)', BASE, BASE]}
        locations={[0, 0.2, 0.38, 1]}
        style={[styles.edge, { top: Math.round(height * 0.22), bottom: 0 }]}
      />
    </View>
  );
}

function Fallback() {
  return (
    <View style={StyleSheet.absoluteFill}>
      <LinearGradient
        colors={[palette.orange, palette.red, palette.redDark]}
        locations={[0, 0.5, 1]}
        start={{ x: 0, y: 0 }}
        end={{ x: 1, y: 1 }}
        style={StyleSheet.absoluteFill}
      />
      <View style={[styles.orb, { width: 420, height: 420, top: -140, right: -120, opacity: 0.1 }]} />
      <View style={[styles.orb, { width: 260, height: 260, top: '38%', left: -90, opacity: 0.07 }]} />
    </View>
  );
}

const BASE = '#120303';

const styles = StyleSheet.create({
  root: { position: 'absolute', top: 0, left: 0, right: 0, bottom: 0, overflow: 'hidden', backgroundColor: BASE },
  layer: { position: 'absolute', top: 0 },
  full: { bottom: 0 },
  wash: { backgroundColor: 'rgba(226,35,26,0.12)' },
  edge: { position: 'absolute', left: 0, right: 0 },
  top: { top: 0, height: '22%' },
  orb: { position: 'absolute', borderRadius: 999, backgroundColor: palette.white },
});
