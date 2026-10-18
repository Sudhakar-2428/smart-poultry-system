import { Api } from './api.js';
import { Storage } from './storage.js';
import { CONFIG } from './config.js';

/**
 * MasterDataService
 * Centralized, farm-specific Master-Data & Lifecycle real-time synchronization client.
 */
class MasterDataService {
  constructor() {
    this.cache = new Map();
    this.sseSource = null;
    this.broadcastChannel = null;
    this.lastKnownVersion = 0;
    this.reconnectAttempts = 0;
    this.activeFarmId = null;
    this.initBroadcastChannel();
  }

  cleanFarmId(farmId) {
    if (!farmId) {
      const user = Storage.getUser();
      if (user && (user.farmId || user.farmUniqueId)) {
        return String(user.farmId || user.farmUniqueId).replace(/^FARM-/i, '').trim();
      }
      const active = localStorage.getItem('poultry_active_farm_id') || '1';
      return String(active).replace(/^FARM-/i, '').trim();
    }
    const cleaned = String(farmId).replace(/^FARM-/i, '').trim();
    return cleaned && !isNaN(parseInt(cleaned, 10)) ? cleaned : '1';
  }

  initBroadcastChannel() {
    if (typeof window !== 'undefined' && 'BroadcastChannel' in window) {
      try {
        this.broadcastChannel = new BroadcastChannel('smartpoultry_sync_channel');
        this.broadcastChannel.onmessage = (event) => {
          const { eventType, farmId, payload } = event.data || {};
          console.log('[MasterDataSync] BroadcastChannel received event:', eventType, farmId);
          this.handleIncomingSyncEvent(eventType, farmId, payload, false);
        };
      } catch (err) {
        console.warn('[MasterDataSync] BroadcastChannel not supported/failed:', err);
      }
    }
  }

  /**
   * Initialize real-time SSE stream and window focus sync
   */
  initRealTimeSync(farmId) {
    const targetFarmId = this.cleanFarmId(farmId);
    this.activeFarmId = targetFarmId;

    if (this.sseSource) {
      this.sseSource.close();
      this.sseSource = null;
    }

    const token = Storage.getToken();
    if (!token) {
      console.warn('[MasterDataSync] No authentication token found, deferring SSE subscription');
      return;
    }

    const sseUrl = `${CONFIG.API_BASE_URL}/farms/${targetFarmId}/sync-events?token=${encodeURIComponent(token)}`;

    try {
      this.sseSource = new EventSource(sseUrl);

      this.sseSource.addEventListener('INIT', (e) => {
        try {
          const data = JSON.parse(e.data);
          this.lastKnownVersion = data.version || 1;
          this.reconnectAttempts = 0;
          console.log('[MasterDataSync] SSE Connected. Farm:', targetFarmId, 'Version:', this.lastKnownVersion);
        } catch (err) {}
      });

      this.sseSource.addEventListener('MASTER_DATA_UPDATED', (e) => {
        try {
          const data = JSON.parse(e.data);
          this.handleIncomingSyncEvent('MASTER_DATA_UPDATED', targetFarmId, data.payload, true);
        } catch (err) {
          console.warn('[MasterDataSync] Parse error on MASTER_DATA_UPDATED:', err);
        }
      });

      this.sseSource.addEventListener('LIFECYCLE_RULES_UPDATED', (e) => {
        try {
          const data = JSON.parse(e.data);
          this.handleIncomingSyncEvent('LIFECYCLE_RULES_UPDATED', targetFarmId, data.payload, true);
        } catch (err) {
          console.warn('[MasterDataSync] Parse error on LIFECYCLE_RULES_UPDATED:', err);
        }
      });

      this.sseSource.addEventListener('WORKER_PERMISSIONS_UPDATED', (e) => {
        try {
          const data = JSON.parse(e.data);
          this.handleIncomingSyncEvent('WORKER_PERMISSIONS_UPDATED', targetFarmId, data.payload, true);
        } catch (err) {
          console.warn('[MasterDataSync] Parse error on WORKER_PERMISSIONS_UPDATED:', err);
        }
      });

      this.sseSource.onerror = () => {
        console.warn('[MasterDataSync] SSE connection interrupted. Retrying in background...');
        if (this.sseSource) {
          this.sseSource.close();
          this.sseSource = null;
        }
        const delay = Math.min(1000 * Math.pow(2, this.reconnectAttempts), 15000);
        this.reconnectAttempts++;
        setTimeout(() => {
          if (Storage.getToken()) {
            this.initRealTimeSync(targetFarmId);
          }
        }, delay);
      };
    } catch (err) {
      console.warn('[MasterDataSync] Could not initialize EventSource:', err);
    }

    // Visibility / Focus fallback: Check version when user focuses window/tab
    if (typeof window !== 'undefined' && !this._focusListenerAttached) {
      this._focusListenerAttached = true;
      window.addEventListener('visibilitychange', () => {
        if (document.visibilityState === 'visible' && this.activeFarmId) {
          this.checkVersionAndRefresh(this.activeFarmId);
        }
      });
      window.addEventListener('focus', () => {
        if (this.activeFarmId) {
          this.checkVersionAndRefresh(this.activeFarmId);
        }
      });
    }

    // Preload & sync initial breed dropdowns, payment methods, and feed types
    this.syncBreedCategories(targetFarmId);
    this.syncPaymentMethods(targetFarmId);
    this.syncFeedTypes(targetFarmId);
  }

