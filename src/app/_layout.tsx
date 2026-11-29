import { useFonts } from '@expo-google-fonts/manrope';
import { DarkTheme, DefaultTheme, Stack, ThemeProvider } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useState } from 'react';

import { BrandSplash } from '@/components/splash/BrandSplash';
import { api, errorMessage } from '@/services';
import { useStore } from '@/state/createStore';
import { loadOnboarding } from '@/state/onboardingStore';
import { sessionStore, signIn } from '@/state/sessionStore';
import { fontAssets } from '@/theme/fonts';
import { useTheme } from '@/theme/useTheme';

SplashScreen.preventAutoHideAsync();

export default function RootLayout() {
  const [ready, setReady] = useState(false);
  const [splashGone, setSplashGone] = useState(false);
  // On a font load error, fall back to system fonts rather than blocking the app.
  const [fontsLoaded, fontError] = useFonts(fontAssets);
  const fontsDone = fontsLoaded || fontError !== null;
  useEffect(() => {
    let active = true;
    const restore = api.restoreSession().then(user => { if (active && user) signIn(user); })
      .catch(error => { if (active) sessionStore.set({ restoreError: errorMessage(error) }); });
    Promise.all([restore, loadOnboarding()]).finally(() => { if (active) setReady(true); });
    return () => { active = false; };
  }, []);
  const theme = useTheme();
  const signedIn = useStore(sessionStore, (s) => s.user !== null);

  const base = theme.dark ? DarkTheme : DefaultTheme;
  const navigationTheme = {
    ...base,
    colors: {
      ...base.colors,
      primary: theme.primary,
      background: theme.bg,
      card: theme.surface,
      text: theme.text,
      border: theme.border,
    },
  };

  if (!fontsDone) return null;
  return (
    <ThemeProvider value={navigationTheme}>
      <StatusBar style="auto" />
      {ready && <Stack screenOptions={{ headerShown: false }}>
        {/* Always available: decides where to send the user. Guarded screens fall back here. */}
        <Stack.Screen name="index" />
        {/* Signed-out users can only reach (auth); signed-in users only (app). */}
        <Stack.Protected guard={!signedIn}>
          <Stack.Screen name="onboarding" options={{ animation: 'fade' }} />
          <Stack.Screen name="(auth)" options={{ animation: 'fade' }} />
        </Stack.Protected>
        <Stack.Protected guard={signedIn}>
          <Stack.Screen name="(app)" />
        </Stack.Protected>
      </Stack>}
      {!splashGone && (
        <BrandSplash ready={ready} onShown={() => SplashScreen.hide()} onDone={() => setSplashGone(true)} />
      )}
    </ThemeProvider>
  );
}
