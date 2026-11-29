import { Image } from 'expo-image';
import { StatusBar } from 'expo-status-bar';
import { useRef } from 'react';
import { FlatList, Pressable, StyleSheet, View, useWindowDimensions } from 'react-native';
import Animated, {
  interpolate,
  useAnimatedScrollHandler,
  useAnimatedStyle,
  useDerivedValue,
  useSharedValue,
  type SharedValue,
} from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { OnboardingBackdrop } from '@/components/onboarding/OnboardingBackdrop';
import { PageDots } from '@/components/onboarding/PageDots';
import { palette, radius, space } from '@/theme/colors';
import { fonts } from '@/theme/fonts';
import { useOnboardingViewModel, type OnboardingPage } from '@/viewmodels/useOnboardingViewModel';

const logo = require('../../assets/images/splash-logo.png');

const BUTTON = 52;
const DOTS = 8;
const FOOTER_GAP = space.xl;
const FOOTER = DOTS + FOOTER_GAP + BUTTON;

export default function OnboardingScreen() {
  const vm = useOnboardingViewModel();
  const insets = useSafeAreaInsets();
  const { width, height } = useWindowDimensions();
  const listRef = useRef<FlatList<OnboardingPage>>(null);
  const scrollX = useSharedValue(0);

  const onScroll = useAnimatedScrollHandler((e) => {
    scrollX.value = e.contentOffset.x;
  });

  const last = vm.pages.length - 1;
  const skipStyle = useAnimatedStyle(() => ({
    opacity: interpolate(scrollX.value, [(last - 1) * width, last * width], [1, 0], 'clamp'),
  }));

  const footerBottom = insets.bottom + space.xxl;
  const copyBottom = footerBottom + FOOTER + space.xxl + space.md;

  function next() {
    if (vm.isLast) {
      vm.finish();
      return;
    }
    // Programmatic scrolls don't always fire onMomentumScrollEnd.
    vm.setIndex(vm.nextIndex);
    listRef.current?.scrollToOffset({ offset: vm.nextIndex * width, animated: true });
  }

  return (
    <View style={styles.root}>
      <StatusBar style="light" />

      <Animated.FlatList
        ref={listRef}
        data={vm.pages}
        keyExtractor={(page) => page.kind}
        horizontal
        pagingEnabled
        bounces={false}
        overScrollMode="never"
        showsHorizontalScrollIndicator={false}
        onScroll={onScroll}
        scrollEventThrottle={16}
        onMomentumScrollEnd={(e) => vm.setIndex(Math.round(e.nativeEvent.contentOffset.x / width))}
        getItemLayout={(_, index) => ({ length: width, offset: width * index, index })}
        renderItem={({ item, index }) => (
          <Page page={item} index={index} width={width} height={height} copyBottom={copyBottom} scrollX={scrollX} />
        )}
        style={styles.fill}
      />

      <View style={[styles.topBar, { paddingTop: insets.top + space.sm }]} pointerEvents="box-none">
        <Image source={logo} style={styles.logo} contentFit="contain" accessibilityLabel="HOT Recharge" />
        <Animated.View style={skipStyle} pointerEvents={vm.isLast ? 'none' : 'auto'}>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Skip introduction"
            accessibilityElementsHidden={vm.isLast}
            importantForAccessibility={vm.isLast ? 'no-hide-descendants' : 'auto'}
            hitSlop={12}
            onPress={vm.finish}
            style={({ pressed }) => [styles.skip, pressed && styles.skipPressed]}>
            <AppText variant="label" style={styles.white}>
              Skip
            </AppText>
          </Pressable>
        </Animated.View>
      </View>

      <View style={[styles.footer, { bottom: footerBottom }]} pointerEvents="box-none">
        <View accessible accessibilityRole="progressbar" accessibilityLabel={`Page ${vm.index + 1} of ${vm.pages.length}`}>
          <PageDots count={vm.pages.length} scrollX={scrollX} pageWidth={width} onPhoto />
        </View>
        <Button label={vm.isLast ? 'Get Started' : 'Next'} onPress={next} style={styles.button} />
      </View>
    </View>
  );
}

interface PageProps {
  page: OnboardingPage;
  index: number;
  width: number;
  /** Horizontal list items don't stretch vertically. */
  height: number;
  copyBottom: number;
  scrollX: SharedValue<number>;
}

function Page({ page, index, width, height, copyBottom, scrollX }: PageProps) {
  const offset = useDerivedValue(() => scrollX.value - index * width);
  const narrow = width < 380;

  const copyStyle = useAnimatedStyle(() => ({
    opacity: interpolate(Math.abs(offset.value), [0, width * 0.55], [1, 0], 'clamp'),
    transform: [{ translateX: offset.value * 0.2 }],
  }));

  return (
    <View style={{ width, height }}>
      <OnboardingBackdrop kind={page.kind} width={width} height={height} offset={offset} />
      <Animated.View style={[styles.copy, { bottom: copyBottom }, copyStyle]}>
        <AppText maxFontSizeMultiplier={1.2} style={styles.eyebrow}>
          {page.eyebrow}
        </AppText>
        <AppText
          accessibilityRole="header"
          maxFontSizeMultiplier={1.2}
          style={[styles.title, narrow && styles.titleNarrow]}>
          {page.title}
        </AppText>
        <AppText maxFontSizeMultiplier={1.3} style={[styles.body, narrow && styles.bodyNarrow]}>
          {page.body}
        </AppText>
      </Animated.View>
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, backgroundColor: '#120303' },
  fill: { flex: 1 },
  white: { color: palette.white },
  topBar: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: space.xl,
  },
  logo: { width: 96, height: 39 },
  skip: {
    paddingHorizontal: space.lg,
    paddingVertical: space.sm,
    borderRadius: radius.pill,
    backgroundColor: 'rgba(255,255,255,0.16)',
    borderWidth: StyleSheet.hairlineWidth,
    borderColor: 'rgba(255,255,255,0.35)',
  },
  skipPressed: { backgroundColor: 'rgba(255,255,255,0.28)' },

  copy: { position: 'absolute', left: space.xxl, right: space.xxl, alignItems: 'center' },
  eyebrow: {
    color: palette.flame,
    fontFamily: fonts.bold,
    fontSize: 13,
    lineHeight: 18,
    letterSpacing: 1.8,
    textTransform: 'uppercase',
    textAlign: 'center',
    marginBottom: space.lg,
  },
  title: {
    color: palette.white,
    fontFamily: fonts.extrabold,
    fontSize: 40,
    lineHeight: 46,
    letterSpacing: -1,
    textAlign: 'center',
    maxWidth: 380,
  },
  titleNarrow: { fontSize: 34, lineHeight: 40, letterSpacing: -0.8 },
  body: {
    color: 'rgba(255,255,255,0.74)',
    fontFamily: fonts.medium,
    fontSize: 18,
    lineHeight: 27,
    textAlign: 'center',
    maxWidth: 360,
    marginTop: space.lg,
  },
  bodyNarrow: { fontSize: 16, lineHeight: 24 },

  footer: { position: 'absolute', left: space.xxl, right: space.xxl, alignItems: 'center', gap: FOOTER_GAP },
  button: { alignSelf: 'stretch', maxWidth: 360, width: '100%' },
});
