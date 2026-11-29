import { deviceStorage } from '@/services/deviceStorage';

import { createStore } from './createStore';

const SEEN_KEY = 'onboarding.seen';

interface OnboardingState {
  seen: boolean;
}

export const onboardingStore = createStore<OnboardingState>({ seen: false });

export async function loadOnboarding(): Promise<void> {
  try {
    onboardingStore.set({ seen: (await deviceStorage.get(SEEN_KEY)) === '1' });
  } catch {
    onboardingStore.set({ seen: false });
  }
}

export function completeOnboarding(): void {
  onboardingStore.set({ seen: true });
  deviceStorage.set(SEEN_KEY, '1').catch(() => {});
}
