import { router } from 'expo-router';
import { useState } from 'react';

import { completeOnboarding } from '@/state/onboardingStore';

export type OnboardingKind = 'essentials' | 'activity' | 'secure';

export interface OnboardingPage {
  kind: OnboardingKind;
  eyebrow: string;
  title: string;
  body: string;
}

export const ONBOARDING_PAGES: readonly OnboardingPage[] = [
  {
    kind: 'essentials',
    eyebrow: 'Airtime · Data · ZESA · Payments',
    title: 'Your everyday essentials, one app.',
    body: 'Buy airtime, data bundles, ZESA tokens and make payments with ease.',
  },
  {
    kind: 'activity',
    eyebrow: 'Your activity',
    title: 'Every transaction. Always within reach.',
    body: 'Track your transactions, monitor your stock account balances and access your purchased tokens and PINs.',
  },
  {
    kind: 'secure',
    eyebrow: 'Safe and simple',
    title: 'Recharge with confidence.',
    body: 'Enjoy a straightforward experience with secure account access and convenient transaction tracking.',
  },
];

export function useOnboardingViewModel() {
  const [index, setIndex] = useState(0);
  const last = ONBOARDING_PAGES.length - 1;

  function finish() {
    completeOnboarding();
    router.replace('/login');
  }

  return {
    pages: ONBOARDING_PAGES,
    index,
    setIndex: (i: number) => setIndex(Math.max(0, Math.min(last, i))),
    isLast: index === last,
    nextIndex: Math.min(last, index + 1),
    finish,
  };
}
