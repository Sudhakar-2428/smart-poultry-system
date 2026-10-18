import { Api } from './api.js';
import { Storage } from './storage.js';

/**
 * WorkerService
 * Handles frontend worker management logic.
 * Standardized to canonical relative endpoints matching backend controller.
 */
export const WorkerService = {
  /**
   * Helper to extract clean numeric farm ID
   */
  cleanFarmId(farmId) {
    if (!farmId) return '1';
    const cleaned = String(farmId).replace(/^FARM-/i, '').trim();
    return cleaned && !isNaN(parseInt(cleaned, 10)) ? cleaned : '1';
  },

  /**
   * Helper to extract clean numeric worker ID without repeated WRK- prefixes
   */
  cleanWorkerId(workerId) {
    if (!workerId) return '';
    return String(workerId).replace(/^(WRK-)+/i, '').trim();
  },

  /**
   * Retrieve current active Farm ID automatically.
   * Owner never needs to manually enter Farm ID.
   */
  async getFarmId() {
    const user = Storage.getUser();
    if (user && (user.farmUniqueId || user.farmId)) {
      return user.farmUniqueId || user.farmId;
    }

    try {
      const rawFarm = localStorage.getItem('poultry_active_farm');
      if (rawFarm) {
        const farmObj = JSON.parse(rawFarm);
        if (farmObj && (farmObj.farmUniqueId || farmObj.id)) {
          return farmObj.farmUniqueId || farmObj.id;
        }
      }
    } catch (e) {}

    try {
      const res = await Api.get('farms/my-farm');
      const farm = Array.isArray(res?.data) ? res.data[0] : res?.data;
      if (farm && (farm.farmUniqueId || farm.id)) {
        return farm.farmUniqueId || farm.id;
      }
    } catch (e) {
      console.warn('[WorkerService] Unable to fetch farm details from API, using fallback ID');
    }

    // Fallback generated or cached Farm ID
    const cachedFarmId = localStorage.getItem('poultry_active_farm_id');
    if (cachedFarmId && !cachedFarmId.startsWith('FARM-') && !isNaN(parseInt(cachedFarmId, 10)) && cachedFarmId !== '3') {
      return cachedFarmId;
    }

    localStorage.setItem('poultry_active_farm_id', '1');
    return '1';
  },

  /**
   * Fetch workers list for given farm.
   * Canonical endpoint: GET /api/v1/farms/{farmId}/workers
   */
  async getWorkers(farmId) {
    const targetFarmId = this.cleanFarmId(farmId || await this.getFarmId());

    try {
      const response = await Api.get(`farms/${targetFarmId}/workers`);
      if (response && Array.isArray(response.data)) {
        return response.data;
      }
    } catch (e) {
      console.info('[WorkerService] Backend worker endpoint offline, falling back to local storage state');
    }

    // Fallback: LocalStorage state
    const stored = localStorage.getItem(`poultry_workers_${targetFarmId}`);
    if (stored) {
      try {
        return JSON.parse(stored);
      } catch (e) {
        console.error('[WorkerService] Failed to parse local workers', e);
      }
    }

    return [];
  },

  /**
   * Add a new worker.
   * Canonical endpoint: POST /api/v1/farms/{farmId}/workers
   */
  async addWorker(farmId, workerData) {
    const targetFarmId = this.cleanFarmId(farmId || await this.getFarmId());

    const newWorker = {
      id: `WRK-${Date.now().toString().slice(-5)}`,
      farmId: targetFarmId,
      name: workerData.name,
      email: workerData.email,
      phone: workerData.phone,
      role: workerData.role,
      status: workerData.status || 'PENDING',
      createdAt: new Date().toISOString()
    };

    try {
      const response = await Api.post(`farms/${targetFarmId}/workers`, newWorker);
      if (response && response.success && response.data) {
        return response.data;
      }
    } catch (e) {
      console.info('[WorkerService] Backend add worker API offline, saving to local state');
    }

    // Fallback local save
    const workers = await this.getWorkers(targetFarmId);
    workers.unshift(newWorker);
    localStorage.setItem(`poultry_workers_${targetFarmId}`, JSON.stringify(workers));
    return newWorker;
  },

  /**
   * Update existing worker details.
   * Canonical endpoint: PUT /api/v1/farms/{farmId}/workers/{workerId}
   */
  async updateWorker(farmId, workerId, workerData) {
    const targetFarmId = this.cleanFarmId(farmId || await this.getFarmId());
    const targetWorkerId = this.cleanWorkerId(workerId);

    const roleMapping = {
      'Farm Manager': 'FARM_MANAGER',
      'Farm Operations Manager': 'FARM_OPERATIONS_MANAGER',
      'FARM_OPERATIONS_MANAGER': 'FARM_OPERATIONS_MANAGER',
      'Supervisor': 'SUPERVISOR',
      'Worker': 'WORKER',
      'Egg Collector': 'WORKER',
      'Feed Manager': 'WORKER',
      'Health Supervisor': 'WORKER',
      'Finance Manager': 'ACCOUNTANT',
      'Hatchery Operator': 'WORKER'
    };

    const targetRole = workerData.role ? (roleMapping[workerData.role] || workerData.role.toUpperCase().replace(/\s+/g, '_')) : undefined;
    const payload = {
      fullName: workerData.name || workerData.fullName,
      email: workerData.email,
      phoneNumber: workerData.phone || workerData.phoneNumber,
      role: targetRole,
      status: workerData.status
    };

    try {
      const response = await Api.put(`farms/${targetFarmId}/workers/${targetWorkerId}`, payload);
      if (response && response.success && response.data) {
        return response.data;
      }
    } catch (e) {
      console.info('[WorkerService] Backend update worker API offline, updating local state');
    }

    // Fallback local update
    let workers = await this.getWorkers(targetFarmId);
    workers = workers.map(w => {
      if (String(w.id) === String(workerId) || String(w.workerId) === String(targetWorkerId)) {
        return { ...w, ...workerData };
      }
      return w;
    });
    localStorage.setItem(`poultry_workers_${targetFarmId}`, JSON.stringify(workers));
    return workers.find(w => String(w.id) === String(workerId) || String(w.workerId) === String(targetWorkerId));
  },

  /**
   * Remove a worker.
   * Canonical endpoint: DELETE /api/v1/farms/{farmId}/workers/{workerId}
   */
  async deleteWorker(farmId, workerId) {
    const targetFarmId = this.cleanFarmId(farmId || await this.getFarmId());
    const targetWorkerId = this.cleanWorkerId(workerId);

    try {
      await Api.delete(`farms/${targetFarmId}/workers/${targetWorkerId}`);
    } catch (e) {
      console.info('[WorkerService] Backend delete worker API offline, removing from local state');
    }

    // Fallback local delete
    let workers = await this.getWorkers(targetFarmId);
    workers = workers.filter(w => String(w.id) !== String(workerId) && String(w.workerId) !== String(targetWorkerId));
    localStorage.setItem(`poultry_workers_${targetFarmId}`, JSON.stringify(workers));
    return true;
  },

  /**
   * Invite worker with auto-generated pending credentials.
   * Canonical endpoint: POST /api/v1/farms/{farmId}/workers/invite
   */
  async inviteWorker(farmId, inviteData) {
    const numericFarmId = parseInt(this.cleanFarmId(farmId), 10);

    const roleMapping = {
      'Farm Manager': 'FARM_MANAGER',
      'Farm Operations Manager': 'FARM_OPERATIONS_MANAGER',
      'FARM_OPERATIONS_MANAGER': 'FARM_OPERATIONS_MANAGER',
      'Supervisor': 'SUPERVISOR',
      'Worker': 'WORKER',
      'Egg Collector': 'WORKER',
      'Feed Manager': 'WORKER',
      'Health Supervisor': 'WORKER',
      'Finance Manager': 'ACCOUNTANT',
      'Hatchery Operator': 'WORKER'
    };

    const targetRole = roleMapping[inviteData.role] || (inviteData.role || 'WORKER').toUpperCase().replace(/\s+/g, '_');

    const payload = {
      fullName: inviteData.name || inviteData.fullName,
      email: inviteData.email,
      phoneNumber: inviteData.phone || inviteData.phoneNumber,
      role: targetRole
    };

    try {
      const response = await Api.post(`farms/${numericFarmId}/workers/invite`, payload);
      if (response && response.success && response.data) {
        return response.data;
      }
      throw new Error(response ? response.message : 'Invitation failed');
    } catch (err) {
      console.warn('[WorkerService] inviteWorker API error:', err);
      throw err;
    }
  },

  /**
   * Worker joins farm using temporary password.
   */
  async joinFarmWithTempPassword(joinData) {
    try {
      const response = await Api.post('auth/join-farm-temp', joinData);
      if (response && response.success && response.data) {
        return response.data;
      }
      throw new Error(response ? response.message : 'Joining farm failed');
    } catch (err) {
      console.warn('[WorkerService] joinFarmWithTempPassword API error:', err);
      throw err;
    }
  },

  /**
   * Fetch worker elevated configuration permissions.
   * Canonical endpoint: GET /api/v1/farms/{farmId}/workers/{workerId}/permissions
   */
  async getPermissions(farmId, workerId) {
    const targetFarmId = this.cleanFarmId(farmId || await this.getFarmId());
    const targetWorkerId = this.cleanWorkerId(workerId);
    try {
      const response = await Api.get(`farms/${targetFarmId}/workers/${targetWorkerId}/permissions`);
      if (response && response.success) {
        return response.data;
      }
    } catch (err) {
      console.warn('[WorkerService] getPermissions error:', err);
      throw err;
    }
  },

  /**
   * Update worker elevated configuration permissions (Primary Owner only).
   * Canonical endpoint: PUT /api/v1/farms/{farmId}/workers/{workerId}/permissions
   */
  async updatePermissions(farmId, workerId, permissions) {
    const targetFarmId = this.cleanFarmId(farmId || await this.getFarmId());
    const targetWorkerId = this.cleanWorkerId(workerId);
    try {
      const response = await Api.put(`farms/${targetFarmId}/workers/${targetWorkerId}/permissions`, permissions);
      if (response && response.success) {
        return response.data;
      }
      throw new Error(response ? response.message : 'Updating permissions failed');
    } catch (err) {
      console.warn('[WorkerService] updatePermissions error:', err);
      throw err;
    }
  }
};
