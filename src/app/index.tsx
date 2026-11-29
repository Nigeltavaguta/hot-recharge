import { Redirect } from 'expo-router';

import { useStore } from '@/state/createStore';
import { onboardingStore } from '@/state/onboardingStore';
import { sessionStore } from '@/state/sessionStore';

/** The app's entry route: sends the user to home, sign-in or onboarding. */
export default function Index() {
  const signedIn = useStore(sessionStore, (s) => s.user !== null);
  const seenIntro = useStore(onboardingStore, (s) => s.seen);
  return <Redirect href={signedIn ? '/home' : seenIntro ? '/login' : '/onboarding'} />;
}
