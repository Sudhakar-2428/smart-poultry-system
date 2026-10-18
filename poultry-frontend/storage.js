export const Storage = {
  getToken() {
    return localStorage.getItem('poultry_jwt_token');
  },
  
  setToken(token) {
    if (token) {
      localStorage.setItem('poultry_jwt_token', token);
    } else {
      localStorage.removeItem('poultry_jwt_token');
    }
  },
  
  getUser() {
    const user = localStorage.getItem('poultry_user_info');
    if (!user) return null;
    try {
      return JSON.parse(user);
    } catch (e) {
      console.error('Error parsing user info', e);
      return null;
    }
  },
  
  setUser(user) {
    if (user) {
      localStorage.setItem('poultry_user_info', JSON.stringify(user));
    } else {
      localStorage.removeItem('poultry_user_info');
    }
  },

  getActiveFarm() {
    const farm = localStorage.getItem('poultry_active_farm');
    if (!farm) return null;
    try {
      return JSON.parse(farm);
    } catch (e) {
      return { name: farm };
    }
  },

  setActiveFarm(farm) {
    if (farm) {
      localStorage.setItem('poultry_active_farm', typeof farm === 'string' ? farm : JSON.stringify(farm));
    } else {
      localStorage.removeItem('poultry_active_farm');
    }
  },
  
  clearSession() {
    localStorage.removeItem('poultry_jwt_token');
    localStorage.removeItem('poultry_user_info');
    localStorage.removeItem('poultry_active_farm');
    localStorage.removeItem('poultry_registered_location');
    localStorage.removeItem('poultry_farm_location');
    localStorage.removeItem('poultry_initial_logs');
  }
};
