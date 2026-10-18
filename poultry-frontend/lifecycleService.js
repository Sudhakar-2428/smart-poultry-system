import { Api } from './api.js';
import { AuthService } from './authService.js';

export const DEFAULT_LIFECYCLE_RULES = Object.freeze({
  eggIncubationDays: 21,
  hatchingAutoCompletionDays: 25,
  chickSeparationDays: 35,
  genderIdentificationDays: 35,
  pairingToEggLayingDays: 3,
  naturalHatchingEggThreshold: 8,
  brooderDays: 10,
  chickGrowthDays: 120,
  adultTransitionDays: 120,
  minimumPairingAgeDays: 180,
  feedStarterGrams: 15,
  feedGrowerGrams: 65,
  feedLayerGrams: 120,
  feedBreederGrams: 140,
  feedRoosterGrams: 130,
  canEdit: false
});

let cachedRules = null;
let fetchPromise = null;

const CACHE_KEY = 'poultry_lifecycle_rules_cache';

export const LifecycleService = {
  DEFAULT_RULES: DEFAULT_LIFECYCLE_RULES,

  /**
   * Return currently cached rules or defaults synchronously.
   */
  getRules() {
    if (cachedRules) {
      return { ...cachedRules };
    }
    try {
      const stored = sessionStorage.getItem(CACHE_KEY);
      if (stored) {
        cachedRules = JSON.parse(stored);
        return { ...cachedRules };
      }
    } catch (e) {}
    return { ...DEFAULT_LIFECYCLE_RULES };
  },

  getEggIncubationDays() {
    return this.getRules().eggIncubationDays ?? 21;
  },

  getHatchingAutoCompletionDays() {
    return this.getRules().hatchingAutoCompletionDays ?? 25;
  },

  getChickSeparationDays() {
    return this.getRules().chickSeparationDays ?? 35;
  },

  getGenderIdentificationDays() {
    return this.getRules().genderIdentificationDays ?? 35;
  },

  getPairingToEggLayingDays() {
    return this.getRules().pairingToEggLayingDays ?? 3;
  },

  getNaturalHatchingEggThreshold() {
    return this.getRules().naturalHatchingEggThreshold ?? 8;
  },

  getBrooderDays() {
    return this.getRules().brooderDays ?? 10;
  },

  getChickGrowthDays() {
    return this.getRules().chickGrowthDays ?? 120;
  },

  getAdultTransitionDays() {
    return this.getRules().adultTransitionDays ?? 120;
  },

  getMinimumPairingAgeDays() {
    return this.getRules().minimumPairingAgeDays ?? 180;
  },

  getFeedStarterGrams() {
    return this.getRules().feedStarterGrams ?? 15;
  },

  getFeedGrowerGrams() {
    return this.getRules().feedGrowerGrams ?? 65;
  },

  getFeedLayerGrams() {
    return this.getRules().feedLayerGrams ?? 120;
  },

  getFeedBreederGrams() {
    return this.getRules().feedBreederGrams ?? 140;
  },

  getFeedRoosterGrams() {
    return this.getRules().feedRoosterGrams ?? 130;
  },

  canEdit() {
    const user = AuthService.getCurrentUser();
    const role = user?.currentFarmRole || user?.role;
    return role === 'PRIMARY_OWNER' || role === 'SUPER_ADMIN';
  },

  /**
   * Fetch authoritative farm lifecycle rules from backend API.
   */
  async fetchRules(force = false) {
    if (cachedRules && !force) {
      return { ...cachedRules };
    }
    if (fetchPromise && !force) {
      return fetchPromise;
    }

    fetchPromise = (async () => {
      try {
        const res = await Api.get('farm/lifecycle-rules', { suppressToast: true });
        if (res?.success && res.data) {
          cachedRules = { ...DEFAULT_LIFECYCLE_RULES, ...res.data };
          try {
            sessionStorage.setItem(CACHE_KEY, JSON.stringify(cachedRules));
          } catch (e) {}
          return { ...cachedRules };
        }
      } catch (err) {
        console.warn('Could not fetch farm lifecycle rules, using fallback defaults:', err);
      } finally {
        fetchPromise = null;
      }

      if (!cachedRules) {
        cachedRules = { ...DEFAULT_LIFECYCLE_RULES };
      }
      return { ...cachedRules };
    })();

    return fetchPromise;
  },

  /**
   * Authoritative save by PRIMARY_OWNER with DB persistence.
   */
  async updateRules(payload) {
    const res = await Api.put('farm/lifecycle-rules', payload);
    if (res?.success && res.data) {
      cachedRules = { ...DEFAULT_LIFECYCLE_RULES, ...res.data };
      try {
        sessionStorage.setItem(CACHE_KEY, JSON.stringify(cachedRules));
      } catch (e) {}

      // Emit global custom event for instant live-sync across open components
      window.dispatchEvent(new CustomEvent('farm-lifecycle-rules-updated', {
        detail: { ...cachedRules }
      }));

      return cachedRules;
    }
    throw new Error(res?.message || 'Failed to update farm lifecycle rules.');
  },

  /**
   * Clear cache and reload
   */
  invalidateCache() {
    cachedRules = null;
    fetchPromise = null;
    try {
      sessionStorage.removeItem(CACHE_KEY);
    } catch (e) {}
  }
};

// Expose globally for convenience
if (typeof window !== 'undefined') {
  window.LifecycleService = LifecycleService;
}