  async checkVersionAndRefresh(farmId) {
    try {
      const res = await Api.get(`farms/${farmId}/sync-events/version`);
      if (res && res.data && res.data.version) {
        if (this.lastKnownVersion && res.data.version > this.lastKnownVersion) {
          console.log('[MasterDataSync] Detected new server version via poll:', res.data.version);
          this.lastKnownVersion = res.data.version;
          this.cache.clear();
          await this.syncBreedCategories(farmId);
          await this.syncPaymentMethods(farmId);
          await this.syncFeedTypes(farmId);
          window.dispatchEvent(new CustomEvent('smartpoultry:masterdata-updated', { detail: { farmId } }));
          window.dispatchEvent(new CustomEvent('smartpoultry:lifecycle-updated', { detail: { farmId } }));
        }
      }
    } catch (e) {
      // Quiet fallback
    }
  }

  handleIncomingSyncEvent(eventType, farmId, payload, broadcastLocally = true) {
    this.cache.clear(); // invalidate in-memory cache

    if (broadcastLocally && this.broadcastChannel) {
      try {
        this.broadcastChannel.postMessage({ eventType, farmId, payload });
      } catch (e) {}
    }

    if (eventType === 'MASTER_DATA_UPDATED') {
      this.syncBreedCategories(farmId);
      this.syncPaymentMethods(farmId);
      this.syncFeedTypes(farmId);
      window.dispatchEvent(new CustomEvent('smartpoultry:masterdata-updated', {
        detail: { farmId, payload }
      }));
    } else if (eventType === 'LIFECYCLE_RULES_UPDATED') {
      window.dispatchEvent(new CustomEvent('smartpoultry:lifecycle-updated', {
        detail: { farmId, payload }
      }));
    } else if (eventType === 'WORKER_PERMISSIONS_UPDATED') {
      window.dispatchEvent(new CustomEvent('smartpoultry:permissions-updated', {
        detail: { farmId, payload }
      }));
    }
  }

  /**
   * API: List master data items
   */
  async getMasterData(farmId, category = null, activeOnly = false) {
    const targetFarmId = this.cleanFarmId(farmId);
    const cacheKey = `${targetFarmId}_${category || 'ALL'}_${activeOnly}`;

    if (this.cache.has(cacheKey)) {
      return this.cache.get(cacheKey);
    }

    let url = `farms/${targetFarmId}/master-data?activeOnly=${activeOnly}`;
    if (category) {
      url += `&category=${encodeURIComponent(category)}`;
    }

    try {
      const response = await Api.get(url);
      const data = response?.data || [];
      this.cache.set(cacheKey, data);
      return data;
    } catch (err) {
      console.warn('[MasterDataService] getMasterData failed:', err);
      return [];
    }
  }

  /**
   * API: Create master data entry
   */
  async createMasterData(farmId, data) {
    const targetFarmId = this.cleanFarmId(farmId);
    const response = await Api.post(`farms/${targetFarmId}/master-data`, data);
    this.cache.clear();
    this.handleIncomingSyncEvent('MASTER_DATA_UPDATED', targetFarmId, response?.data, true);
    return response?.data;
  }

  /**
   * API: Update master data entry
   */
  async updateMasterData(farmId, id, data) {
    const targetFarmId = this.cleanFarmId(farmId);
    const response = await Api.put(`farms/${targetFarmId}/master-data/${id}`, data);
    this.cache.clear();
    this.handleIncomingSyncEvent('MASTER_DATA_UPDATED', targetFarmId, response?.data, true);
    return response?.data;
  }

  /**
   * API: Toggle status (Active / Inactive soft deactivation)
   */
  async toggleMasterDataStatus(farmId, id) {
    const targetFarmId = this.cleanFarmId(farmId);
    const response = await Api.patch(`farms/${targetFarmId}/master-data/${id}/toggle-status`, {});
    this.cache.clear();
    this.handleIncomingSyncEvent('MASTER_DATA_UPDATED', targetFarmId, response?.data, true);
    return response?.data;
  }

  /**
   * API: Soft delete master data entry
   */
  async deleteMasterData(farmId, id) {
    const targetFarmId = this.cleanFarmId(farmId);
    const response = await Api.delete(`farms/${targetFarmId}/master-data/${id}`);
    this.cache.clear();
    this.handleIncomingSyncEvent('MASTER_DATA_UPDATED', targetFarmId, response?.data, true);
    return response?.data;
  }

  /**
   * API: Fetch configuration audit logs
   */
  async getAuditLogs(farmId) {
    const targetFarmId = this.cleanFarmId(farmId);
    try {
      const response = await Api.get(`farms/${targetFarmId}/configuration-audit-logs`);
      return response?.data || [];
    } catch (err) {
      console.warn('[MasterDataService] getAuditLogs error:', err);
      return [];
    }
  }

  /**
   * API: Fetch manager permissions
   */
  async getWorkerPermissions(farmId, workerId) {
    const targetFarmId = this.cleanFarmId(farmId);
    const response = await Api.get(`farms/${targetFarmId}/workers/${workerId}/permissions`);
    return response?.data;
  }

  /**
   * API: Update manager permissions (Primary Owner only)
   */
  async updateWorkerPermissions(farmId, workerId, permissions) {
    const targetFarmId = this.cleanFarmId(farmId);
    const response = await Api.put(`farms/${targetFarmId}/workers/${workerId}/permissions`, permissions);
    this.handleIncomingSyncEvent('WORKER_PERMISSIONS_UPDATED', targetFarmId, response?.data, true);
    return response?.data;
  }

  /**
   * API: Fetch current user's configuration permissions for this farm
   */
  async getMyPermissions(farmId) {
    const targetFarmId = this.cleanFarmId(farmId);
    try {
      const response = await Api.get(`farms/${targetFarmId}/master-data/permissions/me`);
      return response?.data || { isPrimaryOwner: false, canManageMasterData: false, canManageLifecycleSettings: false, farmRole: 'NONE' };
    } catch (e) {
      return { isPrimaryOwner: false, canManageMasterData: false, canManageLifecycleSettings: false, farmRole: 'NONE' };
    }
  }

  /**
   * Synchronize window.BREED_CATEGORIES with the backend database
   */
  async syncBreedCategories(farmId) {
    const targetFarmId = this.cleanFarmId(farmId);
    try {
      const breeds = await this.getMasterData(targetFarmId, 'BREED', true);
      if (!breeds || !breeds.length) return;

      if (!window.BREED_CATEGORIES) {
        window.BREED_CATEGORIES = {};
      }

      // Group active breeds by parent category
      const grouped = {
        'Country Chicken': [],
        'Broiler': [],
        'Other': []
      };

      breeds.forEach(b => {
        const parent = b.parentCategory || 'Other';
        if (!grouped[parent]) {
          grouped[parent] = [];
        }
        grouped[parent].push({
          value: b.name,
          text: b.name,
          code: b.code,
          description: b.description
        });
      });

      // Populate into window.BREED_CATEGORIES
      Object.keys(grouped).forEach(k => {
        if (grouped[k].length > 0) {
          window.BREED_CATEGORIES[k] = grouped[k];
        }
      });

      // Maintain uppercase aliases
      window.BREED_CATEGORIES["COUNTRY_CHICKEN"] = window.BREED_CATEGORIES["Country Chicken"];
      window.BREED_CATEGORIES["BROILER"] = window.BREED_CATEGORIES["Broiler"];
      window.BREED_CATEGORIES["OTHER"] = window.BREED_CATEGORIES["Other"];

      // Refresh any active breed dropdowns in the DOM
      this.refreshActiveBreedDropdowns();
    } catch (err) {
      console.warn('[MasterDataService] syncBreedCategories error:', err);
    }
  }

  refreshActiveBreedDropdowns() {
    if (typeof document === 'undefined') return;

    // Refresh breed selects if category is selected
    const categorySelects = document.querySelectorAll('#chickenCategory, #category, select[name="category"]');
    categorySelects.forEach(catSel => {
      const form = catSel.closest('form') || catSel.closest('.modal') || document;
      const breedSel = form.querySelector('#chickenBreed, #breed, select[name="breed"]');
      if (breedSel && catSel.value) {
        const currentVal = breedSel.value;
        const options = (window.BREED_CATEGORIES && window.BREED_CATEGORIES[catSel.value]) || [];
        if (options.length > 0) {
          breedSel.innerHTML = `<option value="">Select Breed</option>` +
            options.map(opt => `<option value="${opt.value}" ${opt.value === currentVal ? 'selected' : ''}>${opt.text}</option>`).join('');
        }
      }
    });

    // Specifically handle flock.js form controls (#fm-category and #fm-breed)
    const fmCat = document.getElementById("fm-category") || document.getElementById("fm-cat");
    const fmBreed = document.getElementById("fm-breed");
    if (fmCat && fmBreed && fmCat.value && window.BREED_CATEGORIES && window.BREED_CATEGORIES[fmCat.value]) {
      const currentVal = fmBreed.value;
      const opts = window.BREED_CATEGORIES[fmCat.value];
      fmBreed.innerHTML = '<option value="" disabled hidden>Select Breed</option>';
      opts.forEach(b => {
        const valStr = typeof b === "object" ? b.value : b;
        const textStr = typeof b === "object" ? b.text : b;
        const opt = document.createElement("option");
        opt.value = valStr;
        opt.textContent = textStr;
        if (valStr === currentVal) opt.selected = true;
        fmBreed.appendChild(opt);
      });
      if (fmBreed.refreshCustomSelect) {
        fmBreed.refreshCustomSelect();
      } else if (window.makePremiumSelect) {
        window.makePremiumSelect("fm-breed");
      }
    }
  }

  /**
   * Synchronize active payment methods into Sales and Finance select dropdowns
   */
  async syncPaymentMethods(farmId) {
    const targetFarmId = this.cleanFarmId(farmId);
    try {
      const methods = await this.getMasterData(targetFarmId, 'PAYMENT_METHOD', true);
      if (!methods || !methods.length) return;

      const targetSelectIds = [
        'inp-chicken-pay-method',
        'inp-chick-pay-method',
        'inp-egg-pay-method',
        'inp-damaged-egg-pay-method',
        'inp-mixed-pay-method',
        'inc-payment',
        'exp-payment'
      ];

      targetSelectIds.forEach(id => {
        const sel = document.getElementById(id);
        if (sel) {
          const currentVal = sel.value;
          sel.innerHTML = methods.map(m =>
            `<option value="${m.name.toUpperCase()}" ${m.name.toUpperCase() === currentVal.toUpperCase() ? 'selected' : ''}>${m.name}</option>`
          ).join('');
        }
      });
    } catch (err) {
      console.warn('[MasterDataService] syncPaymentMethods error:', err);
    }
  }

  /**
   * Synchronize active feed types into Feed Management dropdowns
   */
  async syncFeedTypes(farmId) {
    const targetFarmId = this.cleanFarmId(farmId);
    try {
      const feeds = await this.getMasterData(targetFarmId, 'FEED_TYPE', true);
      if (!feeds || !feeds.length) return;

      const feedSelectIds = ['add-category', 'filter-category'];
      feedSelectIds.forEach(id => {
        const sel = document.getElementById(id);
        if (sel) {
          const currentVal = sel.value;
          const isFilter = (id === 'filter-category');
          let html = isFilter ? '<option value="all">All Category</option>' : '';
          html += feeds.map(f =>
            `<option value="${f.name}" ${f.name === currentVal ? 'selected' : ''}>${f.name}</option>`
          ).join('');
          sel.innerHTML = html;
        }
      });
    } catch (err) {
      console.warn('[MasterDataService] syncFeedTypes error:', err);
    }
  }
}

export const masterDataService = new MasterDataService();
if (typeof window !== 'undefined') {
  window.MasterDataService = masterDataService;
}
