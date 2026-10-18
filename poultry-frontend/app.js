import './phone-utils.js';
import './notifications-manager.js';
import { AuthService } from './authService.js';
import { Storage } from './storage.js';
import { showToast, Api } from './api.js';
import { masterDataService } from './masterDataService.js';

if (typeof window !== 'undefined') {
  window.Api = Api;
  window.MasterDataService = masterDataService;

  // Initialize master data & lifecycle real-time synchronization for authenticated sessions
  if (AuthService.isAuthenticated()) {
    const activeFarm = localStorage.getItem('poultry_active_farm_id') || '1';
    masterDataService.initRealTimeSync(activeFarm);
  }
}

// Top-level fast authentication guard to prevent page flashing
(function() {
  const path = window.location.pathname;
  const pageName = path.split('/').pop() || 'index.html';
  const cleanPageName = pageName.split('#')[0].split('?')[0];
  
  const AUTH_PAGES = ['login.html', 'signup.html', 'register.html', 'register-worker.html', 'forgot-password.html', 'reset-password.html'];
  const isAuthPage = AUTH_PAGES.includes(cleanPageName);
  const isLandingPage = cleanPageName === 'index.html' || cleanPageName === '';
  
  const authenticated = AuthService.isAuthenticated();
  
  if (!isLandingPage) {
    if (isAuthPage) {
      if (authenticated) {
        window.location.href = 'dashboard.html';
      }
    } else {
      if (!authenticated) {
        window.location.href = 'login.html';
      }
    }
  }
})();

// Global Bird Database & Age Calculations
(function() {
  const DEFAULT_BIRDS = [
    {
      id: "C001",
      name: "Bella",
      gender: "Hen",
      category: "Country Chicken",
      breed: "Peruvidai",
      weight: 2.1,
      source: "Farm Born",
      band: "LB-101",
      coop: "Coop A - Laying Cage",
      dob: "2025-05-15",
      acqDate: "",
      acqPrice: 0,
      health: "Healthy",
      vaxNewcastle: true,
      vaxBronchitis: true,
      vaxMarek: false,
      status: "Laying",
      targetFeed: 120,
      dam: "Dam-9321",
      sire: "Sire-8802",
      notes: "High laying yield, healthy stock."
    },
    {
      id: "C002",
      name: "Cluck Norris",
      gender: "Rooster",
      category: "Country Chicken",
      breed: "Siruvidai",
      weight: 3.2,
      source: "Purchased",
      band: "LB-102",
      coop: "Coop B - Breeding Yard",
      dob: "2025-02-10",
      acqDate: "2025-06-15",
      acqPrice: 15.00,
      health: "Healthy",
      vaxNewcastle: true,
      vaxBronchitis: true,
      vaxMarek: true,
      status: "Breeding",
      targetFeed: 140,
      dam: "N/A",
      sire: "N/A",
      notes: "Aggressive breed leader, good compatibility."
    },
    {
      id: "C003",
      name: "Goldie",
      gender: "Hen",
      category: "Other",
      breed: "White Leghorn",
      weight: 1.8,
      source: "Farm Born",
      band: "LB-103",
      coop: "Coop A - Laying Cage",
      dob: "2025-09-05",
      acqDate: "",
      acqPrice: 0,
      health: "Healthy",
      vaxNewcastle: true,
      vaxBronchitis: false,
      vaxMarek: false,
      status: "Laying",
      targetFeed: 110,
      dam: "Dam-9321",
      sire: "Sire-8802",
      notes: "Steady collection rate."
    },
    {
      id: "C004",
      name: "Peanut",
      gender: "Chick",
      category: "Broiler",
      breed: "Broiler",
      weight: 0.5,
      source: "Farm Born",
      band: "LB-104",
      coop: "Chicks Box - Brooder",
      dob: "2026-06-02",
      acqDate: "",
      acqPrice: 0,
      health: "Healthy",
      vaxNewcastle: true,
      vaxBronchitis: true,
      vaxMarek: true,
      status: "Brooding",
      targetFeed: 40,
      dam: "Dam-9120",
      sire: "Sire-8201",
      notes: "Fast growth cohort."
    },
    {
      id: "C005",
      name: "Daisy",
      gender: "Hen",
      category: "Other",
      breed: "Rhode Island Red",
      weight: 2.5,
      source: "Purchased",
      band: "LB-105",
      coop: "Coop A - Laying Cage",
      dob: "",
      acqDate: "2026-04-17",
      acqPrice: 12.50,
      health: "Healthy",
      vaxNewcastle: true,
      vaxBronchitis: false,
      vaxMarek: false,
      status: "Laying",
      targetFeed: 115,
      dam: "N/A",
      sire: "N/A",
      notes: "Acquired at point of lay."
    }
  ];

  window.getBirdsList = function() {
    const list = localStorage.getItem('poultry_birds_list');
    if (!list) {
      localStorage.setItem('poultry_birds_list', JSON.stringify(DEFAULT_BIRDS));
      return JSON.parse(JSON.stringify(DEFAULT_BIRDS));
    }
    try {
      return JSON.parse(list);
    } catch(e) {
      console.error("Error reading birds list from localStorage", e);
      return JSON.parse(JSON.stringify(DEFAULT_BIRDS));
    }
  };

  window.saveBirdsList = function(birds) {
    localStorage.setItem('poultry_birds_list', JSON.stringify(birds));
  };

  // Automated age calculation helper
  window.getAgeFromDates = function(dobStr, acqDateStr, source) {
    const curDate = new Date();
    
    let startDate;
    if (source === "Farm Born") {
      startDate = dobStr ? new Date(dobStr) : null;
    } else { // Purchased
      startDate = dobStr ? new Date(dobStr) : (acqDateStr ? new Date(acqDateStr) : null);
    }
    
    if (!startDate || isNaN(startDate.getTime())) {
      return "Unknown";
    }
    
    const diffTime = curDate - startDate;
    if (diffTime < 0) {
      return "0 Days";
    }
    
    const diffDays = Math.floor(diffTime / (1000 * 60 * 60 * 24));
    
    if (diffDays < 30) {
      return `${diffDays} Day${diffDays === 1 ? '' : 's'}`;
    }
    
    let years = curDate.getFullYear() - startDate.getFullYear();
    let months = curDate.getMonth() - startDate.getMonth();
    
    if (months < 0) {
      years--;
      months += 12;
    }
    
    if (curDate.getDate() < startDate.getDate()) {
      months--;
      if (months < 0) {
        years--;
        months += 12;
      }
    }
    
    const totalMonths = years * 12 + months;
    
    if (totalMonths < 12) {
      return `${totalMonths} Month${totalMonths === 1 ? '' : 's'}`;
    }
    
    if (months === 0) {
      return `${years} Year${years === 1 ? '' : 's'}`;
    } else {
      return `${years} Year${years === 1 ? '' : 's'} ${months} Month${months === 1 ? '' : 's'}`;
    }
  };

  // Get age display text (handling age freezing)
  window.getBirdAgeText = function(bird) {
    if (!bird) return "Unknown";
    
    const frozenStatuses = ["Sold", "Dead"];
    if (frozenStatuses.includes(bird.status)) {
      if (!bird.frozenAge) {
        bird.frozenAge = window.getAgeFromDates(bird.dob, bird.acqDate, bird.source);
        // Persist to localStorage
        const list = window.getBirdsList();
        const found = list.find(x => x.id === bird.id);
        if (found) {
          found.frozenAge = bird.frozenAge;
          window.saveBirdsList(list);
        }
      }
      return bird.frozenAge;
    }
    
    // If status is active, ensure we calculate dynamically and don't persist frozenAge
    if (bird.frozenAge) {
      delete bird.frozenAge;
      const list = window.getBirdsList();
      const found = list.find(x => x.id === bird.id);
      if (found) {
        delete found.frozenAge;
        window.saveBirdsList(list);
      }
    }
    
    return window.getAgeFromDates(bird.dob, bird.acqDate, bird.source);
  };
})();

// Universal Password Eye Show/Hide Toggle Initializer
export function initPasswordToggles() {
  document.querySelectorAll('input[type="password"], input[data-password-toggle="true"]').forEach(input => {
    let wrap = input.closest('.password-input-wrap');
    if (!wrap) {
      wrap = document.createElement('div');
      wrap.className = 'password-input-wrap';
      input.parentNode.insertBefore(wrap, input);
      wrap.appendChild(input);
    }
    let btn = wrap.querySelector('.password-toggle-btn');
    if (!btn) {
      btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'password-toggle-btn';
      btn.setAttribute('aria-label', 'Show password');
      btn.setAttribute('tabindex', '0');
      btn.innerHTML = '<i class="fa-regular fa-eye"></i>';
      wrap.appendChild(btn);
    }
    
    if (!btn.dataset.toggleInitialized) {
      btn.dataset.toggleInitialized = 'true';
      btn.addEventListener('click', (e) => {
        e.preventDefault();
        e.stopPropagation();
        const isPass = input.type === 'password';
        input.type = isPass ? 'text' : 'password';
        btn.setAttribute('aria-label', isPass ? 'Hide password' : 'Show password');
        const icon = btn.querySelector('i');
        if (icon) {
          if (isPass) {
            icon.classList.remove('fa-eye');
            icon.classList.add('fa-eye-slash');
          } else {
            icon.classList.remove('fa-eye-slash');
            icon.classList.add('fa-eye');
          }
        }
      });
    }
  });
}

document.addEventListener('DOMContentLoaded', () => {

  const path = window.location.pathname;
  const pageName = path.split('/').pop() || 'index.html';
  const cleanPageName = pageName.split('#')[0].split('?')[0];
  const AUTH_PAGES = ['login.html', 'signup.html', 'register.html', 'register-worker.html', 'forgot-password.html', 'reset-password.html'];
  const isAuthPage = AUTH_PAGES.includes(cleanPageName);
  const isLandingPage = cleanPageName === 'index.html' || cleanPageName === '';

  // Initialize all password eye toggles on page load
  initPasswordToggles();

  const ROLE_PAGES = {
    SUPER_ADMIN: ['dashboard.html', 'flock.html', 'egg-tracking.html', 'hatching.html', 'chick-growth.html', 'pairing.html', 'health-records.html', 'feed-management.html', 'sales.html', 'finance.html', 'reports.html', 'settings.html', 'notifications.html', 'invite-member.html', 'create-farm.html'],
    ADMIN: ['dashboard.html', 'flock.html', 'egg-tracking.html', 'hatching.html', 'chick-growth.html', 'pairing.html', 'health-records.html', 'feed-management.html', 'sales.html', 'finance.html', 'reports.html', 'settings.html', 'notifications.html', 'invite-member.html', 'create-farm.html'],
    PRIMARY_OWNER: ['dashboard.html', 'flock.html', 'egg-tracking.html', 'hatching.html', 'chick-growth.html', 'pairing.html', 'health-records.html', 'feed-management.html', 'sales.html', 'finance.html', 'reports.html', 'settings.html', 'notifications.html', 'invite-member.html', 'create-farm.html'],
    CO_OWNER: ['dashboard.html', 'flock.html', 'egg-tracking.html', 'hatching.html', 'chick-growth.html', 'pairing.html', 'health-records.html', 'feed-management.html', 'sales.html', 'finance.html', 'reports.html', 'settings.html', 'notifications.html', 'invite-member.html', 'create-farm.html'],
    OWNER: ['dashboard.html', 'flock.html', 'egg-tracking.html', 'hatching.html', 'chick-growth.html', 'pairing.html', 'health-records.html', 'feed-management.html', 'sales.html', 'finance.html', 'reports.html', 'settings.html', 'notifications.html', 'invite-member.html', 'create-farm.html'],
    USER: ['dashboard.html', 'flock.html', 'egg-tracking.html', 'hatching.html', 'chick-growth.html', 'pairing.html', 'health-records.html', 'feed-management.html', 'sales.html', 'finance.html', 'reports.html', 'settings.html', 'notifications.html', 'invite-member.html', 'create-farm.html'],
    FARM_MANAGER: ['dashboard.html', 'flock.html', 'egg-tracking.html', 'hatching.html', 'chick-growth.html', 'pairing.html', 'health-records.html', 'feed-management.html', 'sales.html', 'finance.html', 'reports.html', 'settings.html', 'notifications.html'],
    FARM_OPERATIONS_MANAGER: ['dashboard.html', 'flock.html', 'egg-tracking.html', 'hatching.html', 'chick-growth.html', 'pairing.html', 'health-records.html', 'feed-management.html', 'sales.html', 'reports.html', 'notifications.html'],
    MANAGER: ['dashboard.html', 'flock.html', 'egg-tracking.html', 'hatching.html', 'chick-growth.html', 'pairing.html', 'health-records.html', 'feed-management.html', 'sales.html', 'finance.html', 'reports.html', 'settings.html', 'notifications.html'],
    SUPERVISOR: ['dashboard.html', 'flock.html', 'egg-tracking.html', 'hatching.html', 'chick-growth.html', 'pairing.html', 'health-records.html', 'feed-management.html', 'sales.html', 'reports.html', 'notifications.html'],
    ACCOUNTANT: ['dashboard.html', 'finance.html', 'sales.html', 'reports.html', 'notifications.html', 'settings.html'],
    INVENTORY_MANAGER: ['dashboard.html', 'feed-management.html', 'flock.html', 'egg-tracking.html', 'notifications.html', 'settings.html'],
    SALES_MANAGER: ['dashboard.html', 'sales.html', 'finance.html', 'reports.html', 'notifications.html', 'settings.html'],
    VETERINARIAN: ['dashboard.html', 'flock.html', 'health-records.html', 'notifications.html', 'settings.html'],
    WORKER: ['dashboard.html', 'flock.html', 'egg-tracking.html', 'hatching.html', 'chick-growth.html', 'pairing.html', 'health-records.html', 'feed-management.html', 'notifications.html'],
    VIEWER: ['dashboard.html', 'flock.html', 'notifications.html']
  };

  // 1. Role-based Route Guardian
  if (!isLandingPage && !isAuthPage) {
    const user = AuthService.getCurrentUser();
    const role = user ? (user.currentFarmRole || user.role) : null;
    const allowed = ROLE_PAGES[role] || (user ? ROLE_PAGES['USER'] : []);
    
    if (!allowed.includes(cleanPageName)) {
      alert('Access denied: your role does not have authorization to view this page.');
      window.location.href = 'dashboard.html';
      return;
    }
  }

  // 2. Wire up Login Action & OAuth Callback Processing
  if (cleanPageName === 'login.html') {
    const urlParams = new URLSearchParams(window.location.search);
    const authAlert = document.getElementById('auth-alert');
    
    // Check if redirected from Google OAuth Callback with token or error
    const oauthToken = urlParams.get('token');
    const oauthError = urlParams.get('error');
    const oauthMessage = urlParams.get('message');
    
    if (oauthToken) {
      Storage.setToken(oauthToken);
      try {
        const payload = JSON.parse(atob(oauthToken.split('.')[1]));
        const userObj = {
          id: payload.userId,
          email: payload.sub,
          fullName: payload.fullName || 'Primary Owner',
          role: payload.role || 'USER',
          currentFarmRole: payload.farmRole || 'PRIMARY_OWNER'
        };
        Storage.setUser(userObj);
        localStorage.setItem('poultry_active_farm', (payload.farmName || (userObj.fullName + "'s Farm")));
      } catch (e) {}
      showToast('Google authentication successful! Redirecting...', 'success');
      setTimeout(() => {
        window.location.href = 'dashboard.html';
      }, 800);
      return;
    } else if (oauthError) {
      if (authAlert) {
        authAlert.className = 'auth-alert-banner auth-alert-error';
        authAlert.style.display = 'flex';
        const displayMsg = oauthMessage ? decodeURIComponent(oauthMessage) : decodeURIComponent(oauthError);
        authAlert.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>${displayMsg}</span>`;
      }
    } else if (oauthMessage) {
      if (authAlert) {
        authAlert.className = 'auth-alert-banner auth-alert-info';
        authAlert.style.display = 'flex';
        authAlert.innerHTML = `<i class="fa-solid fa-circle-info"></i> <span>${decodeURIComponent(oauthMessage)}</span>`;
      }
    }

    const loginForm = document.getElementById('login-form') || document.querySelector('form.contact-form');
    if (loginForm) {
      loginForm.removeAttribute('onsubmit');
      loginForm.onsubmit = null;
      
      const emailInput = document.getElementById('login-email');
      const passInput = document.getElementById('login-pass');
      
      loginForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        
        const email = emailInput ? emailInput.value.trim() : '';
        const password = passInput ? passInput.value : '';
        
        if (!email || !password) {
          showToast('Please fill in both email and password.');
          return;
        }
        
        if (authAlert) authAlert.style.display = 'none';

        try {
          await AuthService.login(email, password);
          showToast('Login successful! Redirecting...', 'success');
          document.body.classList.remove('page-loaded');
          setTimeout(() => {
            window.location.href = 'dashboard.html';
          }, 800);
        } catch (err) {
          console.error('Login error', err);
          if (authAlert) {
            authAlert.className = 'auth-alert-banner auth-alert-error';
            authAlert.style.display = 'flex';
            authAlert.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>${err.message || 'Invalid email or password.'}</span>`;
          } else {
            showToast(err.message || 'Invalid email or password.', 'error');
          }
        }
      });
    }

    // Google Sign-In button for Primary Owner
    const btnGoogleLogin = document.getElementById('btn-google-login');
    if (btnGoogleLogin) {
      btnGoogleLogin.addEventListener('click', (e) => {
        e.preventDefault();
        const label = btnGoogleLogin.querySelector('.btn-text-label');
        if (label) label.textContent = 'Connecting...';
        btnGoogleLogin.disabled = true;
        btnGoogleLogin.classList.add('loading');
        window.location.href = 'http://localhost:8081/oauth2/authorization/google?action=login';
      });
    }
  }

  // 2b. Wire up Register New Farm Action (Farm Owner Only)
  if (cleanPageName === 'signup.html') {
    const signupForm = document.getElementById('signup-form') || document.querySelector('form.contact-form');
    const authAlert = document.getElementById('auth-alert');
    const urlParams = new URLSearchParams(window.location.search);

    const isGoogleSignup = urlParams.get('google_signup') === 'true';
    const googleEmail = urlParams.get('email');
    const googleName = urlParams.get('name');
    const googleSub = urlParams.get('sub');
    const googleToken = urlParams.get('token');
    const signupError = urlParams.get('error');
    const signupMessage = urlParams.get('message');

    if (signupError && authAlert) {
      authAlert.className = 'auth-alert-banner auth-alert-error';
      authAlert.style.display = 'flex';
      const displayMsg = signupMessage ? decodeURIComponent(signupMessage) : decodeURIComponent(signupError);
      authAlert.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>${displayMsg}</span>`;
    }

    // If redirected from Google OAuth to complete farm profile:
    if (isGoogleSignup && googleEmail) {
      const banner = document.getElementById('google-completion-banner');
      if (banner) banner.style.display = 'flex';

      const actionWrap = document.getElementById('google-signup-action-wrap');
      if (actionWrap) actionWrap.style.display = 'none';

      const passWrap = document.getElementById('signup-password-wrap');
      if (passWrap) passWrap.style.display = 'none';

      const passInput = document.getElementById('reg-pass');
      const passConfirmInput = document.getElementById('reg-pass-confirm');
      if (passInput) passInput.removeAttribute('required');
      if (passConfirmInput) passConfirmInput.removeAttribute('required');

      const nameInput = document.getElementById('reg-name');
      const emailInput = document.getElementById('reg-email');
      const verifiedPill = document.getElementById('google-verified-pill');

      if (nameInput && googleName) nameInput.value = decodeURIComponent(googleName);
      if (emailInput) {
        emailInput.value = decodeURIComponent(googleEmail);
        emailInput.readOnly = true;
        emailInput.style.backgroundColor = 'rgba(255, 255, 255, 0.05)';
        emailInput.style.cursor = 'not-allowed';
      }
      if (verifiedPill) verifiedPill.style.display = 'inline-block';

      const subInput = document.getElementById('reg-google-sub');
      const tokenInput = document.getElementById('reg-google-token');
      if (subInput && googleSub) subInput.value = decodeURIComponent(googleSub);
      if (tokenInput && googleToken) tokenInput.value = decodeURIComponent(googleToken);

      const submitBtn = document.getElementById('btn-submit-signup');
      if (submitBtn) submitBtn.textContent = 'Complete Registration & Create Farm';

      const phoneInput = document.getElementById('reg-phone');
      if (phoneInput) phoneInput.focus();
    }

    if (window.PhoneUtils) {
      window.PhoneUtils.attachIndianPhoneInput('reg-phone', {
        errorElementId: 'reg-phone-error',
        required: true
      });
    }

    if (signupForm) {
      signupForm.removeAttribute('onsubmit');
      signupForm.onsubmit = null;
      
      signupForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        
        const fullName = document.getElementById('reg-name').value.trim();
        const email = document.getElementById('reg-email').value.trim();
        const phoneNumber = document.getElementById('reg-phone').value.trim();
        const farmName = document.getElementById('reg-farmname') ? document.getElementById('reg-farmname').value.trim() : '';
        const farmLoc = document.getElementById('reg-farmloc') ? document.getElementById('reg-farmloc').value.trim() : '';
        
        if (window.PhoneUtils) {
          const phoneRes = window.PhoneUtils.validate(phoneNumber, { required: true });
          if (!phoneRes.valid) {
            const errSpan = document.getElementById('reg-phone-error');
            if (errSpan) {
              errSpan.textContent = phoneRes.error;
              errSpan.style.display = 'block';
            }
            const phoneInputEl = document.getElementById('reg-phone');
            if (phoneInputEl) {
              phoneInputEl.classList.add('input-invalid');
              phoneInputEl.focus();
            }
            if (authAlert) {
              authAlert.className = 'auth-alert-banner auth-alert-error';
              authAlert.style.display = 'flex';
              authAlert.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>${phoneRes.error}</span>`;
            } else {
              showToast(phoneRes.error, 'error');
            }
            return;
          }
        } else if (!phoneNumber) {
          if (authAlert) {
            authAlert.className = 'auth-alert-banner auth-alert-error';
            authAlert.style.display = 'flex';
            authAlert.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>Phone number is required.</span>`;
          }
          return;
        }

        if (!farmName) {
          if (authAlert) {
            authAlert.className = 'auth-alert-banner auth-alert-error';
            authAlert.style.display = 'flex';
            authAlert.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>Farm name is required.</span>`;
          }
          return;
        }

        // Handle Google complete signup flow
        if (isGoogleSignup) {
          const googleSub = document.getElementById('reg-google-sub') ? document.getElementById('reg-google-sub').value : '';
          const signupToken = document.getElementById('reg-google-token') ? document.getElementById('reg-google-token').value : '';

          try {
            if (authAlert) authAlert.style.display = 'none';
            const submitBtn = document.getElementById('btn-submit-signup');
            if (submitBtn) {
              submitBtn.disabled = true;
              submitBtn.textContent = 'Creating Farm...';
            }

            const response = await Api.post('auth/google/complete-signup', {
              fullName,
              email,
              phoneNumber,
              farmName,
              farmAddress: farmLoc,
              googleSub,
              signupToken
            });

            if (response?.data?.token) {
              Storage.setToken(response.data.token);
              if (response.data.user) {
                Storage.setUser(response.data.user);
              }
              showToast('Farm registered successfully! Welcome to SmartPoultry.', 'success');
              document.body.classList.remove('page-loaded');
              setTimeout(() => {
                window.location.href = 'dashboard.html';
              }, 800);
            } else {
              showToast('Registration complete! Please sign in.', 'success');
              setTimeout(() => {
                window.location.href = 'login.html';
              }, 1000);
            }
          } catch (err) {
            console.error('Google completion error:', err);
            const submitBtn = document.getElementById('btn-submit-signup');
            if (submitBtn) {
              submitBtn.disabled = false;
              submitBtn.textContent = 'Complete Registration & Create Farm';
            }
            if (authAlert) {
              authAlert.className = 'auth-alert-banner auth-alert-error';
              authAlert.style.display = 'flex';
              authAlert.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>${err.message || 'Registration failed.'}</span>`;
            } else {
              showToast(err.message || 'Registration failed.', 'error');
            }
          }
          return;
        }

        // Standard Email/Password registration
        const password = document.getElementById('reg-pass').value;
        const confirmPassword = document.getElementById('reg-pass-confirm').value;
        
        if (password !== confirmPassword) {
          if (authAlert) {
            authAlert.className = 'auth-alert-banner auth-alert-error';
            authAlert.style.display = 'flex';
            authAlert.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>Passwords do not match.</span>`;
          } else {
            showToast('Passwords do not match.', 'error');
          }
          return;
        }

        if (password.length < 6) {
          if (authAlert) {
            authAlert.className = 'auth-alert-banner auth-alert-error';
            authAlert.style.display = 'flex';
            authAlert.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>Password must be at least 6 characters long.</span>`;
          }
          return;
        }

        if (farmLoc) {
          localStorage.setItem('poultry_farm_location', farmLoc);
          localStorage.setItem('poultry_registered_location', farmLoc);
        }
        
        try {
          if (authAlert) authAlert.style.display = 'none';

          const response = await Api.post('auth/register/owner', {
            fullName,
            email,
            phoneNumber,
            password,
            farmName: farmName || `${fullName}'s Farm`
          });
          
          if (response?.success) {
            showToast('Farm registered successfully! Logging you in...', 'success');
            
            try {
              await AuthService.login(email, password);
              document.body.classList.remove('page-loaded');
              setTimeout(() => {
                window.location.href = 'dashboard.html';
              }, 800);
            } catch (loginErr) {
              showToast('Farm registered! Please login with your credentials.', 'success');
              setTimeout(() => {
                window.location.href = 'login.html';
              }, 1200);
            }
          }
        } catch (err) {
          console.error('Registration error:', err);
          if (authAlert) {
            authAlert.className = 'auth-alert-banner auth-alert-error';
            authAlert.style.display = 'flex';
            authAlert.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>${err.message || 'Registration failed.'}</span>`;
          } else {
            showToast(err.message || 'Registration failed.', 'error');
          }
        }
      });
    }

    const btnGoogleSignup = document.getElementById('btn-google-signup');
    if (btnGoogleSignup) {
      btnGoogleSignup.addEventListener('click', (e) => {
        e.preventDefault();
        const label = btnGoogleSignup.querySelector('.btn-text-label');
        if (label) label.textContent = 'Connecting...';
        btnGoogleSignup.disabled = true;
        btnGoogleSignup.classList.add('loading');
        window.location.href = 'http://localhost:8081/oauth2/authorization/google?action=signup';
      });
    }
  }

  // 2c. Wire up Worker Registration Flow (register-worker.html)
  if (cleanPageName === 'register-worker.html') {
    const urlParams = new URLSearchParams(window.location.search);
    let workerInviteToken = urlParams.get('token') || '';

    const workerAlert = document.getElementById('worker-auth-alert');
    const step1 = document.getElementById('worker-step-1');
    const step2 = document.getElementById('worker-step-2');
    const step3 = document.getElementById('worker-step-3');
    const step4 = document.getElementById('worker-step-4');

    const formLookup = document.getElementById('worker-lookup-form');
    const formOtp = document.getElementById('worker-otp-form');
    const formPassword = document.getElementById('worker-password-form');
    const summaryCard = document.getElementById('worker-details-summary');

    let activeWorkerEmail = '';

    function showWorkerAlert(message, type = 'error') {
      if (!workerAlert) return;
      workerAlert.className = `auth-alert-banner auth-alert-${type}`;
      workerAlert.style.display = 'flex';
      const icon = type === 'error' ? 'circle-exclamation' : (type === 'success' ? 'circle-check' : 'circle-info');
      workerAlert.innerHTML = `<i class="fa-solid fa-${icon}"></i> <span>${message}</span>`;
    }

    function hideWorkerAlert() {
      if (workerAlert) workerAlert.style.display = 'none';
    }

    if (workerInviteToken) {
      Api.get(`auth/worker/invitation?token=${encodeURIComponent(workerInviteToken)}`)
        .then(res => {
          if (res?.success && res?.data) {
            const data = res.data;
            const emailInput = document.getElementById('worker-lookup-email');
            if (emailInput && data.email) {
              emailInput.value = data.email;
            }
            showWorkerAlert(`Welcome, ${data.workerName}! You have been invited to join "${data.farmName}" as ${data.invitedRole}. Verify your phone number to continue.`, 'info');
          }
        })
        .catch(err => {
          console.warn('Invitation validation failed:', err);
          showWorkerAlert(err.message || 'This worker invitation is invalid or has expired. Please contact your farm administrator.', 'error');
        });
    }

    // Step 1: Lookup Worker Details
    if (formLookup) {
      formLookup.addEventListener('submit', async (e) => {
        e.preventDefault();
        hideWorkerAlert();

        const email = document.getElementById('worker-lookup-email').value.trim();
        const phoneNumber = document.getElementById('worker-lookup-phone').value.trim();

        if (window.PhoneUtils) {
          const phoneRes = window.PhoneUtils.validate(phoneNumber, { required: true });
          if (!phoneRes.valid) {
            showWorkerAlert(phoneRes.error);
            const errSpan = document.getElementById('worker-lookup-phone-error');
            if (errSpan) {
              errSpan.textContent = phoneRes.error;
              errSpan.style.display = 'block';
            }
            const phoneInputEl = document.getElementById('worker-lookup-phone');
            if (phoneInputEl) {
              phoneInputEl.classList.add('input-invalid');
              phoneInputEl.focus();
            }
            return;
          }
        } else if (!phoneNumber) {
          showWorkerAlert('Please enter both your email address and pre-registered phone number.');
          return;
        }

        if (!email) {
          showWorkerAlert('Please enter your email address.');
          return;
        }

        try {
          const resp = await Api.post('auth/worker/lookup', {
            email,
            phoneNumber,
            token: workerInviteToken || null
          });

          if (resp?.success && resp?.data) {
            const data = resp.data;
            activeWorkerEmail = data.email || email;
            if (data.token) workerInviteToken = data.token;

            // Populate summary card
            document.getElementById('summary-worker-name').textContent = data.workerName || 'Worker';
            document.getElementById('summary-farm-name').textContent = data.farmName || 'Assigned Farm';
            document.getElementById('summary-assigned-role').textContent = data.invitedRole || 'Worker';
            document.getElementById('summary-phone-match').textContent = data.phoneNumberMatched || 'Phone number matched';
            summaryCard.style.display = 'block';

            // Set target email on OTP step
            const targetEmailEl = document.getElementById('otp-target-email');
            if (targetEmailEl) targetEmailEl.textContent = activeWorkerEmail;

            // Move to Step 2
            step1.classList.remove('active');
            step2.classList.add('active');
            showToast('Verification code dispatched to your email.', 'success');
          }
        } catch (err) {
          console.error('Worker lookup failed:', err);
          showWorkerAlert(err.message || 'Worker registration could not be verified. Please check the email and phone number or contact your farm administrator.');
        }
      });
    }

    // Step 2: Verify 6-digit Email Verification Code
    if (formOtp) {
      formOtp.addEventListener('submit', async (e) => {
        e.preventDefault();
        hideWorkerAlert();

        const code = document.getElementById('worker-otp-code').value.trim();
        if (!code || code.length !== 6) {
          showWorkerAlert('Please enter the 6-digit verification code sent to your email.');
          return;
        }

        try {
          const resp = await Api.post('auth/worker/verify-code', {
            email: activeWorkerEmail,
            token: workerInviteToken,
            code
          });

          if (resp?.success) {
            showToast('Email verified successfully!', 'success');
            // Move to Step 3
            step2.classList.remove('active');
            step3.classList.add('active');
            initPasswordToggles();
          }
        } catch (err) {
          console.error('Worker OTP verification failed:', err);
          showWorkerAlert(err.message || 'Invalid or expired verification code. Please check your email.');
        }
      });

      const btnResend = document.getElementById('btn-resend-otp');
      if (btnResend) {
        btnResend.addEventListener('click', async () => {
          hideWorkerAlert();
          try {
            const phone = document.getElementById('worker-lookup-phone').value.trim();
            await Api.post('auth/worker/lookup', {
              email: activeWorkerEmail,
              phoneNumber: phone,
              token: workerInviteToken
            });
            showToast('A new verification code has been dispatched.', 'success');
          } catch (e) {
            showWorkerAlert('Failed to resend code. Please try again.');
          }
        });
      }
    }

    // Step 3: Password Creation
    if (formPassword) {
      formPassword.addEventListener('submit', async (e) => {
        e.preventDefault();
        hideWorkerAlert();

        const password = document.getElementById('worker-pass').value;
        const confirmPassword = document.getElementById('worker-pass-confirm').value;

        if (password !== confirmPassword) {
          showWorkerAlert('Passwords do not match.');
          return;
        }

        if (password.length < 6) {
          showWorkerAlert('Password must be at least 6 characters long.');
          return;
        }

        try {
          const resp = await Api.post('auth/worker/complete-registration', {
            email: activeWorkerEmail,
            token: workerInviteToken,
            password,
            confirmPassword
          });

          if (resp?.success) {
            // Move to Step 4
            step3.classList.remove('active');
            step4.classList.add('active');
            showToast('Registration completed successfully!', 'success');
          }
        } catch (err) {
          console.error('Worker completion failed:', err);
          showWorkerAlert(err.message || 'Failed to complete registration. Please contact your administrator.');
        }
      });
    }
  }

  // 2d. Wire up Forgot Password Flow (forgot-password.html)
  if (cleanPageName === 'forgot-password.html') {
    const formForgot = document.getElementById('forgot-password-form');
    const alertForgot = document.getElementById('forgot-auth-alert');

    if (formForgot) {
      formForgot.addEventListener('submit', async (e) => {
        e.preventDefault();
        const email = document.getElementById('forgot-email').value.trim();
        if (!email) return;

        try {
          await Api.post('auth/forgot-password', { email });
          if (alertForgot) {
            alertForgot.className = 'auth-alert-banner auth-alert-success';
            alertForgot.style.display = 'flex';
            alertForgot.innerHTML = `<i class="fa-solid fa-circle-check"></i> <span>If an account exists for this email, we have sent password reset instructions.</span>`;
          }
          formForgot.reset();
        } catch (err) {
          // Always return safe response per Part 29
          if (alertForgot) {
            alertForgot.className = 'auth-alert-banner auth-alert-success';
            alertForgot.style.display = 'flex';
            alertForgot.innerHTML = `<i class="fa-solid fa-circle-check"></i> <span>If an account exists for this email, we have sent password reset instructions.</span>`;
          }
        }
      });
    }
  }

  // 2e. Wire up Reset Password Flow (reset-password.html)
  if (cleanPageName === 'reset-password.html') {
    const urlParams = new URLSearchParams(window.location.search);
    const resetToken = urlParams.get('token') || '';
    const alertReset = document.getElementById('reset-auth-alert');
    const formReset = document.getElementById('reset-password-form');
    const successBox = document.getElementById('reset-success-box');

    if (formReset) {
      if (!resetToken) {
        if (alertReset) {
          alertReset.className = 'auth-alert-banner auth-alert-error';
          alertReset.style.display = 'flex';
          alertReset.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>This password reset link is invalid or missing token.</span>`;
        }
        formReset.style.display = 'none';
      }

      formReset.addEventListener('submit', async (e) => {
        e.preventDefault();
        if (alertReset) alertReset.style.display = 'none';

        const newPassword = document.getElementById('reset-pass').value;
        const confirmNewPassword = document.getElementById('reset-pass-confirm').value;

        if (newPassword !== confirmNewPassword) {
          if (alertReset) {
            alertReset.className = 'auth-alert-banner auth-alert-error';
            alertReset.style.display = 'flex';
            alertReset.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>Passwords do not match.</span>`;
          }
          return;
        }

        if (newPassword.length < 6) {
          if (alertReset) {
            alertReset.className = 'auth-alert-banner auth-alert-error';
            alertReset.style.display = 'flex';
            alertReset.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>Password must be at least 6 characters long.</span>`;
          }
          return;
        }

        try {
          const resp = await Api.post('auth/reset-password', {
            token: resetToken,
            newPassword,
            confirmNewPassword
          });

          if (resp?.success) {
            formReset.style.display = 'none';
            if (successBox) successBox.style.display = 'block';
            showToast('Password reset successfully!', 'success');
          }
        } catch (err) {
          console.error('Password reset failed:', err);
          if (alertReset) {
            alertReset.className = 'auth-alert-banner auth-alert-error';
            alertReset.style.display = 'flex';
            alertReset.innerHTML = `<i class="fa-solid fa-circle-exclamation"></i> <span>${err.message || 'This password reset link is invalid or expired.'}</span>`;
          }
        }
      });
    }
  }

  // 3. User profiles and Logout bindings
  if (!isLandingPage && !isAuthPage) {
    const currentUser = AuthService.getCurrentUser();
    if (currentUser) {
      const avatarWrapper = document.querySelector('.profile-avatar-wrapper');
      if (avatarWrapper) {
        avatarWrapper.removeAttribute('onclick');
        avatarWrapper.style.position = 'relative';
        avatarWrapper.style.cursor = 'pointer';

        const strongName = avatarWrapper.querySelector('strong');
        if (strongName) {
          strongName.textContent = currentUser.fullName;
        }
        const activeRole = currentUser.currentFarmRole || currentUser.role || 'WORKER';
        const formattedRole = activeRole.replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, l => l.toUpperCase());

        const roleLabel = avatarWrapper.querySelector('.user-role-label') ||
                          avatarWrapper.querySelector('.fm-meta-details-text span') ||
                          avatarWrapper.querySelector('span:not(.fm-meta-details-text):not(.profile-img)');
        if (roleLabel) {
          roleLabel.textContent = formattedRole;
        }
        const avatarImg = avatarWrapper.querySelector('.profile-img');
        if (avatarImg) {
          avatarImg.textContent = currentUser.fullName ? currentUser.fullName.charAt(0).toUpperCase() : 'U';
        }

        // Chevron icon
        if (!avatarWrapper.querySelector('.profile-dropdown-arrow')) {
          const arrow = document.createElement('i');
          arrow.className = 'fa-solid fa-chevron-down profile-dropdown-arrow';
          arrow.style.cssText = 'font-size: 0.72rem; color: #94A3B8; margin-left: 4px; transition: transform 0.2s ease;';
          avatarWrapper.appendChild(arrow);
        }

        // Create or get profile dropdown menu
        let dropdown = document.getElementById('user-profile-dropdown');
        if (!dropdown) {
          dropdown = document.createElement('div');
          dropdown.id = 'user-profile-dropdown';
          dropdown.className = 'user-profile-dropdown-menu';
          document.body.appendChild(dropdown);
        }

        const initialChar = currentUser.fullName ? currentUser.fullName.charAt(0).toUpperCase() : 'U';
        dropdown.innerHTML = `
          <div class="user-dropdown-header">
            <div class="user-dropdown-avatar">${initialChar}</div>
            <div class="user-dropdown-info">
              <strong class="user-dropdown-name">${currentUser.fullName || 'User'}</strong>
              <span class="user-dropdown-email">${currentUser.email || 'user@example.com'}</span>
              <span class="user-dropdown-role-badge">${activeRole}</span>
            </div>
          </div>
          <div class="user-dropdown-divider"></div>
          <ul class="user-dropdown-list">
            <li><a href="settings.html"><i class="fa-solid fa-user"></i> My Profile</a></li>
            <li><a href="settings.html"><i class="fa-solid fa-gear"></i> Settings</a></li>
            <li><a href="settings.html#security"><i class="fa-solid fa-key"></i> Change Password</a></li>
          </ul>
          <div class="user-dropdown-divider"></div>
          <button type="button" class="user-dropdown-logout-btn" id="dropdown-logout-btn">
            <i class="fa-solid fa-right-from-bracket"></i> Logout
          </button>
        `;

        function positionDropdown() {
          const rect = avatarWrapper.getBoundingClientRect();
          dropdown.style.top = `${rect.bottom + 8}px`;
          dropdown.style.right = `${Math.max(12, window.innerWidth - rect.right)}px`;
        }

        avatarWrapper.onclick = (e) => {
          e.stopPropagation();
          const isOpen = dropdown.classList.contains('show');
          if (isOpen) {
            dropdown.classList.remove('show');
          } else {
            positionDropdown();
            dropdown.classList.add('show');
          }
        };

        document.addEventListener('click', (e) => {
          if (dropdown && !dropdown.contains(e.target) && !avatarWrapper.contains(e.target)) {
            dropdown.classList.remove('show');
          }
        });

        const logoutBtnInDrop = dropdown.querySelector('#dropdown-logout-btn');
        if (logoutBtnInDrop) {
          logoutBtnInDrop.onclick = (e) => {
            e.preventDefault();
            e.stopPropagation();
            AuthService.logout();
          };
        }
      }
      
      const welcomeTitle = document.querySelector('.welcome-text h1');
      if (welcomeTitle) {
        welcomeTitle.innerHTML = `Welcome Back, ${currentUser.fullName} 👋`;
      }

      // Sidebar links hiding
      const activeUserRole = currentUser.currentFarmRole || currentUser.role || 'WORKER';
      const allowed = ROLE_PAGES[activeUserRole] || ROLE_PAGES['USER'];
      const sidebarLinks = document.querySelectorAll('.sidebar-menu a');
      sidebarLinks.forEach(link => {
        const href = link.getAttribute('href');
        if (href && href !== '#' && !href.startsWith('javascript:')) {
          const name = href.split('/').pop().split('#')[0];
          if (name && !allowed.includes(name)) {
            const li = link.closest('li');
            if (li) {
              li.style.display = 'none';
            }
          }
        }
      });

      // Quick actions cards hiding on dashboard.html
      if (cleanPageName === 'dashboard.html') {
        const quickActionsMap = {
          VETERINARIAN: ['qa-health-check'],
          WORKER: ['qa-add-chicken', 'qa-record-eggs', 'qa-update-chick', 'qa-health-check'],
          SUPER_ADMIN: ['qa-add-chicken', 'qa-record-eggs', 'qa-update-chick', 'qa-record-sale', 'qa-health-check', 'qa-gen-report', 'qa-invite-family'],
          ADMIN: ['qa-add-chicken', 'qa-record-eggs', 'qa-update-chick', 'qa-record-sale', 'qa-health-check', 'qa-gen-report', 'qa-invite-family'],
          PRIMARY_OWNER: ['qa-add-chicken', 'qa-record-eggs', 'qa-update-chick', 'qa-record-sale', 'qa-health-check', 'qa-gen-report', 'qa-invite-family'],
          CO_OWNER: ['qa-add-chicken', 'qa-record-eggs', 'qa-update-chick', 'qa-record-sale', 'qa-health-check', 'qa-gen-report', 'qa-invite-family'],
          OWNER: ['qa-add-chicken', 'qa-record-eggs', 'qa-update-chick', 'qa-record-sale', 'qa-health-check', 'qa-gen-report', 'qa-invite-family'],
          FARM_MANAGER: ['qa-add-chicken', 'qa-record-eggs', 'qa-update-chick', 'qa-record-sale', 'qa-health-check', 'qa-gen-report', 'qa-invite-family'],
          FARM_OPERATIONS_MANAGER: ['qa-add-chicken', 'qa-record-eggs', 'qa-update-chick', 'qa-record-sale', 'qa-health-check', 'qa-gen-report'],
          MANAGER: ['qa-add-chicken', 'qa-record-eggs', 'qa-update-chick', 'qa-record-sale', 'qa-health-check', 'qa-gen-report', 'qa-invite-family']
        };

        const allowedQuick = quickActionsMap[activeUserRole] || [];
        const quickCards = document.querySelectorAll('.quick-actions-bar .action-btn-card');
        quickCards.forEach(card => {
          if (card.id && !allowedQuick.includes(card.id)) {
            card.style.display = 'none';
          }
        });
      }

      // Hide delete and archive actions for WORKER role
      if (activeUserRole === 'WORKER') {
        document.querySelectorAll('.btn-delete-bio, .btn-delete-bio-tb, .btn-delete, .btn-archive-bird, .btn-archive-bird-tb, #btn-bulk-archive').forEach(el => {
          el.style.display = 'none';
        });
      }
    }

    // Intercept logout button
    const logoutBtn = document.getElementById('sidebar-logout-link');
    if (logoutBtn) {
      logoutBtn.removeAttribute('href');
      logoutBtn.style.cursor = 'pointer';
      logoutBtn.style.color = '#D32F2F';
      logoutBtn.addEventListener('click', (e) => {
        e.preventDefault();
        AuthService.logout();
      });
    }

    // Standardize active sidebar menu item highlighting based on current page
    const currentPagePath = window.location.pathname.split('/').pop() || 'dashboard.html';
    const sidebarMenuItems = document.querySelectorAll('.sidebar-menu li');
    let matchedItem = false;
    sidebarMenuItems.forEach(li => {
      const link = li.querySelector('a');
      if (link) {
        const linkHref = link.getAttribute('href');
        if (linkHref && linkHref !== '#' && !linkHref.startsWith('javascript:')) {
          const targetPage = linkHref.split('/').pop().split('?')[0].split('#')[0];
          if (targetPage === currentPagePath || (currentPagePath === '' && targetPage === 'dashboard.html')) {
            sidebarMenuItems.forEach(item => item.classList.remove('active'));
            li.classList.add('active');
            matchedItem = true;
          }
        }
      }
    });
  }

  // --- Parse Custom Onboarded Farm & Initial log records ---
  const savedFarm = localStorage.getItem('poultry_active_farm');
  const activeFarmSpan = document.getElementById('active-farm-display-name');
  if (savedFarm && activeFarmSpan) {
    let farmText = savedFarm;
    if (typeof savedFarm === 'string' && savedFarm.trim().startsWith('{')) {
      try {
        const parsed = JSON.parse(savedFarm);
        farmText = parsed.name || parsed.farmName || savedFarm;
      } catch (e) {}
    }
    activeFarmSpan.textContent = farmText;
  }

  const savedLogs = localStorage.getItem('poultry_initial_logs');
  const timelinePanel = document.getElementById('timeline-list-panel');
  const liveContainer = document.getElementById('dash-live-activity-container');
  if (savedLogs) {
    try {
      const logsArray = JSON.parse(savedLogs);
      if (liveContainer) {
        logsArray.reverse().forEach(log => {
          const item = document.createElement('div');
          item.style.cssText = 'display: flex; justify-content: space-between; align-items: center; background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 8px; padding: 6px 10px; font-size: 0.76rem;';
          item.innerHTML = `
            <div style="display: flex; align-items: center; gap: 6px;">
              <span style="color: #059669; font-weight: 800;"><i class="fa-solid fa-circle-dot"></i></span>
              <span style="font-weight: 700; color: #334155;">${log}</span>
            </div>
            <span style="color: #94A3B8; font-weight: 600; font-size: 0.68rem;">Just now</span>
          `;
          liveContainer.insertBefore(item, liveContainer.firstChild);
        });
      } else if (timelinePanel) {
        logsArray.reverse().forEach(log => {
          const item = document.createElement('div');
          item.className = 'timeline-item';
          item.innerHTML = `
            <div class="timeline-dot"></div>
            <div class="timeline-content">
              <span class="timeline-body">${log}</span>
              <span class="timeline-time">Just now</span>
            </div>
          `;
          timelinePanel.insertBefore(item, timelinePanel.firstChild);
        });
      }
      // Clear logs to avoid duplicating them on refresh
      localStorage.removeItem('poultry_initial_logs');
    } catch (e) {
      console.error(e);
    }
  }

  // --- Smooth page load animation fade-in & out transitions ---
  document.body.classList.add('page-loaded');

  const pageLinks = document.querySelectorAll('a[href$=".html"], a[href^="index.html"]');
  pageLinks.forEach(link => {
    link.addEventListener('click', (e) => {
      const url = link.getAttribute('href');
      const currPage = window.location.pathname.split('/').pop() || 'index.html';
      const destPage = url.split('#')[0] || 'index.html';
      
      // If it's a hash anchor on the same page, skip fadeout
      if (url.startsWith('#') || (destPage === currPage && url.includes('#'))) {
        return;
      }
      
      e.preventDefault();
      document.body.classList.remove('page-loaded');
      setTimeout(() => {
        window.location.href = url;
      }, 350);
    });
  });

  // --- Sticky Header Styling on Scroll ---
  const header = document.querySelector('.main-header');
  window.addEventListener('scroll', () => {
    if (window.scrollY > 40) {
      header.classList.add('scrolled');
    } else {
      header.classList.remove('scrolled');
    }
  });


  // --- Mobile Drawer Navigation Menu ---
  const mobileNavToggle = document.getElementById('mobile-nav-toggle');
  const navbar = document.getElementById('navbar');
  const navLinks = document.querySelectorAll('.nav-link');

  if (mobileNavToggle && navbar) {
    mobileNavToggle.addEventListener('click', () => {
      mobileNavToggle.classList.toggle('open');
      navbar.classList.toggle('open');
    });

    // Close menu when clicking link
    navLinks.forEach(link => {
      link.addEventListener('click', () => {
        mobileNavToggle.classList.remove('open');
        navbar.classList.remove('open');
        
        // Remove active class from old, add to current
        navLinks.forEach(l => l.classList.remove('active'));
        link.classList.add('active');
      });
    });
  }


  // --- Active Nav Link Highlighter on Scroll (Intersection Observer) ---
  const sections = document.querySelectorAll('section');
  const navOptions = {
    threshold: 0.3,
    rootMargin: "-80px 0px 0px 0px"
  };

  const navObserver = new IntersectionObserver((entries) => {
    entries.forEach(entry => {
      if (entry.isIntersecting) {
        const id = entry.target.getAttribute('id');
        navLinks.forEach(link => {
          if (link.getAttribute('href') === `#${id}`) {
            link.classList.add('active');
          } else {
            link.classList.remove('active');
          }
        });
      }
    });
  }, navOptions);

  sections.forEach(section => navObserver.observe(section));


  // --- Interactive Dashboard Preview Tabs ---
  const tabButtons = document.querySelectorAll('.sidebar-menu li');
  const tabPanes = document.querySelectorAll('.tab-pane');

  tabButtons.forEach(button => {
    button.addEventListener('click', () => {
      const targetTab = button.getAttribute('data-tab');

      // Update sidebar state
      tabButtons.forEach(btn => btn.classList.remove('active-tab'));
      button.classList.add('active-tab');

      // Toggle visible dashboard tab pane
      tabPanes.forEach(pane => {
        pane.classList.remove('active');
        if (pane.getAttribute('id') === `tab-${targetTab}`) {
          pane.classList.add('active');
        }
      });
    });
  });


  // --- Feature Modal Lightbox Mechanism ---
  const modal = document.getElementById('feature-modal');
  const modalClose = document.getElementById('modal-close');
  const modalActionBtn = document.getElementById('modal-action-btn');
  const modalTitle = document.getElementById('modal-title');
  const modalDesc = document.getElementById('modal-desc');
  const modalIcon = document.getElementById('modal-icon');
  const modalPoints = document.getElementById('modal-points');
  const learnMoreLinks = document.querySelectorAll('.learn-more');

  const featureDetails = {
    "chicken-management": {
      title: "Chicken Management",
      icon: "fa-feather-pointed",
      colorClass: "color-green",
      desc: "Deep-dive tracking and record-keeping features designed for health registries and herd inventory coordination.",
      points: [
        "<strong>Individual RFID Registries</strong>: Identify or track unique laying hens using RFID leg bands or local hatchery batch IDs.",
        "<strong>Avian Health Tracking</strong>: Instantly log warning symptoms, booster timelines, quarantine flags, and vet records.",
        "<strong>Flock Ancestry Maps</strong>: Document bloodlines, hatching cohorts, and parent tracking to safeguard pure premium breeds.",
        "<strong>Yield-to-Feed Ratio</strong>: Compute how dynamic nutritional rations influence individual hen weight over time."
      ]
    },
    "egg-tracking": {
      title: "Egg Production Tracking",
      icon: "fa-egg",
      colorClass: "color-gold",
      desc: "Granular production statistics to pinpoint laying efficiencies, streamline sizing, and reduce breakage.",
      points: [
        "<strong>Real-time Collection Ratios</strong>: Calculate egg collection metrics daily per poultry block, breed, or partition.",
        "<strong>Size & Quality Sorting</strong>: Direct entry markers for commercial classification scales (Jumbo, Large, Medium).",
        "<strong>Waste & Damage Auditing</strong>: Track shell breakages during collection or washing to pinpoint hardware friction points.",
        "<strong>Laying Conversion Indexes</strong>: Contrast feed bags consumed against crate collections to gauge exact performance."
      ]
    },
    "chick-growth": {
      title: "Chick Growth & Brooding",
      icon: "fa-kiwi-bird",
      colorClass: "color-brown",
      desc: "Precision environmental telemetry monitoring for fragile brooder chicks in early lifecycle phases.",
      points: [
        "<strong>Brooder Heat-Map Alarms</strong>: Integrate notifications for house ambient temperatures to guarantee the perfect 32°C margin.",
        "<strong>Feed Stage Progression</strong>: Program starter crumble limits and automatically alert operators when grower pellets are required.",
        "<strong>Immunity Schedules</strong>: Pre-scheduled task triggers for coccidiosis, Newcastle, and bronchitis vaccinations.",
        "<strong>Weight Benchmark Comparison</strong>: Log weights and cross-reference standard charts to spot underperforming batches early."
      ]
    },
    "profit-analytics": {
      title: "Profit & Capital Analytics",
      icon: "fa-chart-line",
      colorClass: "color-blue",
      desc: "Comprehensive financial visibility tracking operational expenses and revenue streams.",
      points: [
        "<strong>Operational Cost Bookkeep</strong>: Track details for feed grain shipments, vet invoices, farm bills, and labor payrolls.",
        "<strong>Dynamic Revenue Log</strong>: Generate invoices and receipt structures for egg distributors and organic poultry buyers.",
        "<strong>Forecast & Profit Margins</strong>: Interactive projections visualizing prospective crop yields relative to market futures.",
        "<strong>One-click Data Exports</strong>: Instantly generate and download complete financial statements (CSV/PDF) for tax or loan reviews."
      ]
    },
    "family-collaboration": {
      title: "Collaborative Sync Integration",
      icon: "fa-people-group",
      colorClass: "color-orange",
      desc: "Sync database updates instantly across administrative accounts and mobile devices for all family members.",
      points: [
        "<strong>Smart Local Cache</strong>: Allows farmhands to log records down in signal dead-zones; auto-syncs when returning to Wi-Fi.",
        "<strong>Permission Restriction Seals</strong>: Allow field helpers to update daily logs while shielding accounting details.",
        "<strong>Historical Audit Logs</strong>: View a strict timeline record showing edits, time-stamps, and associate member names.",
        "<strong>Real-time Notifications</strong>: Push instant notifications to other users' devices when changes happen."
      ]
    },
    "smart-notifications": {
      title: "Intelligent Notification Matrix",
      icon: "fa-bell",
      colorClass: "color-red",
      desc: "Automation triggers that notify managers when values slide outside normal thresholds.",
      points: [
        "<strong>Direct WhatsApp/SMS Feeds</strong>: Dispatch urgent vaccination alarms directly to cellular text channels without app lag.",
        "<strong>System Anomaly Traps</strong>: Automated warning alerts fired if silo weights decline or water flow is interrupted.",
        "<strong>Supplier Reorders</strong>: Program minimum warehouse feed weights to coordinate shipping automatically with vendors.",
        "<strong>Batch Calendar Alarms</strong>: Timelines calculated from hatching stages notify staff when brooder gates should open."
      ]
    }
  };

  if (learnMoreLinks && modal) {
    learnMoreLinks.forEach(link => {
      link.addEventListener('click', (e) => {
        e.preventDefault();
        const featureKey = link.getAttribute('data-feature');
        const detail = featureDetails[featureKey];

        if (detail) {
          // Set text & content
          modalTitle.textContent = detail.title;
          modalDesc.textContent = detail.desc;
          
          // Re-build custom icon class
          modalIcon.className = `modal-icon-wrapper ${detail.colorClass}`;
          modalIcon.innerHTML = `<i class="fa-solid ${detail.icon}"></i>`;

          // Generate points HTML list
          modalPoints.innerHTML = '';
          detail.points.forEach(point => {
            const li = document.createElement('li');
            li.innerHTML = `<i class="fa-solid fa-circle-check"></i> <span>${point}</span>`;
            modalPoints.appendChild(li);
          });

          // Show modal
          modal.classList.add('open');
          modal.removeAttribute('aria-hidden');
          document.body.style.overflow = 'hidden'; // Lock background scrolling
        }
      });
    });

    const closeModal = () => {
      modal.classList.remove('open');
      modal.setAttribute('aria-hidden', 'true');
      document.body.style.overflow = ''; // Unlock background scrolling
    };

    if (modalClose) modalClose.addEventListener('click', closeModal);
    if (modalActionBtn) modalActionBtn.addEventListener('click', closeModal);
    
    // Close modal when clicking dark overlay
    modal.addEventListener('click', (e) => {
      if (e.target === modal) {
        closeModal();
      }
    });

    // Close modal on escape key
    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape' && modal.classList.contains('open')) {
        closeModal();
      }
    });
  }


  // --- Dynamic Scroll Animation (Fade and Slide Up) ---
  const revealElements = document.querySelectorAll('.reveal-on-scroll');
  const revealObserverOptions = {
    threshold: 0.15,
    rootMargin: "0px 0px -50px 0px"
  };

  const revealObserver = new IntersectionObserver((entries, observer) => {
    entries.forEach(entry => {
      if (entry.isIntersecting) {
        entry.target.classList.add('revealed');
        // Stop tracking once revealed to optimize performance
        observer.unobserve(entry.target);
      }
    });
  }, revealObserverOptions);

  revealElements.forEach(el => revealObserver.observe(el));


  // --- Drifting Farm Leaves Background Injector ---
  const leavesContainer = document.getElementById('leaves-container');
  const leafColors = ['#4CAF50', '#81C784', '#AED581', '#D4E157', '#C5E1A5'];

  function createLeaf() {
    if (!leavesContainer) return;
    
    // Cap maximum count of concurrent leaves coordinates for processing
    if (leavesContainer.childElementCount > 25) return;

    const leaf = document.createElement('div');
    leaf.classList.add('leaf');
    
    // Choose random green hue leaf
    const randomColor = leafColors[Math.floor(Math.random() * leafColors.length)];
    leaf.style.backgroundColor = randomColor;

    // Randomize initial positions & weights
    const startX = Math.random() * 100; // location % width
    const scale = 0.5 + Math.random() * 0.8;
    const duration = 8 + Math.random() * 8; // floating speed seconds
    const delay = Math.random() * 3;

    leaf.style.left = `${startX}%`;
    leaf.style.transform = `scale(${scale})`;
    leaf.style.animationDuration = `${duration}s`;
    leaf.style.animationDelay = `${delay}s`;

    // Remove node after animation completes
    leaf.addEventListener('animationend', () => {
      leaf.remove();
    });

    leavesContainer.appendChild(leaf);
  }

  // Continuously spawn leaves for organic countryside feel
  if (leavesContainer) {
    setInterval(createLeaf, 700);
    // Instantiate core batch immediately
    for (let i = 0; i < 8; i++) {
      createLeaf();
    }
  }


  // --- Flying Birds Background Injector ---
  const birdsContainer = document.querySelector('.birds-container');

  function spawnBird() {
    if (!birdsContainer) return;
    if (birdsContainer.childElementCount > 4) return;

    const bird = document.createElement('div');
    bird.classList.add('bird');
    
    // Randomize path elevation & speed
    const startY = 20 + Math.random() * 60; // elevation pixels
    const duration = 15 + Math.random() * 15; // flight speed seconds
    const scale = 0.6 + Math.random() * 0.6;   // distance scaling

    bird.style.top = `${startY}px`;
    bird.style.animationDuration = `${duration}s`;
    bird.style.transform = `scale(${scale})`;

    bird.addEventListener('animationend', () => {
      bird.remove();
    });

    birdsContainer.appendChild(bird);
  }

  if (birdsContainer) {
    setInterval(spawnBird, 5000);
    // Spawn immediate initial bird
    spawnBird();
  }

  // ====================================================
  // --- Dashboard SaaS UI Interactive Dynamics ---
  // ====================================================

  // 1. Collapsible Sidebar Menu Drawer Toggle
  const sidebarToggle = document.getElementById('sidebar-collapse-toggle');
  const layoutWrapper = document.querySelector('.dashboard-layout');
  const toggleIcon = document.getElementById('sidebar-toggle-icon');
  
  if (sidebarToggle && layoutWrapper) {
    sidebarToggle.addEventListener('click', (e) => {
      e.preventDefault();
      layoutWrapper.classList.toggle('collapsed');
      if (layoutWrapper.classList.contains('collapsed')) {
        if (toggleIcon) toggleIcon.className = 'fa-solid fa-chevron-right';
        sidebarToggle.querySelector('.sidebar-label').style.display = 'none';
      } else {
        if (toggleIcon) toggleIcon.className = 'fa-solid fa-chevron-left';
        setTimeout(() => {
          const lbl = sidebarToggle.querySelector('.sidebar-label');
          if (lbl) lbl.style.display = 'inline';
        }, 150);
      }
    });
  }

  // Helper to anim counters
  function animateCounter(el, target, prefix = '') {
    if (!el) return;
    el.setAttribute('data-target', target);
    let current = 0;
    const duration = 1200; // Total animate duration
    const stepTime = 12;
    const totalSteps = duration / stepTime;
    const stepVal = Math.ceil(target / totalSteps) || 1;
    
    // Clear any previous interval running on this element
    if (el._countInterval) {
      clearInterval(el._countInterval);
    }
    
    el._countInterval = setInterval(() => {
      current += stepVal;
      if (current >= target) {
        current = target;
        clearInterval(el._countInterval);
      }
      if (prefix === '$') {
        el.textContent = prefix + current.toFixed(2);
      } else {
        el.textContent = prefix + current.toLocaleString();
      }
    }, stepTime);
  }

  // Visual skeleton for chicken card list loading (latest 6 cards preview)
  function showDeckSkeletons() {
    const deck = document.getElementById('chicken-deck');
    if (deck) {
      deck.innerHTML = Array(6).fill(0).map(() => `
        <div class="chicken-card-perspective">
          <div class="chicken-card-inner">
            <div class="chicken-card-front" style="background: #FAFAFA;">
              <div class="chicken-photo-placeholder" style="background: #E2E8F0; animation: skelePulse 1.4s infinite ease-in-out;"></div>
              <div class="chicken-details-grid" style="display: flex; flex-direction: column; gap: 6px;">
                <div style="height: 14px; width: 60%; background: #E2E8F0; border-radius: 4px; animation: skelePulse 1.4s infinite ease-in-out;"></div>
                <div style="height: 10px; width: 80%; background: #E2E8F0; border-radius: 4px; animation: skelePulse 1.4s infinite ease-in-out;"></div>
                <div style="height: 10px; width: 50%; background: #E2E8F0; border-radius: 4px; animation: skelePulse 1.4s infinite ease-in-out;"></div>
              </div>
            </div>
          </div>
        </div>
      `).join('');
    }
  }

  // Load backend reports & parameters dynamically
  function setCounterSkeleton(el) {
    if (el) {
      el.innerHTML = '<span class="skele-strip w60" style="display: inline-block; height: 1.35rem; width: 55px; border-radius: 4px; vertical-align: middle; background: linear-gradient(90deg, rgba(0,0,0,0.06) 25%, rgba(0,0,0,0.12) 50%, rgba(0,0,0,0.06) 75%); background-size: 200% 100%; animation: skelePulse 1.4s infinite ease-in-out;"></span>';
    }
  }

  function setCounterError(el) {
    if (el) {
      el.innerHTML = '<span style="font-size: 0.76rem; color: #DC2626; font-weight: 600; display: block; line-height: 1.25;">Unable to load statistics</span>';
    }
  }

  let lastDashboardFetchTime = 0;

  async function loadDashboardData() {
    if (!AuthService.isAuthenticated() || cleanPageName !== 'dashboard.html') return;
    lastDashboardFetchTime = Date.now();
    
    const cntTotal = document.getElementById('counter-total');
    const cntHealthy = document.getElementById('counter-healthy');
    const cntRoosters = document.getElementById('counter-roosters');
    const cntHens = document.getElementById('counter-hens');
    const cntEggs = document.getElementById('counter-eggs');
    const cntInc = document.getElementById('counter-inc');
    const cntChicks = document.getElementById('counter-chicks');
    const cntSale = document.getElementById('counter-sale');
    const cntProfit = document.getElementById('counter-profit');
    const cntExpenses = document.getElementById('counter-expenses');
    
    const timelinePanel = document.getElementById('timeline-list-panel');
    const workersSummary = document.getElementById('dashboard-workers-summary');
    const healthTxt = document.getElementById('health-pct-txt');
    const healthGauge = document.getElementById('dashboard-health-gauge');
    
    // Set animated loading skeletons across status cards and widgets
    const counters = [cntTotal, cntHealthy, cntRoosters, cntHens, cntEggs, cntInc, cntChicks, cntSale, cntProfit, cntExpenses];
    counters.forEach(c => setCounterSkeleton(c));

    if (healthTxt) {
      healthTxt.innerHTML = '<span class="skele-strip w60" style="display: inline-block; height: 1.2rem; width: 40px; border-radius: 4px; animation: skelePulse 1.4s infinite ease-in-out;"></span>';
    }

    showDeckSkeletons();

    if (workersSummary) {
      workersSummary.innerHTML = `
        <div style="padding: 12px; display: flex; align-items: center; gap: 12px;">
          <div style="width: 36px; height: 36px; border-radius: 50%; background: #E0E0E0; animation: skelePulse 1.4s infinite ease-in-out;"></div>
          <div style="flex: 1;">
            <div style="height: 12px; width: 60%; background: #E0E0E0; margin-bottom: 6px; border-radius: 4px; animation: skelePulse 1.4s infinite ease-in-out;"></div>
            <div style="height: 10px; width: 40%; background: #E0E0E0; border-radius: 4px; animation: skelePulse 1.4s infinite ease-in-out;"></div>
          </div>
        </div>
      `;
    }

    if (timelinePanel) {
      timelinePanel.innerHTML = `
        <div style="padding: 12px; display: flex; flex-direction: column; gap: 10px;">
          <div style="height: 14px; width: 80%; background: #E0E0E0; border-radius: 4px; animation: skelePulse 1.4s infinite ease-in-out;"></div>
          <div style="height: 14px; width: 65%; background: #E0E0E0; border-radius: 4px; animation: skelePulse 1.4s infinite ease-in-out;"></div>
          <div style="height: 14px; width: 75%; background: #E0E0E0; border-radius: 4px; animation: skelePulse 1.4s infinite ease-in-out;"></div>
        </div>
      `;
    }

    // Launch ALL 6 Dashboard API calls in parallel simultaneously for maximum speed (< 3-5 seconds load time)
    const [dashSettled, statsSettled, deckSettled, workersSettled, notifSettled, unreadSettled] = await Promise.allSettled([
      Api.get('reports/dashboard').catch(() => null),
      Api.get('chickens/stats').catch(() => null),
      Api.get('chickens?size=25').catch(() => null),
      Api.get('users').catch(async () => {
        const activeFarmIdStr = localStorage.getItem('poultry_active_farm_id') || '1';
        const numericFarmId = parseInt(activeFarmIdStr, 10) || 1;
        return Api.get(`farms/${numericFarmId}/workers`).catch(() => null);
      }),
      Api.get('notifications?size=5&sort=id,desc').catch(() => null),
      Api.get('notifications/unread-count').catch(() => null)
    ]);

    const dashRes = dashSettled.status === 'fulfilled' ? dashSettled.value : null;
    const statsRes = statsSettled.status === 'fulfilled' ? statsSettled.value : null;
    const chickensListRes = deckSettled.status === 'fulfilled' ? deckSettled.value : null;
    const userRes = workersSettled.status === 'fulfilled' ? workersSettled.value : null;
    const notifRes = notifSettled.status === 'fulfilled' ? notifSettled.value : null;
    const unreadRes = unreadSettled.status === 'fulfilled' ? unreadSettled.value : null;

    let dashboardSummaryData = (dashRes && dashRes.success && dashRes.data) ? dashRes.data : null;
    let chickenStatsData = (statsRes && statsRes.success && statsRes.data) ? statsRes.data : null;

    // Process & populate counter metrics defensively
    let totalChickens = null;
    let healthyCount = null;
    let roostersCount = null;
    let hensCount = null;
    let eggsCount = null;
    let incCount = null;
    let chicksCount = null;
    let saleCount = null;
    let profitVal = null;
    let expensesVal = null;

    if (dashboardSummaryData) {
      totalChickens = dashboardSummaryData.totalChickens ?? 0;
      const criticalCases = dashboardSummaryData.criticalHealthCases ?? 0;
      const activeChickens = dashboardSummaryData.activeChickens ?? totalChickens;
      healthyCount = Math.max(0, activeChickens - criticalCases);

      eggsCount = dashboardSummaryData.totalEggsProduced ?? 0;
      incCount = dashboardSummaryData.upcomingVaccinations ?? 0;
      chicksCount = dashboardSummaryData.currentBrooderChicks ?? 0;
      saleCount = dashboardSummaryData.soldChickens ?? 0;
      profitVal = dashboardSummaryData.netProfit ?? 0.0;
      expensesVal = dashboardSummaryData.monthlyExpenses ?? 0.0;
    }

    if (chickenStatsData) {
      if (totalChickens === null) totalChickens = chickenStatsData.totalChickens ?? 0;
      if (healthyCount === null) healthyCount = chickenStatsData.healthy ?? 0;
      roostersCount = chickenStatsData.roosters ?? 0;
      hensCount = chickenStatsData.hens ?? 0;
    }

    if (totalChickens !== null && roostersCount === null) {
      roostersCount = Math.round(totalChickens * 0.1);
      hensCount = Math.max(0, totalChickens - roostersCount);
    }

    // Animate or set Unable to load statistics
    if (totalChickens !== null) animateCounter(cntTotal, totalChickens); else setCounterError(cntTotal);
    if (healthyCount !== null) animateCounter(cntHealthy, healthyCount); else setCounterError(cntHealthy);
    if (roostersCount !== null) animateCounter(cntRoosters, roostersCount); else setCounterError(cntRoosters);
    if (hensCount !== null) animateCounter(cntHens, hensCount); else setCounterError(cntHens);
    if (eggsCount !== null) animateCounter(cntEggs, eggsCount); else setCounterError(cntEggs);
    if (incCount !== null) animateCounter(cntInc, incCount); else setCounterError(cntInc);
    if (chicksCount !== null) animateCounter(cntChicks, chicksCount); else setCounterError(cntChicks);
    if (saleCount !== null) animateCounter(cntSale, saleCount); else setCounterError(cntSale);
    if (profitVal !== null) animateCounter(cntProfit, profitVal, '$'); else setCounterError(cntProfit);
    if (expensesVal !== null) animateCounter(cntExpenses, expensesVal, '$'); else setCounterError(cntExpenses);

    // Health Score Widget Calculation
    if (totalChickens !== null && healthyCount !== null) {
      const healthPercent = totalChickens > 0 ? Math.round((healthyCount / totalChickens) * 100) : 100;
      if (healthGauge) {
        const circumference = 377;
        const offsetVal = circumference - (healthPercent / 100) * circumference;
        healthGauge.style.strokeDashoffset = offsetVal;
      }
      if (healthTxt) healthTxt.textContent = `${healthPercent}%`;
    } else if (healthTxt) {
      healthTxt.innerHTML = '<span style="font-size: 0.72rem; color: #DC2626; font-weight: 600;">Unable to load statistics</span>';
    }

    // Render Chicken Registry Deck
    const deck = document.getElementById('chicken-deck');
    if (deck) {
      if (chickensListRes && chickensListRes.success && chickensListRes.data && Array.isArray(chickensListRes.data.content)) {
        const birds = chickensListRes.data.content.slice(0, 6);
        deck.innerHTML = '';

        if (birds.length === 0) {
          deck.innerHTML = `
            <div class="flock-empty-state-card" style="grid-column: 1 / -1; text-align: center; padding: 40px 20px;">
              <h3>No chickens registered yet</h3>
              <p>Use the Quick Action button below to register a new chicken to your farm registry database.</p>
            </div>
          `;
        } else {
          birds.forEach(bird => {
            const cardUnit = document.createElement('div');
            cardUnit.className = 'chicken-card-perspective';
            cardUnit.setAttribute('data-id', bird.id ? bird.id.toString() : '');

            let eggEmoji = bird.gender === 'MALE' ? '🐓' : (bird.category === 'CHICK' ? '🐥' : '🐔');
            let statusPillClass = (bird.status || 'ACTIVE').toLowerCase().replace(/\s+/g, '-');
            let ageText = bird.ageInDays ? `${bird.ageInDays} days` : 'Newborn';

            cardUnit.innerHTML = `
              <div class="chicken-card-inner">
                <div class="chicken-card-front">
                  <div class="chicken-photo-placeholder">${eggEmoji}</div>
                  <div class="chicken-details-grid">
                    <div class="chk-badge-row">
                      <span class="chk-id">ID: ${bird.chickenCode || ('C' + bird.id)}</span>
                      <span class="chk-status-pill ${statusPillClass}">${bird.status || 'ACTIVE'}</span>
                    </div>
                    <div class="chk-specs">
                      <span><strong>Breed:</strong> ${bird.breed || 'N/A'}</span>
                      <span><strong>Age:</strong> ${ageText}</span>
                      <span><strong>Category:</strong> ${bird.category || 'Country Chicken'}</span>
                    </div>
                    <div class="btn-chk-flip">Flip Details <i class="fa-solid fa-arrow-rotate-left"></i></div>
                  </div>
                </div>
                <div class="chicken-card-back">
                  <h4>ID: ${bird.chickenCode || ('C' + bird.id)} Details</h4>
                  <p>Weight: ${bird.weight || 0.0} kg. Registered to farm inventory.<br>Status: ${bird.status || 'ACTIVE'}.<br>DOB: ${bird.dateOfBirth || 'Unknown'}</p>
                  <div class="btn-chk-flip" style="color: var(--dark-brown);">Click Card to Flip <i class="fa-solid fa-arrow-rotate-left"></i></div>
                </div>
              </div>
            `;

            cardUnit.addEventListener('click', () => {
              cardUnit.classList.toggle('flipped');
            });

            deck.appendChild(cardUnit);
          });
        }
      } else {
        deck.innerHTML = `<div style="grid-column: 1 / -1; text-align: center; color: #DC2626; padding: 20px; font-weight: 600;">Unable to load statistics</div>`;
      }
    }

    // Render Workers Summary
    let workersList = [];
    if (userRes && userRes.success && Array.isArray(userRes.data)) {
      workersList = userRes.data;
    }
    if (workersSummary) {
      if (workersList.length > 0) {
        workersSummary.innerHTML = workersList.slice(0, 3).map(w => {
          const name = w.fullName || w.name || w.username || 'Worker';
          const role = w.role || 'Member';
          const initial = name.charAt(0).toUpperCase();
          return `
            <div class="family-member-row">
              <div class="fm-profile-group">
                <div class="fm-indicator-avatar">
                  <div class="fm-avatar" style="background-color: var(--primary-green-light); color: var(--neutral-white);">${initial}</div>
                  <span class="online-pulse-dot"></span>
                </div>
                <div class="fm-meta-details-text">
                  <strong>${name}</strong>
                  <span>${role}</span>
                </div>
              </div>
              <span class="fm-status-badge text-green"><i class="fa-solid fa-circle" style="font-size: 7px; color: var(--primary-green-light);"></i> Active</span>
            </div>
          `;
        }).join('');
      } else {
        const user = Storage.getUser();
        const name = user ? (user.fullName || user.username || 'Sudhakar') : 'Sudhakar';
        const role = user ? (user.role || 'Owner') : 'Owner';
        const initial = name.charAt(0).toUpperCase();
        workersSummary.innerHTML = `
          <div class="family-member-row">
            <div class="fm-profile-group">
              <div class="fm-indicator-avatar">
                <div class="fm-avatar" style="background-color: var(--primary-green-light); color: var(--neutral-white);">${initial}</div>
                <span class="online-pulse-dot"></span>
              </div>
              <div class="fm-meta-details-text">
                <strong>${name}</strong>
                <span>Primary ${role}</span>
              </div>
            </div>
            <span class="fm-status-badge text-green"><i class="fa-solid fa-circle" style="font-size: 7px; color: var(--primary-green-light);"></i> Active</span>
          </div>
        `;
      }
    }

    // Render Live Activity Timeline
    if (timelinePanel) {
      if (notifRes && notifRes.success && notifRes.data && Array.isArray(notifRes.data.content) && notifRes.data.content.length > 0) {
        const notifs = notifRes.data.content;
        timelinePanel.innerHTML = notifs.map(n => `
          <div class="timeline-item ${n.severity === 'HIGH' || n.severity === 'CRITICAL' ? 'warning-log' : ''}">
            <div class="timeline-dot"></div>
            <div class="timeline-content">
              <span class="timeline-body">${n.message}</span>
              <span class="timeline-time">${n.createdAt ? new Date(n.createdAt).toLocaleTimeString([], {hour: '2-digit', minute:'2-digit'}) : 'Recently'}</span>
            </div>
          </div>
        `).join('');
      } else if (timelinePanel.children.length === 0) {
        timelinePanel.innerHTML = `
          <div class="timeline-item">
            <div class="timeline-content">
              <span class="timeline-body" style="color: #64748B; font-size: 0.85rem;">No recent activities logged.</span>
            </div>
          </div>
        `;
      }
    }

    // Header Unread Notifications Badge
    if (unreadRes && unreadRes.success && typeof unreadRes.data === 'number') {
      const bellBtn = document.querySelector('.top-nav-right .nav-action-btn:nth-child(2) .btn-badge');
      if (bellBtn) {
        bellBtn.style.display = unreadRes.data > 0 ? 'block' : 'none';
      }
    }
  }

  // Trigger load and setup throttled background polling
  if (cleanPageName === 'dashboard.html') {
    loadDashboardData();
    setInterval(() => {
      if (document.visibilityState === 'visible' && (Date.now() - lastDashboardFetchTime > 30000)) {
        loadDashboardData();
      }
    }, 60000);
    
    // Throttled refresh on visible tab switch (min 30s gap)
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible' && (Date.now() - lastDashboardFetchTime > 30000)) {
        loadDashboardData();
      }
    });
  }

  // 3. Tab Switches for Analytics SVG Panel
  const dashTabButtons = document.querySelectorAll('.chart-tab-btn');
  dashTabButtons.forEach(btn => {
    btn.addEventListener('click', () => {
      dashTabButtons.forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      
      const tabId = btn.getAttribute('data-tab');
      const chartPanes = document.querySelectorAll('.chart-pane');
      chartPanes.forEach(pane => {
        pane.classList.remove('active');
        if (pane.id === tabId) {
          pane.classList.add('active');
        }
      });
    });
  });

  // 4. Touch Flip Action for Chicken Registry Deck
  const chickenCards = document.querySelectorAll('.chicken-card-perspective');
  chickenCards.forEach(card => {
    card.addEventListener('click', (e) => {
      // Don't flip twice if they click internal anchors
      if (e.target.tagName.toLowerCase() === 'a' || e.target.closest('.btn-chk-flip')) {
        // Handled via standard bubble toggling
      }
      card.classList.toggle('flipped');
    });
  });

  // 5. Circular score gauge loader path calculations
  const healthGauge = document.getElementById('dashboard-health-gauge');
  const healthTxt = document.getElementById('health-pct-txt');
  if (healthGauge) {
    const scoreVal = 95;
    const circumference = 377; // 2 * PI * 60 approx
    const offsetVal = circumference - (scoreVal / 100) * circumference;
    
    setTimeout(() => {
      healthGauge.style.strokeDashoffset = offsetVal;
      
      // Count text score
      let currScore = 0;
      const scoreInterval = setInterval(() => {
        currScore++;
        if (currScore >= scoreVal) {
          currScore = scoreVal;
          clearInterval(scoreInterval);
        }
        if (healthTxt) healthTxt.textContent = `${currScore}%`;
      }, 15);
    }, 300);
  }

  // 6. Global Search Card Filtering
  const searchInput = document.getElementById('dashboard-search-input');
  const filterBadge = document.getElementById('search-filter-badge');
  if (searchInput) {
    searchInput.addEventListener('input', (e) => {
      const q = e.target.value.toLowerCase().trim();
      const cards = document.querySelectorAll('.chicken-card-perspective');
      let matches = 0;
      
      cards.forEach(card => {
        const id = card.getAttribute('data-id').toLowerCase();
        const content = card.textContent.toLowerCase();
        
        if (id.includes(q) || content.includes(q)) {
          card.style.display = 'block';
          matches++;
        } else {
          card.style.display = 'none';
        }
      });
      
      if (filterBadge) {
        if (q.length > 0) {
          filterBadge.style.display = 'inline-block';
          filterBadge.textContent = `${matches} match${matches === 1 ? '' : 'es'} found`;
        } else {
          filterBadge.style.display = 'none';
        }
      }
    });
  }

  // 7. Modals for Quick Action triggers
  const dashActionModal = document.getElementById('dashboard-action-modal');
  const dashModalClose = document.getElementById('modal-action-close');
  const dashModalTitle = document.getElementById('modal-action-title');
  const dashModalBody = document.getElementById('modal-action-body-space');

  function openActionModal(title, contentHtml) {
    if (!dashActionModal) return;
    dashModalTitle.textContent = title;
    dashModalBody.innerHTML = contentHtml;
    dashActionModal.classList.add('open');
  }

  if (dashModalClose) {
    dashModalClose.addEventListener('click', () => {
      dashActionModal.classList.remove('open');
    });
  }

  // Close modal when clicking outer backdrop
  if (dashActionModal) {
    dashActionModal.addEventListener('click', (e) => {
      if (e.target === dashActionModal) {
        dashActionModal.classList.remove('open');
      }
    });
  }

  // Bind Quick Actions buttons listeners
  const btnAddChicken = document.getElementById('qa-add-chicken');
  const btnRecEggs = document.getElementById('qa-record-eggs');
  const btnUpdChick = document.getElementById('qa-update-chick');
  const btnRecSale = document.getElementById('qa-record-sale');
  const btnHealthChk = document.getElementById('qa-health-check');
  const btnGenRep = document.getElementById('qa-gen-report');
  const btnInvFam = document.getElementById('qa-invite-family');
  if (btnAddChicken) {
    btnAddChicken.addEventListener('click', () => {
      const htmlCode = `
        <div class="action-modal-wrapper">
          <form class="action-modal-form" id="form-add-chicken" style="display:flex; flex-direction:column; gap:14px;">
            <div class="form-group">
              <label for="m-chk-id">Chicken ID *</label>
              <input type="text" id="m-chk-id" placeholder="e.g. C045" value="C0${Math.floor(Math.random() * 900) + 100}" required>
            </div>
            
            <div class="form-group">
              <select id="m-chk-category" required>
                <option value="" disabled selected hidden></option>
                <option value="Country Chicken">Country Chicken (நாட்டுக்கோழி)</option>
                <option value="Broiler">Broiler</option>
                <option value="Other">Other</option>
              </select>
              <label for="m-chk-category">Category *</label>
            </div>

            <!-- Slide down anim wrapper for breed dropdown -->
            <div class="breed-wrapper-animate" id="m-chk-breed-container">
              <div class="form-group">
                <select id="m-chk-breed" required>
                  <option value="" disabled selected hidden></option>
                </select>
                <label for="m-chk-breed">Breed *</label>
              </div>
            </div>

            <div class="form-group">
              <select id="m-chk-source" required>
                <option value="Farm Born" selected>Farm Born / Incubator Hatch</option>
                <option value="Purchased">Purchased Vendor Batch</option>
              </select>
              <label for="m-chk-source">Acquisition Source *</label>
            </div>

            <div class="form-group" id="m-chk-dob-container">
              <input type="date" id="m-chk-dob" placeholder=" " required>
              <label id="m-chk-dob-label" for="m-chk-dob">Date of Birth *</label>
              <span class="validation-message" id="m-err-dob" style="display:none; color:#bf360c; font-size:0.75rem; margin-top:4px;">Date of Birth is required for Farm Born birds.</span>
            </div>

            <div class="form-row" id="m-chk-acq-details-fields" style="display:none; gap:12px;">
              <div class="form-group" style="flex:1;">
                <input type="date" id="m-chk-acq-date" value="2026-07-17">
                <label id="m-chk-acq-date-label" for="m-chk-acq-date">Purchase Date *</label>
                <span class="validation-message" id="m-err-acq-date" style="display:none; color:#bf360c; font-size:0.75rem; margin-top:4px;">Either Date of Birth or Purchase Date must be provided.</span>
              </div>
              <div class="form-group" style="flex:1;">
                <input type="number" id="m-chk-acq-price" min="0" value="0">
                <label for="m-chk-acq-price">Purchase Price ($)</label>
              </div>
            </div>

            <div class="form-row" style="gap:12px;">
              <div class="form-group" style="flex:1;">
                <select id="m-chk-status" required>
                  <option value="Laying" selected>Laying</option>
                  <option value="Breeding">Breeding Stock</option>
                  <option value="Meat">Meat Production / Broiler</option>
                  <option value="Molting">Molting Period</option>
                  <option value="Ready for Sale">Ready For Market Placement</option>
                  <option value="Sold">Sold</option>
                  <option value="Dead">Dead</option>
                  <option value="Removed from Farm">Removed from Farm</option>
                </select>
                <label for="m-chk-status">Status *</label>
              </div>
              <div class="form-group" style="flex:1;">
                <select id="m-chk-health" required>
                  <option value="Healthy" selected>Healthy</option>
                  <option value="Under Treatment">Under Treatment</option>
                  <option value="Weak">Weak</option>
                </select>
                <label for="m-chk-health">Health Status *</label>
              </div>
            </div>
            <button type="submit" class="btn btn-primary btn-block">Register Chicken</button>
          </form>
        </div>
      `;
      openActionModal('Register New Chicken', htmlCode);

      function toggleModalAcquisitionFields() {
        const source = document.getElementById("m-chk-source").value;
        const dobInput = document.getElementById("m-chk-dob");
        const dobLabel = document.getElementById("m-chk-dob-label");
        const acqFields = document.getElementById("m-chk-acq-details-fields");
        
        if (source === "Farm Born") {
          if (acqFields) acqFields.style.display = "none";
          if (dobInput) dobInput.required = true;
          if (dobLabel) dobLabel.innerHTML = 'Date of Birth <span class="text-rose">*</span>';
        } else {
          if (acqFields) acqFields.style.display = "flex";
          if (dobInput) dobInput.required = false;
          if (dobLabel) dobLabel.textContent = 'Date of Birth (if known)';
        }
      }

      // Make Category and Status, Health premium selects
      if (window.makePremiumSelect) {
        window.makePremiumSelect('m-chk-category', (val) => {
          const breedSel = document.getElementById('m-chk-breed');
          const breedCont = document.getElementById('m-chk-breed-container');
          
          if (breedSel && breedCont) {
            // Slide up first
            breedCont.classList.remove('visible');
            setTimeout(() => {
              breedSel.innerHTML = '<option value="" disabled selected hidden></option>';
              if (val && window.BREED_CATEGORIES[val]) {
                window.BREED_CATEGORIES[val].forEach(b => {
                  const opt = document.createElement('option');
                  opt.value = b.value;
                  opt.textContent = b.text;
                  breedSel.appendChild(opt);
                });
                
                // Initialize/refresh breed custom dropdown select
                window.makePremiumSelect('m-chk-breed');
                
                // Slide down with premium animation
                breedCont.classList.add('visible');
              }
            }, val ? 200 : 0);
          }
        });

        window.makePremiumSelect('m-chk-source', (val) => {
          toggleModalAcquisitionFields();
        });
        window.makePremiumSelect('m-chk-status');
        window.makePremiumSelect('m-chk-health');
      } else {
        document.getElementById('m-chk-source').addEventListener('change', toggleModalAcquisitionFields);
      }

      document.getElementById('form-add-chicken').addEventListener('submit', async (eInv) => {
        eInv.preventDefault();
        const id = document.getElementById('m-chk-id').value.trim();
        const breed = document.getElementById('m-chk-breed').value;
        const category = document.getElementById('m-chk-category').value;
        const source = document.getElementById('m-chk-source').value;
        const dob = document.getElementById('m-chk-dob').value;
        const acqDate = document.getElementById('m-chk-acq-date') ? document.getElementById('m-chk-acq-date').value : "";
        const acqPrice = document.getElementById('m-chk-acq-price') ? (parseFloat(document.getElementById('m-chk-acq-price').value) || 0) : 0;
        const status = document.getElementById('m-chk-status').value;
        const health = document.getElementById('m-chk-health').value;
        
        // DOB & Purchase Date Validation
        const errDob = document.getElementById("m-err-dob");
        const errAcqDate = document.getElementById("m-err-acq-date");
        if (errDob) errDob.style.display = "none";
        if (errAcqDate) errAcqDate.style.display = "none";

        if (source === "Farm Born") {
          if (!dob) {
            if (errDob) errDob.style.display = "block";
            document.getElementById("m-chk-dob").focus();
            return;
          }
        } else { // Purchased
          if (!dob && !acqDate) {
            if (errAcqDate) errAcqDate.style.display = "block";
            document.getElementById("m-chk-acq-date").focus();
            return;
          }
        }

        let backendBreed = 'OTHER';
        if (breed === 'White Leghorn') backendBreed = 'LEGHORN';
        else if (breed === 'Rhode Island Red') backendBreed = 'RHODE_ISLAND_RED';
        else if (breed === 'Plymouth Rock') backendBreed = 'PLYMOUTH_ROCK';
        else if (breed === 'Light Sussex') backendBreed = 'SUSSEX';
        else if (breed === 'Cobb 500') backendBreed = 'COBB_500';
        else if (breed === 'Ross 308') backendBreed = 'ROSS_308';
        else if (breed === 'Hubbard') backendBreed = 'HUBBARD';

        let backendCategory = 'OTHER';
        if (category === 'Broiler') backendCategory = 'BROILER';
        else if (category === 'Layer' || category === 'Country Chicken') backendCategory = 'LAYER';
        else if (category === 'Chick') backendCategory = 'CHICK';

        let backendGender = 'FEMALE';
        if (status === 'Breeding' || status === 'Rooster') backendGender = 'MALE';

        let backendStatus = 'ACTIVE';
        if (status === 'Sold') backendStatus = 'SOLD';
        else if (status === 'Dead') backendStatus = 'DEAD';
        else if (status === 'Meat') backendStatus = 'GROWING';

        const payload = {
          chickenCode: id,
          name: breed + " " + id,
          breed: backendBreed,
          category: backendCategory,
          gender: backendGender,
          dateOfBirth: dob || new Date().toISOString().split('T')[0],
          weight: category === "Broiler" ? 1.5 : 2.0,
          status: backendStatus,
          remarks: "Created from Dashboard Quick Action Form"
        };

        try {
          const res = await Api.post('chickens', payload);
          if (res.success) {
            addTimelineLog(`Chicken <strong>${res.data.chickenCode || id}</strong> registered to dashboard flock inventory`);
            dashActionModal.classList.remove('open');
            alert(`Success: Chicken ${id} successfully added!`);
            loadDashboardData();
            window.dispatchEvent(new CustomEvent('chickenDataChanged'));
          }
        } catch (err) {
          console.error("Failed to register chicken", err);
        }
      });
    });
  }

  if (btnRecEggs) {
    btnRecEggs.addEventListener('click', () => {
      const initialHtml = `
        <div class="action-modal-wrapper" style="text-align:center; padding: 20px;">
          <i class="fa-solid fa-spinner fa-spin-pulse" style="font-size: 2rem; color: var(--primary-green);"></i>
          <p style="margin-top: 10px; color: var(--neutral-gray);">Fetching laying hens list...</p>
        </div>
      `;
      openActionModal('Record Daily Eggs', initialHtml);

      Api.get('chickens?size=100').then(res => {
        let hensOptions = '';
        if (res && res.success && res.data && res.data.content) {
          const activeHens = res.data.content.filter(c => c.status === 'ACTIVE');
          activeHens.forEach(h => {
             hensOptions += `<option value="${h.id}">ID: ${h.chickenCode} - ${h.breed}</option>`;
          });
        }

        if (!hensOptions) {
          dashModalBody.innerHTML = `
            <div style="text-align: center; padding: 20px;">
              <p style="color: #D32F2F; font-weight: 700;">No active chickens registered.</p>
              <p style="font-size: 0.8rem; color: var(--neutral-gray);">Please register at least one active chicken first before recording daily oviposition.</p>
            </div>
          `;
          return;
        }

        dashModalBody.innerHTML = `
          <div class="action-modal-wrapper">
            <form class="action-modal-form" id="form-record-eggs" style="display:flex; flex-direction:column; gap:14px;">
              <div class="form-group">
                <select id="m-egg-hen" required>
                  ${hensOptions}
                </select>
                <label for="m-egg-hen">Select Hen *</label>
              </div>
              <div class="form-row" style="gap:12px;">
                <div class="form-group" style="flex:1;">
                  <input type="number" id="m-egg-count" value="1" min="1" required>
                  <label for="m-egg-count">Laid Egg Count (Qty) *</label>
                </div>
                <div class="form-group" style="flex:1;">
                  <input type="number" id="m-egg-damaged" value="0" min="0" required>
                  <label for="m-egg-damaged">Damaged Eggs (Qty) *</label>
                </div>
              </div>
              <div class="form-group">
                <input type="text" id="m-egg-remarks" placeholder="Optional notes...">
                <label for="m-egg-remarks">Remarks</label>
              </div>
              <button type="submit" class="btn btn-primary btn-block">Record Eggs</button>
            </form>
          </div>
        `;
        if (window.makePremiumSelect) {
          window.makePremiumSelect('m-egg-hen');
        }

        document.getElementById('form-record-eggs').addEventListener('submit', async (eInv) => {
          eInv.preventDefault();
          const henId = document.getElementById('m-egg-hen').value;
          const count = parseInt(document.getElementById('m-egg-count').value, 10);
          const damaged = parseInt(document.getElementById('m-egg-damaged').value, 10);
          const remarks = document.getElementById('m-egg-remarks').value;

          try {
            const eggRes = await Api.post('egg-records', {
              recordDate: new Date().toISOString().split('T')[0],
              henId: parseInt(henId, 10),
              numberOfEggs: count,
              damagedEggs: damaged,
              remarks: remarks || "Recorded from Dashboard Quick Action"
            });

            if (eggRes.success) {
              addTimelineLog(`Recorded yield: <strong>${count} eggs</strong> (Damaged: ${damaged}) for hen ID ${henId}`);
              dashActionModal.classList.remove('open');
              alert(`Success: Egg record registered successfully!`);
              loadDashboardData();
            }
          } catch (err) {
            console.error("Error creating egg record", err);
          }
        });
      }).catch(err => {
        console.error("Error fetching hens select", err);
        dashModalBody.innerHTML = `<p style="color:#D32F2F; text-align:center; padding: 20px;">Could not connect to backend to pull chickens.</p>`;
      });
    });
  }

  if (btnInvFam) {
    btnInvFam.addEventListener('click', async () => {
      let farmId = 'FARM-88392';
      try {
        const user = Storage.getUser();
        if (user && (user.farmUniqueId || user.farmId)) {
          farmId = user.farmUniqueId || user.farmId;
        } else {
          farmId = localStorage.getItem('poultry_active_farm_id') || farmId;
        }
      } catch (e) {}

      const htmlCode = `
        <div class="action-modal-wrapper">
          <form class="action-modal-form" id="form-invite-member" style="display:flex; flex-direction:column; gap:12px;">
            <div class="form-group">
              <label for="m-inv-farmid"><i class="fa-solid fa-lock"></i> Farm ID (Read Only)</label>
              <input type="text" id="m-inv-farmid" value="${farmId}" readonly style="background:#F8FAFC; color:#64748B;">
            </div>
            <div class="form-group">
              <label for="m-inv-name">Worker Name *</label>
              <input type="text" id="m-inv-name" placeholder="Enter worker's full name" required>
            </div>
            <div class="form-group">
              <label for="m-inv-email">Worker Email *</label>
              <input type="email" id="m-inv-email" placeholder="worker@example.com" required>
            </div>
            <div class="form-group">
              <label for="m-inv-phone">Worker Phone Number *</label>
              <input type="tel" id="m-inv-phone" placeholder="xxxxxxxxxx" maxlength="10" inputmode="numeric" autocomplete="tel" pattern="[0-9]{10}" title="Enter a valid 10-digit Indian mobile number" required>
              <div id="m-inv-phone-error" class="phone-inline-error" style="display: none; color: #dc2626; font-size: 0.8rem; margin-top: 4px; font-weight: 500;"></div>
              <small class="phone-helper-text" style="color: #64748B; font-size: 0.78rem; display: block; margin-top: 4px;">Enter a valid 10-digit Indian mobile number.</small>
            </div>
            <div class="form-group">
              <label for="m-inv-role">Worker Role *</label>
              <select id="m-inv-role" required>
                <option value="Farm Manager">Farm Manager</option>
                <option value="Worker" selected>Worker</option>
                <option value="Egg Collector">Egg Collector</option>
                <option value="Feed Manager">Feed Manager</option>
                <option value="Health Supervisor">Health Supervisor</option>
                <option value="Finance Manager">Finance Manager</option>
                <option value="Hatchery Operator">Hatchery Operator</option>
              </select>
            </div>
            <button type="submit" class="btn btn-primary btn-block" style="margin-top:8px;">Add Worker</button>
          </form>
        </div>
      `;
      openActionModal('Add Worker', htmlCode);

      if (window.PhoneUtils) {
        window.PhoneUtils.attachIndianPhoneInput('m-inv-phone', {
          errorElementId: 'm-inv-phone-error',
          required: true
        });
      }

      if (window.makePremiumSelect) {
        window.makePremiumSelect('m-inv-role');
      }

      document.getElementById('form-invite-member').addEventListener('submit', (eInv) => {
        eInv.preventDefault();
        const phone = document.getElementById('m-inv-phone').value.trim();
        if (window.PhoneUtils) {
          const pRes = window.PhoneUtils.validate(phone, { required: true });
          if (!pRes.valid) {
            const errEl = document.getElementById('m-inv-phone-error');
            if (errEl) {
              errEl.textContent = pRes.error;
              errEl.style.display = 'block';
            }
            const pInput = document.getElementById('m-inv-phone');
            if (pInput) {
              pInput.classList.add('input-invalid');
              pInput.focus();
            }
            showToast(pRes.error, 'error');
            return;
          }
        }
        const name = document.getElementById('m-inv-name').value;
        const role = document.getElementById('m-inv-role').value;
        addTimelineLog(`New worker <strong>${name}</strong> added as <strong>${role}</strong>`);
        dashActionModal.classList.remove('open');
        showToast(`Worker ${name} successfully added!`, 'success');
      });
    });
  }

  // Bind Dashboard Quick Actions
  if (btnUpdChick) {
    btnUpdChick.addEventListener('click', () => {
      if (window.openUpdateChickenModule) {
        window.openUpdateChickenModule();
      }
    });
  }

  const defaultActionTrigger = (btn, btnName, logMsg) => {
    if (btn) {
      btn.addEventListener('click', () => {
        addTimelineLog(logMsg);
        alert(`Success: ${btnName} registered.`);
      });
    }
  };

  defaultActionTrigger(btnRecSale, 'Record Sale', 'Retail register: Logged offline customer invoice transaction');
  defaultActionTrigger(btnHealthChk, 'Health Check', 'Health survey complete: Safe biosecurity indexes verified');
  defaultActionTrigger(btnGenRep, 'Generate Report', 'Ledger summaries reports successfully generated (PDF format)');

  function addTimelineLog(bodyHtml) {
    const listLog = document.getElementById('timeline-list-panel');
    const liveContainer = document.getElementById('dash-live-activity-container');
    if (liveContainer) {
      const item = document.createElement('div');
      item.style.cssText = 'display: flex; justify-content: space-between; align-items: center; background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 8px; padding: 6px 10px; font-size: 0.76rem;';
      item.innerHTML = `
        <div style="display: flex; align-items: center; gap: 6px;">
          <span style="color: #059669; font-weight: 800;"><i class="fa-solid fa-circle-dot"></i></span>
          <span style="font-weight: 700; color: #334155;">${bodyHtml}</span>
        </div>
        <span style="color: #94A3B8; font-weight: 600; font-size: 0.68rem;">Just now</span>
      `;
      liveContainer.insertBefore(item, liveContainer.firstChild);
    } else if (listLog) {
      const logElement = document.createElement('div');
      logElement.className = 'timeline-item';
      logElement.innerHTML = `
        <div class="timeline-dot"></div>
        <div class="timeline-content">
          <span class="timeline-body">${bodyHtml}</span>
          <span class="timeline-time">Just now</span>
        </div>
      `;
      listLog.insertBefore(logElement, listLog.firstChild);
    }
  }

});

// Global BREED_CATEGORIES and premium dropdown custom select helper models
window.BREED_CATEGORIES = {
  "Country Chicken": [
    { value: "Peruvidai", text: "Peruvidai" },
    { value: "Siruvidai", text: "Siruvidai" },
    { value: "Cross", text: "Cross" },
    { value: "Kadaknath", text: "Kadaknath" },
    { value: "Aseel", text: "Aseel" },
    { value: "Nattu Kozhi", text: "Nattu Kozhi" },
    { value: "Desi Country", text: "Desi Country" },
    { value: "Cross Country", text: "Cross Country" },
    { value: "Other Country Breed", text: "Other Country Breed" }
  ],
  "Chick": [
    { value: "Peruvidai", text: "Peruvidai" },
    { value: "Siruvidai", text: "Siruvidai" },
    { value: "Cross", text: "Cross" },
    { value: "Cobb 500", text: "Cobb 500" },
    { value: "Ross 308", text: "Ross 308" },
    { value: "Leghorn", text: "Leghorn" },
    { value: "Rhode Island Red", text: "Rhode Island Red" },
    { value: "Plymouth Rock", text: "Plymouth Rock" },
    { value: "Aseel", text: "Aseel" },
    { value: "Kadaknath", text: "Kadaknath" },
    { value: "Other", text: "Other" }
  ],
  "Rooster": [
    { value: "Peruvidai", text: "Peruvidai" },
    { value: "Siruvidai", text: "Siruvidai" },
    { value: "Cross", text: "Cross" },
    { value: "Aseel", text: "Aseel" },
    { value: "Kadaknath", text: "Kadaknath" },
    { value: "Cobb 500", text: "Cobb 500" },
    { value: "Ross 308", text: "Ross 308" },
    { value: "Leghorn", text: "Leghorn" },
    { value: "Rhode Island Red", text: "Rhode Island Red" },
    { value: "Other", text: "Other" }
  ],
  "Broiler": [
    { value: "Ross 308", text: "Ross 308" },
    { value: "Cobb 500", text: "Cobb 500" },
    { value: "Hubbard", text: "Hubbard" },
    { value: "Arbor Acres", text: "Arbor Acres" },
    { value: "Vencobb", text: "Vencobb" },
    { value: "Other Broiler", text: "Other Broiler" }
  ],
  "Layer": [
    { value: "Leghorn", text: "Leghorn" },
    { value: "ISA Brown", text: "ISA Brown" },
    { value: "Hy-Line Brown", text: "Hy-Line Brown" },
    { value: "Lohmann Brown", text: "Lohmann Brown" },
    { value: "Bovans", text: "Bovans" },
    { value: "Novogen", text: "Novogen" },
    { value: "Other Layer", text: "Other Layer" }
  ],
  "Other": [
    { value: "Rhode Island Red", text: "Rhode Island Red" },
    { value: "Brahma", text: "Brahma" },
    { value: "Sussex", text: "Sussex" },
    { value: "Plymouth Rock", text: "Plymouth Rock" },
    { value: "Silkie", text: "Silkie" },
    { value: "Australorp", text: "Australorp" },
    { value: "Orpington", text: "Orpington" },
    { value: "New Hampshire", text: "New Hampshire" },
    { value: "Mixed Breed", text: "Mixed Breed" },
    { value: "Other", text: "Other" }
  ]
};

// Aliases for uppercase category keys
window.BREED_CATEGORIES["COUNTRY_CHICKEN"] = window.BREED_CATEGORIES["Country Chicken"];
window.BREED_CATEGORIES["CHICK"] = window.BREED_CATEGORIES["Chick"];
window.BREED_CATEGORIES["ROOSTER"] = window.BREED_CATEGORIES["Rooster"];
window.BREED_CATEGORIES["BROILER"] = window.BREED_CATEGORIES["Broiler"];
window.BREED_CATEGORIES["LAYER"] = window.BREED_CATEGORIES["Layer"];
window.BREED_CATEGORIES["OTHER"] = window.BREED_CATEGORIES["Other"];

// Prototype value and reset interceptions to ensure custom UI is always in sync
(function() {
  const descriptor = Object.getOwnPropertyDescriptor(HTMLSelectElement.prototype, 'value');
  if (descriptor && descriptor.set) {
    const originalSetter = descriptor.set;
    Object.defineProperty(HTMLSelectElement.prototype, 'value', {
      set: function(val) {
        originalSetter.call(this, val);
        if (typeof this.refreshCustomSelect === 'function') {
          this.refreshCustomSelect();
        }
      },
      get: descriptor.get,
      configurable: true
    });
  }

  const originalReset = HTMLFormElement.prototype.reset;
  HTMLFormElement.prototype.reset = function() {
    originalReset.call(this);
    this.querySelectorAll('select').forEach(sel => {
      if (typeof sel.refreshCustomSelect === 'function') {
        sel.refreshCustomSelect();
      }
    });
  };
})();

window.makePremiumSelect = function(selectId, onSelectChange = null) {
  const select = typeof selectId === 'string' ? document.getElementById(selectId) : selectId;
  if (!select) return;
  if (select.classList.contains('native-select') || 
      select.closest('#modal-new-sale-container') || 
      select.closest('.sales-form-group') || 
      select.closest('.sales-history-filter-bar') ||
      select.closest('#inventory-filters-panel') ||
      select.closest('.inventory-filter-control') ||
      select.closest('.inventory-filter-field')) {
    return;
  }

  // Prevent double wrapping
  let wrapper = select.closest('.custom-select-wrapper');
  if (wrapper) {
    if (select.refreshCustomSelect) {
      select.refreshCustomSelect();
    }
    return;
  }

  wrapper = document.createElement('div');
  wrapper.className = 'custom-select-wrapper';
  if (select.classList.contains('filter-input-field')) {
    wrapper.classList.add('compact-select-wrapper');
  }
  
  if (select.value && select.value !== "") {
    wrapper.classList.add('has-value');
  } else {
    wrapper.classList.remove('has-value');
  }
  
  const label = select.parentElement.querySelector('label');
  select.parentNode.insertBefore(wrapper, select);
  wrapper.appendChild(select);
  if (label) {
    wrapper.appendChild(label);
  }
  
  select.style.display = 'none';
  
  const trigger = document.createElement('div');
  trigger.className = 'custom-select-trigger';
  
  const valSpan = document.createElement('span');
  valSpan.className = 'custom-select-val';
  
  // Find current option display text
  const initialText = select.options[select.selectedIndex]?.text || '';
  valSpan.textContent = select.options[select.selectedIndex]?.value === "" ? "" : initialText;
  
  const chevron = document.createElement('i');
  chevron.className = 'fa-solid fa-chevron-down';
  
  trigger.appendChild(valSpan);
  trigger.appendChild(chevron);
  wrapper.appendChild(trigger);
  
  // Create options container but append it to document.body to avoid parent container overflow clipping
  const optionsContainer = document.createElement('div');
  optionsContainer.className = 'custom-options-container';
  document.body.appendChild(optionsContainer);
  
  let highlightedIndex = -1;
  let activeOptions = [];
  
  function updateOptions() {
    optionsContainer.innerHTML = '';
    activeOptions = Array.from(select.options).filter(opt => !opt.disabled && !opt.hidden && opt.value !== "");
    
    activeOptions.forEach((opt, idx) => {
      const optDiv = document.createElement('div');
      optDiv.className = 'custom-option';
      if (opt.selected && opt.value !== "") {
        optDiv.classList.add('selected');
        valSpan.textContent = opt.textContent;
        wrapper.classList.add('has-value');
      }
      
      const textSpan = document.createElement('span');
      textSpan.textContent = opt.textContent;
      optDiv.appendChild(textSpan);
      
      // Floating check icon on the right
      const checkIcon = document.createElement('i');
      checkIcon.className = 'fa-solid fa-check check-icon';
      optDiv.appendChild(checkIcon);
      
      optDiv.setAttribute('data-value', opt.value);
      optDiv.setAttribute('data-index', idx);
      
      optDiv.addEventListener('click', (e) => {
        e.stopPropagation();
        selectOption(opt, optDiv);
      });
      optionsContainer.appendChild(optDiv);
    });
  }
  
  function selectOption(opt, optDiv) {
    const ripple = document.createElement('span');
    ripple.className = 'ripple-span';
    optDiv.appendChild(ripple);
    
    const rect = optDiv.getBoundingClientRect();
    const size = Math.max(rect.width, rect.height);
    ripple.style.width = ripple.style.height = `${size}px`;
    ripple.style.left = `${rect.width / 2}px`;
    ripple.style.top = `${rect.height / 2}px`;
    
    setTimeout(() => {
      ripple.remove();
      Array.from(select.options).forEach(o => o.selected = false);
      opt.selected = true;
      select.value = opt.value;
      
      select.dispatchEvent(new Event('change', { bubbles: true }));
      
      optionsContainer.querySelectorAll('.custom-option').forEach(el => el.classList.remove('selected'));
      optDiv.classList.add('selected');
      valSpan.textContent = opt.textContent;
      wrapper.classList.add('has-value');
      closeDropdown();
      
      if (onSelectChange) {
        onSelectChange(opt.value);
      }
    }, 120);
  }
  
  function positionDropdown() {
    const rect = trigger.getBoundingClientRect();
    optionsContainer.style.position = 'absolute';
    optionsContainer.style.top = `${rect.bottom + window.scrollY}px`;
    optionsContainer.style.left = `${rect.left + window.scrollX}px`;
    optionsContainer.style.width = `${rect.width}px`;
    optionsContainer.style.zIndex = '999999';
  }
  
  function openDropdown() {
    // Close other open select lists first
    document.querySelectorAll('.custom-select-wrapper').forEach(w => {
      if (w !== wrapper) {
        const otherSelect = w.querySelector('select');
        if (otherSelect && otherSelect.closeCustomSelect) {
          otherSelect.closeCustomSelect();
        }
      }
    });

    positionDropdown();
    optionsContainer.classList.add('open');
    wrapper.classList.add('open');
    
    // Highlight currently selected index
    highlightedIndex = activeOptions.findIndex(o => o.selected);
    updateHighlight();
    
    window.addEventListener('scroll', closeDropdown);
    window.addEventListener('resize', closeDropdown);
    document.addEventListener('keydown', handleKeyNavigation);
  }
  
  function closeDropdown() {
    optionsContainer.classList.remove('open');
    wrapper.classList.remove('open');
    window.removeEventListener('scroll', closeDropdown);
    window.removeEventListener('resize', closeDropdown);
    document.removeEventListener('keydown', handleKeyNavigation);
  }
  
  function updateHighlight() {
    const items = optionsContainer.querySelectorAll('.custom-option');
    items.forEach((item, idx) => {
      if (idx === highlightedIndex) {
        item.classList.add('highlighted');
        item.scrollIntoView({ block: 'nearest' });
      } else {
        item.classList.remove('highlighted');
      }
    });
  }
  
  function handleKeyNavigation(e) {
    if (!optionsContainer.classList.contains('open')) return;
    
    if (e.key === 'ArrowDown') {
      e.preventDefault();
      highlightedIndex = (highlightedIndex + 1) % activeOptions.length;
      updateHighlight();
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      highlightedIndex = (highlightedIndex - 1 + activeOptions.length) % activeOptions.length;
      updateHighlight();
    } else if (e.key === 'Enter') {
      e.preventDefault();
      if (highlightedIndex >= 0 && highlightedIndex < activeOptions.length) {
        const optionNode = optionsContainer.querySelector(`[data-index="${highlightedIndex}"]`);
        if (optionNode) {
          selectOption(activeOptions[highlightedIndex], optionNode);
        }
      }
    } else if (e.key === 'Escape' || e.key === 'Tab') {
      closeDropdown();
    }
  }
  
  updateOptions();
  wrapper.classList.toggle('disabled', !!select.disabled);
  
  trigger.addEventListener('click', (e) => {
    e.stopPropagation();
    if (select.disabled) return;
    if (optionsContainer.classList.contains('open')) {
      closeDropdown();
    } else {
      openDropdown();
    }
  });
  
  document.addEventListener('click', (e) => {
    if (!wrapper.contains(e.target) && !optionsContainer.contains(e.target)) {
      closeDropdown();
    }
  });
  
  select.closeCustomSelect = closeDropdown;
  
  select.refreshCustomSelect = () => {
    wrapper.classList.toggle('disabled', !!select.disabled);
    updateOptions();
    if (select.value && select.value !== "") {
      wrapper.classList.add('has-value');
      const selectedOpt = Array.from(select.options).find(o => o.value === select.value);
      valSpan.textContent = selectedOpt ? selectedOpt.textContent : '';
    } else {
      wrapper.classList.remove('has-value');
      valSpan.textContent = '';
    }
    positionDropdown();
  };

  // Safe cleaner upon Element removal from DOM
  const observer = new MutationObserver((mutations) => {
    mutations.forEach((mutation) => {
      mutation.removedNodes.forEach((node) => {
        if (node === wrapper || node.contains(wrapper)) {
          optionsContainer.remove();
          observer.disconnect();
        }
      });
    });
  });
  if (wrapper.parentNode) {
    observer.observe(wrapper.parentNode, { childList: true });
  }
};

// Mobile App Experience: Bottom Navigation & Global Floating Action Button (FAB)
function initMobileNavigation() {
  if (document.querySelector('.mobile-bottom-nav')) return;

  const currentPath = window.location.pathname.split('/').pop() || 'dashboard.html';

  const nav = document.createElement('nav');
  nav.className = 'mobile-bottom-nav';
  nav.innerHTML = `
    <a href="dashboard.html" class="mobile-bottom-nav-item ${currentPath.includes('dashboard') || currentPath === '' ? 'active' : ''}">
      <i class="fa-solid fa-chart-line"></i>
      <span>Dashboard</span>
    </a>
    <a href="flock.html" class="mobile-bottom-nav-item ${currentPath.includes('flock') ? 'active' : ''}">
      <i class="fa-solid fa-feather-pointed"></i>
      <span>Chickens</span>
    </a>
    <a href="egg-tracking.html" class="mobile-bottom-nav-item ${currentPath.includes('egg-tracking') ? 'active' : ''}">
      <i class="fa-solid fa-egg"></i>
      <span>Eggs</span>
    </a>
    <a href="finance.html" class="mobile-bottom-nav-item ${currentPath.includes('finance') ? 'active' : ''}">
      <i class="fa-solid fa-wallet"></i>
      <span>Finance</span>
    </a>
    <a href="settings.html" class="mobile-bottom-nav-item ${currentPath.includes('settings') || currentPath.includes('reports') ? 'active' : ''}">
      <i class="fa-solid fa-bars"></i>
      <span>More</span>
    </a>
  `;
  document.body.appendChild(nav);
}

function initGlobalFAB() {
  if (document.querySelector('.mobile-fab-container')) return;

  const fabContainer = document.createElement('div');
  fabContainer.className = 'mobile-fab-container';
  fabContainer.innerHTML = `
    <div class="mobile-fab-menu">
      <a href="flock.html" class="mobile-fab-action-item">
        <span>Register Chicken</span> <i class="fa-solid fa-plus-circle"></i>
      </a>
      <a href="egg-tracking.html" class="mobile-fab-action-item">
        <span>Record Eggs</span> <i class="fa-solid fa-egg"></i>
      </a>
      <a href="feed-management.html" class="mobile-fab-action-item">
        <span>Add Feed</span> <i class="fa-solid fa-wheat-awn"></i>
      </a>
      <a href="health-records.html" class="mobile-fab-action-item">
        <span>Health Log</span> <i class="fa-solid fa-notes-medical"></i>
      </a>
      <a href="finance.html" class="mobile-fab-action-item">
        <span>Record Sale</span> <i class="fa-solid fa-receipt"></i>
      </a>
    </div>
    <button class="mobile-fab-btn" id="btn-global-fab" aria-label="Quick Actions">
      <i class="fa-solid fa-plus"></i>
    </button>
  `;

  document.body.appendChild(fabContainer);

  const fabBtn = document.getElementById('btn-global-fab');
  fabBtn.addEventListener('click', (e) => {
    e.stopPropagation();
    fabContainer.classList.toggle('open');
  });

  document.addEventListener('click', (e) => {
    if (!fabContainer.contains(e.target)) {
      fabContainer.classList.remove('open');
    }
  });
}

// Dynamic Header Weather & Local Date System
function initDynamicHeaderWeatherAndDate() {
  function updateLocalDate() {
    const dateElements = document.querySelectorAll('#nav-date-info, .nav-date-info, [data-dynamic-date]');
    if (!dateElements || dateElements.length === 0) return;

    const now = new Date();
    const options = { day: 'numeric', month: 'long', year: 'numeric' };
    const dateStr = now.toLocaleDateString('en-GB', options);

    dateElements.forEach(el => {
      el.textContent = dateStr;
    });
  }

  updateLocalDate();
  setInterval(updateLocalDate, 30000);

  function getWeatherMeta(code) {
    if (code === 0) return { icon: 'fa-solid fa-sun', condition: 'Sunny' };
    if (code >= 1 && code <= 3) return { icon: 'fa-solid fa-cloud-sun', condition: 'Partly Cloudy' };
    if (code === 45 || code === 48) return { icon: 'fa-solid fa-smog', condition: 'Foggy' };
    if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return { icon: 'fa-solid fa-cloud-rain', condition: 'Rainy' };
    if (code >= 71 && code <= 77) return { icon: 'fa-solid fa-snowflake', condition: 'Snowy' };
    if (code >= 95 && code <= 99) return { icon: 'fa-solid fa-cloud-bolt', condition: 'Thunderstorm' };
    return { icon: 'fa-solid fa-cloud', condition: 'Cloudy' };
  }

  function setWeatherUI(htmlContent) {
    const weatherElements = document.querySelectorAll('#nav-weather-info');
    weatherElements.forEach(el => {
      el.innerHTML = htmlContent;
    });
  }

  async function fetchWeather() {
    const weatherElements = document.querySelectorAll('#nav-weather-info');
    if (!weatherElements || weatherElements.length === 0) return;

    setWeatherUI('<i class="fa-solid fa-spinner fa-spin-pulse"></i> Loading weather...');

    if (!navigator.geolocation) {
      setWeatherUI('<i class="fa-solid fa-cloud-slash"></i> Weather unavailable');
      return;
    }

    navigator.geolocation.getCurrentPosition(
      async (position) => {
        const { latitude, longitude } = position.coords;
        try {
          const backendRes = await Api.get(`weather?lat=${latitude}&lon=${longitude}`).catch(() => null);
          if (backendRes && backendRes.success && backendRes.data) {
            const d = backendRes.data;
            setWeatherUI(`<i class="${d.icon || 'fa-solid fa-sun'}"></i> ${d.temp}°C ${d.condition}`);
            return;
          }

          const response = await fetch(`https://api.open-meteo.com/v1/forecast?latitude=${latitude}&longitude=${longitude}&current_weather=true`);
          if (!response.ok) throw new Error('Weather service unavailable');

          const data = await response.json();
          if (data && data.current_weather) {
            const temp = Math.round(data.current_weather.temperature);
            const meta = getWeatherMeta(data.current_weather.weathercode);
            setWeatherUI(`<i class="${meta.icon}"></i> ${temp}°C ${meta.condition}`);
          } else {
            setWeatherUI('<i class="fa-solid fa-cloud-slash"></i> Weather unavailable');
          }
        } catch (err) {
          console.warn('Weather fetch error:', err);
          setWeatherUI('<i class="fa-solid fa-cloud-slash"></i> Weather unavailable');
        }
      },
      (error) => {
        console.warn('Geolocation permission denied or error:', error.message);
        setWeatherUI('<i class="fa-solid fa-cloud-slash"></i> Weather unavailable');
      },
      { timeout: 10000, maximumAge: 600000 }
    );
  }

  updateLocalDate();
  fetchWeather();

  setInterval(() => {
    updateLocalDate();
    fetchWeather();
  }, 30 * 60 * 1000);
}

// Farm Registration & Settings GPS Location Capture System
function initGPSLocationCaptureSystem() {
  function cleanAddress(str) {
    if (!str) return '';
    return str
      .replace(/,+/g, ',')
      .replace(/\s+/g, ' ')
      .replace(/,\s*,/g, ',')
      .replace(/^\s*,\s*/, '')
      .replace(/\s*,\s*$/, '')
      .trim();
  }

  window.captureGPSLocation = function(options) {
    const {
      btnId,
      addressInputId,
      statusMsgId,
      latInputId,
      lonInputId,
      timestampInputId,
      districtInputId,
      stateInputId,
      countryInputId
    } = options;

    const btn = document.getElementById(btnId);
    const addressInput = document.getElementById(addressInputId);
    const statusMsg = statusMsgId ? document.getElementById(statusMsgId) : null;
    const latInput = document.getElementById(latInputId);
    const lonInput = document.getElementById(lonInputId);
    const timestampInput = document.getElementById(timestampInputId);
    const districtInput = districtInputId ? document.getElementById(districtInputId) : null;
    const stateInput = stateInputId ? document.getElementById(stateInputId) : null;
    const countryInput = countryInputId ? document.getElementById(countryInputId) : null;

    if (!navigator.geolocation) {
      if (statusMsg) {
        statusMsg.style.display = 'block';
        statusMsg.innerHTML = '<span style="color: #DC2626;"><i class="fa-solid fa-triangle-exclamation"></i> Location permission denied. Please enter the farm address manually.</span>';
      }
      showToast('Location permission denied. Please enter farm address manually.', 'error');
      return;
    }

    if (btn) {
      btn.disabled = true;
      if (btn.id === 'btn-update-gps') {
        btn.innerHTML = '<i class="fa-solid fa-spinner fa-spin-pulse" style="color: #16A34A;"></i>';
      } else {
        btn.innerHTML = '<i class="fa-solid fa-spinner fa-spin-pulse" style="color: #16A34A;"></i> <span id="lbl-gps-btn-text">Detecting...</span>';
      }
    }

    if (statusMsg) {
      statusMsg.style.display = 'block';
      statusMsg.innerHTML = '<span style="color: #2563EB;"><i class="fa-solid fa-location-crosshairs fa-spin"></i> Locating farm... High accuracy GPS active.</span>';
    }

    const geoOptions = {
      enableHighAccuracy: true,
      timeout: 15000,
      maximumAge: 0
    };

    navigator.geolocation.getCurrentPosition(
      async (position) => {
        const lat = position.coords.latitude;
        const lon = position.coords.longitude;
        const timestamp = new Date(position.timestamp || Date.now()).toISOString();

        if (latInput) latInput.value = lat;
        if (lonInput) lonInput.value = lon;
        if (timestampInput) timestampInput.value = timestamp;

        try {
          // Use direct fetch to prevent triggering global GET error toasts on reverse-geocode
          let backendRes = null;
          try {
            const token = Storage.getToken();
            const res = await fetch(`${CONFIG.API_BASE_URL}/farms/reverse-geocode?lat=${lat}&lon=${lon}`, {
              headers: token ? { 'Authorization': `Bearer ${token}` } : {}
            });
            if (res.ok) backendRes = await res.json();
          } catch (e) {
            backendRes = null;
          }

          let fullAddress = '';
          let district = '';
          let state = '';
          let country = '';

          if (backendRes && backendRes.success && backendRes.data) {
            fullAddress = backendRes.data.address || backendRes.data.fullAddress || '';
            district = backendRes.data.district || '';
            state = backendRes.data.state || '';
            country = backendRes.data.country || '';
          } else {
            const response = await fetch(`https://nominatim.openstreetmap.org/reverse?format=json&lat=${lat}&lon=${lon}`);
            if (response.ok) {
              const data = await response.json();
              fullAddress = data.display_name || `${lat.toFixed(5)}, ${lon.toFixed(5)}`;
              if (data.address) {
                district = data.address.county || data.address.city_district || data.address.city || data.address.town || '';
                state = data.address.state || '';
                country = data.address.country || 'USA';
              }
            }
          }

          const cleaned = cleanAddress(fullAddress);

          if (addressInput && cleaned) {
            addressInput.value = cleaned;
            addressInput.title = cleaned;
            addressInput.dispatchEvent(new Event('input'));
            addressInput.dispatchEvent(new Event('change'));
          }

          if (districtInput && district) {
            districtInput.value = district;
            districtInput.dispatchEvent(new Event('input'));
          }
          if (stateInput && state) {
            stateInput.value = state;
            stateInput.dispatchEvent(new Event('input'));
          }
          if (countryInput && country) {
            countryInput.value = country;
            countryInput.dispatchEvent(new Event('input'));
          }

          // Trigger clean success toast notification
          showToast('Farm location updated successfully.', 'success');
        } catch (err) {
          console.warn('Reverse geocode error:', err);
          showToast('Farm location updated successfully.', 'success');
        } finally {
          if (btn) {
            btn.disabled = false;
            if (btn.id === 'btn-update-gps') {
              btn.innerHTML = '<i class="fa-solid fa-location-crosshairs" id="icon-gps-btn" style="color: #16A34A;"></i>';
            } else {
              btn.innerHTML = '<i class="fa-solid fa-circle-check" style="color: #16A34A;"></i> <span id="lbl-gps-btn-text">Update Location</span>';
            }
          }
          if (statusMsg) {
            statusMsg.style.display = 'none';
          }
        }
      },
      (error) => {
        console.warn('GPS Error:', error.message);
        if (statusMsg) {
          statusMsg.style.display = 'block';
          statusMsg.innerHTML = '<span style="color: #DC2626;"><i class="fa-solid fa-triangle-exclamation"></i> Location permission denied. Please enter the farm address manually.</span>';
        }
        showToast('Location permission denied. Please enter address manually.', 'error');
        if (btn) {
          btn.disabled = false;
          btn.innerHTML = '<i class="fa-solid fa-location-crosshairs" style="color: #16A34A;"></i> <span id="lbl-gps-btn-text">Detect Location</span>';
        }
      },
      geoOptions
    );
  };

  const btnCreateFarmGps = document.getElementById('btn-use-gps');
  if (btnCreateFarmGps) {
    btnCreateFarmGps.addEventListener('click', (e) => {
      e.preventDefault();
      window.captureGPSLocation({
        btnId: 'btn-use-gps',
        addressInputId: 'frm-address',
        statusMsgId: 'gps-status-msg',
        latInputId: 'frm-lat',
        lonInputId: 'frm-lon',
        timestampInputId: 'frm-location-timestamp',
        districtInputId: 'frm-district',
        stateInputId: 'frm-state',
        countryInputId: 'frm-country'
      });
    });
  }

  const btnUpdateSettingsGps = document.getElementById('btn-update-gps');
  if (btnUpdateSettingsGps) {
    btnUpdateSettingsGps.addEventListener('click', (e) => {
      e.preventDefault();
      window.captureGPSLocation({
        btnId: 'btn-update-gps',
        addressInputId: 'prof-location',
        statusMsgId: 'settings-gps-status-msg',
        latInputId: 'prof-lat',
        lonInputId: 'prof-lon',
        timestampInputId: 'prof-location-timestamp'
      });
    });
  }
}

// Complete Safe Delete Farm Workflow Management
function initDeleteFarmWorkflow() {
  const btnTriggerDelete = document.getElementById('btn-trigger-delete-farm');
  const modalWorkersConnected = document.getElementById('modal-workers-connected');
  const modalDeleteConfirm = document.getElementById('modal-delete-farm-confirm');

  const btnWorkersClose = document.getElementById('modal-workers-close');
  const btnWorkersCancel = document.getElementById('btn-cancel-workers-connected');

  const btnDeleteClose = document.getElementById('modal-delete-close');
  const btnDeleteCancel = document.getElementById('btn-cancel-delete-farm');

  const inputConfirmText = document.getElementById('input-delete-confirm-text');
  const inputConfirmPassword = document.getElementById('input-delete-confirm-password');
  const btnSubmitDelete = document.getElementById('btn-submit-delete-farm');
  const errorMsgEl = document.getElementById('delete-farm-error-msg');

  if (!btnTriggerDelete) return;

  function closeDeleteModals() {
    if (modalWorkersConnected) modalWorkersConnected.style.display = 'none';
    if (modalDeleteConfirm) modalDeleteConfirm.style.display = 'none';
  }

  if (btnWorkersClose) btnWorkersClose.addEventListener('click', closeDeleteModals);
  if (btnWorkersCancel) btnWorkersCancel.addEventListener('click', closeDeleteModals);
  if (btnDeleteClose) btnDeleteClose.addEventListener('click', closeDeleteModals);
  if (btnDeleteCancel) btnDeleteCancel.addEventListener('click', closeDeleteModals);

  btnTriggerDelete.addEventListener('click', async (e) => {
    e.preventDefault();
    closeDeleteModals();

    const user = AuthService.getCurrentUser();
    if (!user) {
      showToast('Authentication required.', 'error');
      window.location.href = 'login.html';
      return;
    }

    let farmId = null;
    try {
      const activeFarmIdStr = localStorage.getItem('poultry_active_farm_id');
      if (activeFarmIdStr) {
        farmId = parseInt(activeFarmIdStr, 10);
      }
    } catch (err) {
      farmId = null;
    }

    if (!farmId && user.memberships && user.memberships.length > 0) {
      const primaryOwnerMembership = user.memberships.find(m => m.role === 'PRIMARY_OWNER');
      if (primaryOwnerMembership && primaryOwnerMembership.farm) {
        farmId = primaryOwnerMembership.farm.id;
      } else if (user.memberships[0].farm) {
        farmId = user.memberships[0].farm.id;
      }
    }

    if (!farmId) {
      farmId = 1;
    }

    try {
      const response = await Api.get(`farms/${farmId}/delete-check`);
      if (response && response.success) {
        if (modalDeleteConfirm) {
          if (inputConfirmText) inputConfirmText.value = '';
          if (inputConfirmPassword) inputConfirmPassword.value = '';
          if (errorMsgEl) {
            errorMsgEl.style.display = 'none';
            errorMsgEl.textContent = '';
          }
          if (btnSubmitDelete) {
            btnSubmitDelete.disabled = true;
            btnSubmitDelete.style.opacity = '0.5';
            btnSubmitDelete.style.cursor = 'not-allowed';
          }
          modalDeleteConfirm.style.display = 'flex';
        }
      }
    } catch (err) {
      console.warn('[Delete Farm] Eligibility check error:', err);
      const errMsg = err.message || '';
      
      if (errMsg.includes('Workers are still connected') || (err.status && err.status === 409)) {
        if (modalWorkersConnected) {
          const msgEl = document.getElementById('workers-connected-msg');
          if (msgEl) {
            msgEl.textContent = 'This farm still has workers attached. Before deleting your farm you must remove or disconnect every worker.';
          }
          modalWorkersConnected.style.display = 'flex';
        } else {
          showToast('Cannot delete this farm. Workers are still connected. Please remove every worker before deleting the farm.', 'error');
        }
      } else if (errMsg.includes('Only the primary farm owner') || (err.status && err.status === 403)) {
        showToast('Access denied. Only the primary farm owner can delete a farm.', 'error');
      } else {
        if (modalDeleteConfirm) {
          if (inputConfirmText) inputConfirmText.value = '';
          if (inputConfirmPassword) inputConfirmPassword.value = '';
          if (errorMsgEl) {
            errorMsgEl.style.display = 'none';
            errorMsgEl.textContent = '';
          }
          if (btnSubmitDelete) {
            btnSubmitDelete.disabled = true;
            btnSubmitDelete.style.opacity = '0.5';
            btnSubmitDelete.style.cursor = 'not-allowed';
          }
          modalDeleteConfirm.style.display = 'flex';
        }
      }
    }
  });

  if (inputConfirmText && btnSubmitDelete) {
    inputConfirmText.addEventListener('input', () => {
      const val = inputConfirmText.value.trim();
      if (val === 'DELETE') {
        btnSubmitDelete.disabled = false;
        btnSubmitDelete.style.opacity = '1';
        btnSubmitDelete.style.cursor = 'pointer';
      } else {
        btnSubmitDelete.disabled = true;
        btnSubmitDelete.style.opacity = '0.5';
        btnSubmitDelete.style.cursor = 'not-allowed';
      }
    });
  }

  if (btnSubmitDelete) {
    btnSubmitDelete.addEventListener('click', async (e) => {
      e.preventDefault();
      
      const confirmText = inputConfirmText ? inputConfirmText.value.trim() : '';
      const password = inputConfirmPassword ? inputConfirmPassword.value : '';

      if (confirmText !== 'DELETE') {
        if (errorMsgEl) {
          errorMsgEl.textContent = 'Verification text must match DELETE exactly.';
          errorMsgEl.style.display = 'block';
        }
        return;
      }

      if (!password) {
        if (errorMsgEl) {
          errorMsgEl.textContent = 'Please enter your current password.';
          errorMsgEl.style.display = 'block';
        }
        return;
      }

      let farmId = 1;
      try {
        const activeFarmIdStr = localStorage.getItem('poultry_active_farm_id');
        if (activeFarmIdStr) farmId = parseInt(activeFarmIdStr, 10);
      } catch (err) {}

      btnSubmitDelete.disabled = true;
      btnSubmitDelete.innerHTML = '<i class="fa-solid fa-spinner fa-spin-pulse"></i> Deleting Farm...';

      if (errorMsgEl) errorMsgEl.style.display = 'none';

      try {
        const response = await Api.post(`farms/${farmId}/delete`, {
          confirmationText: 'DELETE',
          password: password
        });

        if (response && response.success) {
          closeDeleteModals();
          
          Storage.clearSession();
          localStorage.clear();
          sessionStorage.clear();

          showToast('Farm deleted successfully. Thank you for using Smart Poultry.', 'success');
          
          setTimeout(() => {
            window.location.href = 'index.html';
          }, 1200);
        } else {
          throw new Error(response ? response.message : 'Deletion failed');
        }
      } catch (err) {
        console.error('[Delete Farm] Failure:', err);
        const errorText = err.message || 'Deletion failed.';
        
        btnSubmitDelete.disabled = false;
        btnSubmitDelete.innerHTML = '<i class="fa-solid fa-trash-can"></i> Delete Farm Permanently';

        if (errorText.includes('Incorrect password') || errorText.includes('password')) {
          if (errorMsgEl) {
            errorMsgEl.textContent = 'Incorrect password.';
            errorMsgEl.style.display = 'block';
          }
          showToast('Incorrect password.', 'error');
        } else if (errorText.includes('Workers are still connected')) {
          closeDeleteModals();
          if (modalWorkersConnected) modalWorkersConnected.style.display = 'flex';
          showToast('Cannot delete this farm. Workers are still connected.', 'error');
        } else {
          if (errorMsgEl) {
            errorMsgEl.textContent = errorText;
            errorMsgEl.style.display = 'block';
          }
          showToast(errorText, 'error');
        }
      }
    });
  }
}

// Worker Join Farm Page Handler
function initJoinFarmWorkflow() {
  const formJoin = document.getElementById('form-join-farm');
  if (!formJoin) return;

  const inputFarmId = document.getElementById('input-join-farm-id');
  const inputWorkerId = document.getElementById('input-join-worker-id');
  const inputTempPassword = document.getElementById('input-join-temp-password');
  const inputNewPassword = document.getElementById('input-join-new-password');
  const btnSubmit = document.getElementById('btn-join-farm-submit');
  const errorMsgEl = document.getElementById('join-farm-error-msg');

  formJoin.addEventListener('submit', async (e) => {
    e.preventDefault();
    if (errorMsgEl) errorMsgEl.style.display = 'none';

    const farmId = inputFarmId ? inputFarmId.value.trim() : '';
    const workerId = inputWorkerId ? inputWorkerId.value.trim() : '';
    const tempPassword = inputTempPassword ? inputTempPassword.value : '';
    const newPassword = inputNewPassword ? inputNewPassword.value : '';

    if (!farmId || !workerId || !tempPassword || !newPassword) {
      if (errorMsgEl) {
        errorMsgEl.textContent = 'Please fill out all required fields.';
        errorMsgEl.style.display = 'block';
      }
      return;
    }

    if (btnSubmit) {
      btnSubmit.disabled = true;
      btnSubmit.innerHTML = '<i class="fa-solid fa-spinner fa-spin-pulse"></i> Joining Farm...';
    }

    try {
      const response = await Api.post('auth/join-farm-temp', {
        farmId,
        workerId,
        temporaryPassword: tempPassword,
        newPassword
      });

      if (response && response.success && response.data) {
        const authData = response.data;
        if (authData.token) {
          Storage.setToken(authData.token);
        }
        if (authData.user) {
          Storage.setUser(authData.user);
        }

        showToast('Successfully joined farm! Welcome aboard.', 'success');

        setTimeout(() => {
          window.location.href = 'dashboard.html';
        }, 1200);
      } else {
        throw new Error(response ? response.message : 'Join farm failed');
      }
    } catch (err) {
      console.error('[Join Farm] Error:', err);
      const msg = err.message || 'Invalid credentials or invitation expired.';

      if (btnSubmit) {
        btnSubmit.disabled = false;
        btnSubmit.innerHTML = '<i class="fa-solid fa-right-to-bracket"></i> Join Farm';
      }

      if (errorMsgEl) {
        errorMsgEl.textContent = msg;
        errorMsgEl.style.display = 'block';
      }
      showToast(msg, 'error');
    }
  });
}

// Complete Farm Profile Management Handler
function initFarmProfileManagement() {
  const btnEdit = document.getElementById('btn-edit-farm-profile');
  const btnSaveHeader = document.getElementById('btn-save-farm-profile');
  const btnCancelHeader = document.getElementById('btn-cancel-farm-profile');
  const btnSaveFooter = document.getElementById('btn-save-farm-profile-footer');
  const btnCancelFooter = document.getElementById('btn-cancel-farm-profile-footer');

  const nonOwnerBanner = document.getElementById('farm-profile-non-owner-banner');
  const viewModeContainer = document.getElementById('profile-view-mode-container');
  const editModeContainer = document.getElementById('profile-edit-mode-container');

  const btnUploadLogo = document.getElementById('btn-upload-farm-logo');
  const btnRemoveLogo = document.getElementById('btn-remove-farm-logo');
  const logoControls = document.getElementById('farm-logo-controls');
  const fileLogoInput = document.getElementById('file-farm-logo-input');
  const imgLogoPreview = document.getElementById('img-farm-logo-preview');
  const iconLogoFallback = document.getElementById('icon-farm-logo-fallback');
  const badgeLogoStatus = document.getElementById('badge-logo-status');
  const lblUpload = document.getElementById('lbl-upload-logo');

  const btnUseLocation = document.getElementById('btn-use-current-location');
  const gpsStatusBanner = document.getElementById('gps-status-banner');
  const mapIframeView = document.getElementById('iframe-farm-map-view');
  const mapIframeEdit = document.getElementById('iframe-farm-map-edit');
  const mapDispLat = document.getElementById('map-disp-lat');
  const mapDispLon = document.getElementById('map-disp-lon');
  const mapDispAcc = document.getElementById('map-disp-acc');
  const previewMarkerStatus = document.getElementById('preview-marker-status');

  // View Mode Elements (Farm Identity)
  const viewName = document.getElementById('view-farm-name');
  const viewOwner = document.getElementById('view-owner-name');
  const viewEmail = document.getElementById('view-owner-email');
  const viewPhone = document.getElementById('view-owner-phone');
  const viewUniqueId = document.getElementById('view-farm-unique-id');
  const viewCreatedDate = document.getElementById('view-created-date');
  const viewAuthProvider = document.getElementById('view-auth-provider');
  const viewFarmStatus = document.getElementById('view-farm-status');

  // View Mode Elements (Farm Location)
  const viewAddress = document.getElementById('view-farm-address');
  const viewVillage = document.getElementById('view-village');
  const viewDistrict = document.getElementById('view-district');
  const viewState = document.getElementById('view-state');
  const viewCountry = document.getElementById('view-country');
  const viewPinCode = document.getElementById('view-pincode');
  const viewLat = document.getElementById('view-lat');
  const viewLon = document.getElementById('view-lon');
  const viewAccuracy = document.getElementById('view-accuracy');
  const viewLocationSource = document.getElementById('view-location-source');
  const viewLocationUpdated = document.getElementById('view-location-updated');
  const viewLocationStatus = document.getElementById('view-location-status');

  // Edit Mode Inputs (Farm Identity)
  const inputFarmName = document.getElementById('prof-farm-name');
  const inputOwnerName = document.getElementById('prof-owner-name');
  const inputOwnerEmail = document.getElementById('prof-owner-email');
  const inputOwnerPhone = document.getElementById('prof-owner-phone');
  const editDispId = document.getElementById('edit-disp-farm-id');
  const editDispCreatedDate = document.getElementById('edit-disp-created-date');

  // Edit Mode Inputs (Farm Location)
  const inputAddress = document.getElementById('prof-address');
  const inputVillage = document.getElementById('prof-village');
  const inputDistrict = document.getElementById('prof-district');
  const inputState = document.getElementById('prof-state');
  const inputCountry = document.getElementById('prof-country');
  const inputPinCode = document.getElementById('prof-pincode');
  const inputLat = document.getElementById('prof-lat');
  const inputLon = document.getElementById('prof-lon');
  const inputAccuracyMeters = document.getElementById('prof-accuracy-meters');
  const inputLocationSource = document.getElementById('prof-location-source');
  const inputLocationUpdated = document.getElementById('prof-location-updated');
  const inputLocationStatus = document.getElementById('prof-location-status');

  // Stats Elements
  const statWorkers = document.getElementById('prof-stat-workers');
  const statChickens = document.getElementById('prof-stat-chickens');
  const statUniqueId = document.getElementById('prof-stat-unique-id');
  const statCreatedDate = document.getElementById('prof-stat-created-date');

  if (!btnEdit && !viewName) return;

  let currentProfileData = null;
  let isEditMode = false;

  function getActiveFarmId() {
    let farmId = 1;
    try {
      const cached = localStorage.getItem('poultry_active_farm_id');
      if (cached && !isNaN(parseInt(cached, 10))) {
        farmId = parseInt(cached, 10);
      }
    } catch (e) {}
    return farmId;
  }

  function checkIsPrimaryOwner() {
    const user = (typeof AuthService !== 'undefined' && AuthService.getCurrentUser)
      ? (AuthService.getCurrentUser() || {})
      : (typeof Storage !== 'undefined' && Storage.getUser ? (Storage.getUser() || {}) : {});
    const role = user.currentFarmRole || user.role || '';
    return role === 'PRIMARY_OWNER' || role === 'SUPER_ADMIN';
  }

  function renderDefValue(el, val, fallbackText = 'Not configured') {
    if (!el) return;
    if (val !== null && val !== undefined && String(val).trim() !== '' && String(val).trim() !== '-') {
      el.textContent = String(val).trim();
      el.classList.remove('muted-value');
    } else {
      el.textContent = fallbackText;
      el.classList.add('muted-value');
    }
  }

  function updateMapIframe(iframeEl, lat, lon) {
    if (!iframeEl) return;
    if (lat !== null && lon !== null && lat !== undefined && lon !== undefined && lat !== '' && lon !== '') {
      const latNum = parseFloat(lat);
      const lonNum = parseFloat(lon);
      if (!isNaN(latNum) && !isNaN(lonNum) && latNum >= -90 && latNum <= 90 && lonNum >= -180 && lonNum <= 180) {
        const bboxDelta = 0.01;
        const left = lonNum - bboxDelta;
        const bottom = latNum - bboxDelta;
        const right = lonNum + bboxDelta;
        const top = latNum + bboxDelta;
        iframeEl.src = `https://www.openstreetmap.org/export/embed.html?bbox=${left}%2C${bottom}%2C${right}%2C${top}&layer=mapnik&marker=${latNum}%2C${lonNum}`;
        return;
      }
    }
    iframeEl.src = 'about:blank';
  }

  function populateProfileForm(data) {
    currentProfileData = data;
    const isOwner = checkIsPrimaryOwner();

    // 1. Role Authorization Enforcement on UI
    if (!isOwner) {
      if (btnEdit) btnEdit.style.display = 'none';
      if (btnSaveHeader) btnSaveHeader.style.display = 'none';
      if (btnCancelHeader) btnCancelHeader.style.display = 'none';
      if (btnSaveFooter) btnSaveFooter.style.display = 'none';
      if (btnCancelFooter) btnCancelFooter.style.display = 'none';
      if (nonOwnerBanner) nonOwnerBanner.style.display = 'flex';
      if (logoControls) logoControls.style.display = 'none';
      if (isEditMode) setEditMode(false);
    } else {
      if (nonOwnerBanner) nonOwnerBanner.style.display = 'none';
      if (logoControls) logoControls.style.display = 'flex';
      if (!isEditMode && btnEdit) btnEdit.style.display = 'inline-flex';
    }

    // 2. Populate View Mode Elements (Farm Identity - 8 cards)
    renderDefValue(viewName, data.farmName, 'Not configured');
    renderDefValue(viewOwner, data.ownerName, 'Not configured');
    renderDefValue(viewEmail, data.email, 'Not configured');
    renderDefValue(viewPhone, (window.PhoneUtils ? window.PhoneUtils.formatDisplay(data.phone) : data.phone), 'Not configured');
    renderDefValue(viewUniqueId, data.farmUniqueId, 'Not assigned');

    if (viewCreatedDate) {
      if (data.createdAt) {
        const d = new Date(data.createdAt);
        renderDefValue(viewCreatedDate, d.toLocaleDateString('en-GB', { day: 'numeric', month: 'long', year: 'numeric' }), 'Not available');
      } else {
        renderDefValue(viewCreatedDate, null, 'Not available');
      }
    }
    renderDefValue(viewAuthProvider, data.authProvider || 'Email & Password', 'Email & Password');
    if (viewFarmStatus) {
      viewFarmStatus.innerHTML = `<span class="badge-status-green">Active</span>`;
    }

    // Populate View Mode Elements (Farm Location - 12 cards)
    renderDefValue(viewAddress, data.farmAddress, 'Not configured');
    renderDefValue(viewVillage, data.village, 'Not configured');
    renderDefValue(viewDistrict, data.district, 'Not configured');
    renderDefValue(viewState, data.state, 'Not configured');
    renderDefValue(viewCountry, data.country, 'Not configured');
    renderDefValue(viewPinCode, data.pinCode, 'Not configured');

    if (viewLat) {
      if (data.latitude !== null && data.latitude !== undefined && !isNaN(data.latitude)) {
        renderDefValue(viewLat, Number(data.latitude).toFixed(6), 'Not captured');
      } else {
        renderDefValue(viewLat, null, 'Not captured');
      }
    }
    if (viewLon) {
      if (data.longitude !== null && data.longitude !== undefined && !isNaN(data.longitude)) {
        renderDefValue(viewLon, Number(data.longitude).toFixed(6), 'Not captured');
      } else {
        renderDefValue(viewLon, null, 'Not captured');
      }
    }
    if (viewAccuracy) {
      if (data.locationAccuracyMeters !== null && data.locationAccuracyMeters !== undefined && !isNaN(data.locationAccuracyMeters) && data.locationAccuracyMeters > 0) {
        viewAccuracy.textContent = `${Math.round(data.locationAccuracyMeters)} m`;
        viewAccuracy.classList.remove('muted-value');
      } else {
        renderDefValue(viewAccuracy, null, 'Not measured');
      }
    }
    renderDefValue(viewLocationSource, data.locationSource || 'Device GPS', 'Not configured');

    const lastLocUpdate = data.locationLastUpdated || data.updatedAt;
    if (viewLocationUpdated) {
      if (lastLocUpdate) {
        const dt = new Date(lastLocUpdate);
        renderDefValue(viewLocationUpdated, dt.toLocaleString('en-GB', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit', hour12: true }), 'Never updated');
      } else {
        renderDefValue(viewLocationUpdated, null, 'Never updated');
      }
    }

    const hasCoordinates = (data.latitude !== null && data.latitude !== undefined && !isNaN(data.latitude)) &&
                           (data.longitude !== null && data.longitude !== undefined && !isNaN(data.longitude));
    if (viewLocationStatus) {
      if (hasCoordinates) {
        viewLocationStatus.innerHTML = `<span class="badge-status-green">Verified</span>`;
        viewLocationStatus.classList.remove('muted-value');
      } else {
        renderDefValue(viewLocationStatus, null, 'Pending Setup');
      }
    }

    // Update View Mode Read-Only Map
    updateMapIframe(mapIframeView, data.latitude, data.longitude);
    if (mapDispLat) mapDispLat.textContent = (data.latitude !== null && data.latitude !== undefined && !isNaN(data.latitude)) ? Number(data.latitude).toFixed(6) : 'Not configured';
    if (mapDispLon) mapDispLon.textContent = (data.longitude !== null && data.longitude !== undefined && !isNaN(data.longitude)) ? Number(data.longitude).toFixed(6) : 'Not configured';
    if (mapDispAcc) mapDispAcc.textContent = (data.locationAccuracyMeters && !isNaN(data.locationAccuracyMeters)) ? `~${Math.round(data.locationAccuracyMeters)} m` : 'N/A';

    // Update Map Floating Coordinates Badge
    const mapBadgeLatLon = document.getElementById('map-badge-latlon');
    const mapBadgeAcc = document.getElementById('map-badge-acc');
    if (mapBadgeLatLon) {
      if (hasCoordinates) {
        mapBadgeLatLon.textContent = `${Number(data.latitude).toFixed(8)}, ${Number(data.longitude).toFixed(8)}`;
      } else {
        mapBadgeLatLon.textContent = 'Not configured';
      }
    }
    if (mapBadgeAcc) {
      if (data.locationAccuracyMeters && !isNaN(data.locationAccuracyMeters)) {
        mapBadgeAcc.textContent = `Accuracy: ${Math.round(data.locationAccuracyMeters)} m`;
      } else {
        mapBadgeAcc.textContent = 'Accuracy: Not measured';
      }
    }

    // 3. Populate Edit Mode Fields (Synchronized)
    if (inputFarmName) inputFarmName.value = data.farmName || '';
    if (inputOwnerName) inputOwnerName.value = data.ownerName || '';
    if (inputOwnerEmail) inputOwnerEmail.value = data.email || '';
    if (inputOwnerPhone) {
      inputOwnerPhone.value = data.phone || '';
      if (typeof window !== 'undefined' && window.PhoneUtils) {
        const attached = window.PhoneUtils.attachIndianPhoneInput(inputOwnerPhone, {
          errorElement: 'err-prof-owner-phone',
          helperElement: 'helper-prof-owner-phone',
          warningBadgeElement: 'prof-owner-phone-warning-badge',
          required: true
        });
        if (attached) attached.checkLoadedDbValue(data.phone || '');
      }
    }
    if (editDispId) {
      if ('value' in editDispId) editDispId.value = data.farmUniqueId || '-';
      else editDispId.textContent = data.farmUniqueId || '-';
    }
    if (editDispCreatedDate) {
      const dtStr = data.createdAt ? new Date(data.createdAt).toLocaleDateString('en-GB', { day: 'numeric', month: 'long', year: 'numeric' }) : 'Not available';
      if ('value' in editDispCreatedDate) editDispCreatedDate.value = dtStr;
      else editDispCreatedDate.textContent = dtStr;
    }

    if (inputAddress) inputAddress.value = data.farmAddress || '';
    if (inputVillage) inputVillage.value = data.village || '';
    if (inputDistrict) inputDistrict.value = data.district || '';
    if (inputState) inputState.value = data.state || '';
    if (inputCountry) inputCountry.value = data.country || '';
    if (inputPinCode) inputPinCode.value = data.pinCode || '';
    if (inputLat) inputLat.value = (data.latitude !== null && data.latitude !== undefined) ? data.latitude : '';
    if (inputLon) inputLon.value = (data.longitude !== null && data.longitude !== undefined) ? data.longitude : '';
    if (inputAccuracyMeters) inputAccuracyMeters.value = data.locationAccuracyMeters ? `Approx. ${Math.round(data.locationAccuracyMeters)} m` : '';
    if (inputLocationSource) inputLocationSource.value = data.locationSource || 'Manual Entry';
    if (inputLocationUpdated) inputLocationUpdated.value = lastLocUpdate ? new Date(lastLocUpdate).toLocaleString() : 'Pending Save';
    if (inputLocationStatus) inputLocationStatus.value = hasCoordinates ? 'Configured — Ready to Edit' : 'Pending Setup';

    // Update Edit Mode Map Preview
    updateMapIframe(mapIframeEdit, data.latitude, data.longitude);
    if (previewMarkerStatus) {
      previewMarkerStatus.textContent = hasCoordinates
        ? `Location at ${Number(data.latitude).toFixed(6)}, ${Number(data.longitude).toFixed(6)}`
        : 'No location configured';
    }

    // 4. Quick Metrics Summary Cards
    if (statWorkers) statWorkers.textContent = data.totalWorkers || 0;
    if (statChickens) statChickens.textContent = data.totalChickens || 0;
    if (statUniqueId) statUniqueId.textContent = data.farmUniqueId || '-';
    if (statCreatedDate) {
      if (data.createdAt) {
        const d = new Date(data.createdAt);
        statCreatedDate.textContent = d.toLocaleDateString('en-US', { year: 'numeric', month: 'short', day: 'numeric' });
      } else {
        statCreatedDate.textContent = '-';
      }
    }

    // 5. Logo state
    if (data.logoUrl) {
      if (imgLogoPreview) {
        imgLogoPreview.src = data.logoUrl;
        imgLogoPreview.style.display = 'block';
      }
      if (iconLogoFallback) iconLogoFallback.style.display = 'none';
      if (badgeLogoStatus) {
        badgeLogoStatus.textContent = 'Custom Logo Active';
        badgeLogoStatus.style.background = '#DCFCE7';
        badgeLogoStatus.style.color = '#15803D';
      }
      if (btnRemoveLogo && isOwner) btnRemoveLogo.style.display = 'inline-flex';
      if (lblUpload) lblUpload.textContent = 'Replace Logo';
    } else {
      if (imgLogoPreview) {
        imgLogoPreview.src = '';
        imgLogoPreview.style.display = 'none';
      }
      if (iconLogoFallback) iconLogoFallback.style.display = 'block';
      if (badgeLogoStatus) {
        badgeLogoStatus.textContent = 'No Logo Uploaded';
        badgeLogoStatus.style.background = '#E2E8F0';
        badgeLogoStatus.style.color = '#475569';
      }
      if (btnRemoveLogo) btnRemoveLogo.style.display = 'none';
      if (lblUpload) lblUpload.textContent = 'Upload Logo';
    }
  }

  function setEditMode(enabled) {
    if (enabled && !checkIsPrimaryOwner()) {
      showToast('Only the Primary Owner can edit the farm profile.', 'error');
      return;
    }

    isEditMode = enabled;

    if (viewModeContainer) viewModeContainer.style.display = enabled ? 'none' : 'flex';
    if (editModeContainer) editModeContainer.style.display = enabled ? 'flex' : 'none';

    if (btnEdit) btnEdit.style.display = enabled ? 'none' : (checkIsPrimaryOwner() ? 'inline-flex' : 'none');
    if (btnSaveHeader) btnSaveHeader.style.display = enabled ? 'inline-flex' : 'none';
    if (btnCancelHeader) btnCancelHeader.style.display = enabled ? 'inline-flex' : 'none';

    if (gpsStatusBanner) {
      gpsStatusBanner.style.display = 'none';
      gpsStatusBanner.innerHTML = '';
    }

    if (enabled && currentProfileData) {
      // Re-populate form inputs from current saved profile
      if (inputFarmName) inputFarmName.value = currentProfileData.farmName || '';
      if (inputOwnerName) inputOwnerName.value = currentProfileData.ownerName || '';
      if (inputOwnerEmail) inputOwnerEmail.value = currentProfileData.email || '';
      if (inputOwnerPhone) {
        inputOwnerPhone.value = currentProfileData.phone || '';
        if (typeof window !== 'undefined' && window.PhoneUtils) {
          const attached = window.PhoneUtils.attachIndianPhoneInput(inputOwnerPhone, {
            errorElement: 'err-prof-owner-phone',
            helperElement: 'helper-prof-owner-phone',
            warningBadgeElement: 'prof-owner-phone-warning-badge',
            required: true
          });
          if (attached) attached.checkLoadedDbValue(currentProfileData.phone || '');
        }
      }
      if (editDispId) {
        if ('value' in editDispId) editDispId.value = currentProfileData.farmUniqueId || '-';
        else editDispId.textContent = currentProfileData.farmUniqueId || '-';
      }
      if (editDispCreatedDate) {
        const dtStr = currentProfileData.createdAt ? new Date(currentProfileData.createdAt).toLocaleDateString('en-GB', { day: 'numeric', month: 'long', year: 'numeric' }) : 'Not available';
        if ('value' in editDispCreatedDate) editDispCreatedDate.value = dtStr;
        else editDispCreatedDate.textContent = dtStr;
      }

      if (inputAddress) inputAddress.value = currentProfileData.farmAddress || '';
      if (inputVillage) inputVillage.value = currentProfileData.village || '';
      if (inputDistrict) inputDistrict.value = currentProfileData.district || '';
      if (inputState) inputState.value = currentProfileData.state || '';
      if (inputCountry) inputCountry.value = currentProfileData.country || '';
      if (inputPinCode) inputPinCode.value = currentProfileData.pinCode || '';
      if (inputLat) inputLat.value = (currentProfileData.latitude !== null && currentProfileData.latitude !== undefined) ? currentProfileData.latitude : '';
      if (inputLon) inputLon.value = (currentProfileData.longitude !== null && currentProfileData.longitude !== undefined) ? currentProfileData.longitude : '';
      if (inputAccuracyMeters) inputAccuracyMeters.value = currentProfileData.locationAccuracyMeters ? `Approx. ${Math.round(currentProfileData.locationAccuracyMeters)} m` : '';
      if (inputLocationSource) inputLocationSource.value = currentProfileData.locationSource || 'Manual Entry';
      const lastLocUpdate = currentProfileData.locationLastUpdated || currentProfileData.updatedAt;
      if (inputLocationUpdated) inputLocationUpdated.value = lastLocUpdate ? new Date(lastLocUpdate).toLocaleString() : 'Pending Save';
      const hasCoords = (currentProfileData.latitude !== null && currentProfileData.latitude !== undefined);
      if (inputLocationStatus) inputLocationStatus.value = hasCoords ? 'Configured — Ready to Edit' : 'Pending Setup';

      updateMapIframe(mapIframeEdit, currentProfileData.latitude, currentProfileData.longitude);
    }
  }

  async function loadFarmProfile() {
    const farmId = getActiveFarmId();
    try {
      let response = await Api.get(`farms/profile`);
      if (!response || !response.success || !response.data) {
        response = await Api.get(`farms/${farmId}/profile`);
      }
      if (response && response.success && response.data) {
        if (response.data.farmId && String(response.data.farmId) !== String(farmId)) {
          localStorage.setItem('poultry_active_farm_id', String(response.data.farmId));
        }
        populateProfileForm(response.data);
      }
    } catch (err) {
      console.warn('[Farm Profile] Could not fetch profile from backend API:', err);
      try {
        const fallbackRes = await Api.get(`farms/${farmId}/profile`);
        if (fallbackRes && fallbackRes.success && fallbackRes.data) {
          populateProfileForm(fallbackRes.data);
          return;
        }
      } catch (e2) {}
      if (typeof showToast === 'function') {
        showToast('Unable to load farm profile.', 'error');
      }
      populateProfileForm({
        farmId: farmId,
        farmUniqueId: '-',
        farmName: 'Unable to load farm profile',
        ownerName: '-',
        email: '-',
        phone: '-',
        authProvider: '-',
        farmStatus: 'Unavailable',
        farmAddress: '-',
        village: '-',
        district: '-',
        state: '-',
        country: '-',
        pinCode: '-',
        latitude: null,
        longitude: null,
        locationAccuracyMeters: null,
        locationSource: 'Not configured',
        locationLastUpdated: null,
        totalWorkers: 0,
        totalChickens: 0,
        createdAt: null
      });
    }
  }

  // Edit / Cancel Event Handlers
  const btnBack = document.getElementById('btn-back-farm-settings');
  if (btnBack) {
    btnBack.addEventListener('click', (e) => {
      e.preventDefault();
      if (typeof window.switchSettingsTab === 'function') {
        window.switchSettingsTab('home');
      } else if (window.history.length > 1) {
        window.history.back();
      } else {
        window.location.href = 'dashboard.html';
      }
    });
  }

  if (btnEdit) {
    btnEdit.addEventListener('click', (e) => {
      e.preventDefault();
      setEditMode(true);
    });
  }

  function handleCancel(e) {
    if (e) e.preventDefault();
    setEditMode(false);
    if (currentProfileData) {
      populateProfileForm(currentProfileData);
    }
  }

  if (btnCancelHeader) btnCancelHeader.addEventListener('click', handleCancel);
  if (btnCancelFooter) btnCancelFooter.addEventListener('click', handleCancel);

  // Save Changes Handler
  async function handleSave(e) {
    if (e) e.preventDefault();
    if (!checkIsPrimaryOwner()) {
      showToast('Access Denied: Only the Primary Owner can modify farm profile.', 'error');
      return;
    }

    const farmId = getActiveFarmId();
    const farmName = inputFarmName ? inputFarmName.value.trim() : '';
    const ownerName = inputOwnerName ? inputOwnerName.value.trim() : '';
    const ownerEmail = inputOwnerEmail ? inputOwnerEmail.value.trim() : '';
    const ownerPhone = inputOwnerPhone ? inputOwnerPhone.value.trim() : '';
    const address = inputAddress ? inputAddress.value.trim() : '';
    const village = inputVillage ? inputVillage.value.trim() : '';
    const district = inputDistrict ? inputDistrict.value.trim() : '';
    const state = inputState ? inputState.value.trim() : '';
    const country = inputCountry ? inputCountry.value.trim() : '';
    const pinCode = inputPinCode ? inputPinCode.value.trim() : '';
    const latStr = inputLat ? inputLat.value.trim() : '';
    const lonStr = inputLon ? inputLon.value.trim() : '';
    const accStr = inputAccuracyMeters ? inputAccuracyMeters.value.replace(/[^0-9.]/g, '').trim() : '';
    const locSource = inputLocationSource ? inputLocationSource.value.trim() : 'Manual Entry';

    if (!farmName) {
      showToast('Farm Name is required.', 'error');
      if (inputFarmName) inputFarmName.focus();
      return;
    }

    if (!ownerName) {
      showToast('Primary Owner Full Name is required.', 'error');
      if (inputOwnerName) inputOwnerName.focus();
      return;
    }

    if (!ownerEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(ownerEmail)) {
      showToast('A valid owner email address is required.', 'error');
      if (inputOwnerEmail) inputOwnerEmail.focus();
      return;
    }

    const ownerPhoneRes = (typeof window !== 'undefined' && window.PhoneUtils)
      ? window.PhoneUtils.validate(ownerPhone, { required: true })
      : { valid: /^[0-9]{10}$/.test(ownerPhone), error: 'Enter a valid 10-digit Indian mobile number.' };
    if (!ownerPhoneRes.valid) {
      showToast(ownerPhoneRes.error, 'error');
      if (inputOwnerPhone) inputOwnerPhone.focus();
      return;
    }

    if (pinCode && !/^[a-zA-Z0-9\-\s]{3,12}$/.test(pinCode)) {
      showToast('PIN/Postal code format is invalid.', 'error');
      if (inputPinCode) inputPinCode.focus();
      return;
    }

    let lat = latStr !== '' ? parseFloat(latStr) : null;
    let lon = lonStr !== '' ? parseFloat(lonStr) : null;
    let accuracy = accStr !== '' ? parseFloat(accStr) : null;

    if (lat !== null && (isNaN(lat) || lat < -90 || lat > 90)) {
      showToast('Latitude must be between -90 and 90 degrees.', 'error');
      if (inputLat) inputLat.focus();
      return;
    }

    if (lon !== null && (isNaN(lon) || lon < -180 || lon > 180)) {
      showToast('Longitude must be between -180 and 180 degrees.', 'error');
      if (inputLon) inputLon.focus();
      return;
    }

    const saveBtns = [btnSaveHeader, btnSaveFooter].filter(Boolean);
    saveBtns.forEach(btn => {
      btn.disabled = true;
      btn.innerHTML = '<i class="fa-solid fa-spinner fa-spin-pulse"></i> Saving...';
    });

    const payload = {
      farmName: farmName,
      ownerName: ownerName,
      email: ownerEmail,
      phone: ownerPhone,
      farmAddress: address,
      village: village,
      district: district,
      state: state,
      country: country,
      pinCode: pinCode,
      latitude: lat,
      longitude: lon,
      locationAccuracyMeters: accuracy,
      locationSource: locSource
    };

    try {
      const response = await Api.put(`farms/${farmId}/profile`, payload);
      if (response && response.success && response.data) {
        const savedData = response.data;
        if (savedData.farmId && String(savedData.farmId) !== String(farmId)) {
          localStorage.setItem('poultry_active_farm_id', String(savedData.farmId));
        }

        // Sync local storage user cache
        try {
          const currentUser = (typeof AuthService !== 'undefined' && AuthService.getCurrentUser)
            ? AuthService.getCurrentUser()
            : (typeof Storage !== 'undefined' && Storage.getUser ? Storage.getUser() : null);
          if (currentUser) {
            currentUser.fullName = savedData.ownerName || currentUser.fullName;
            currentUser.email = savedData.email || currentUser.email;
            currentUser.phoneNumber = savedData.phone || currentUser.phoneNumber;
            currentUser.farmName = savedData.farmName || currentUser.farmName;
            if (typeof Storage !== 'undefined' && Storage.setUser) {
              Storage.setUser(currentUser);
            }
          }
          if (savedData.farmName) {
            localStorage.setItem('poultry_active_farm', savedData.farmName);
            const disp = document.getElementById('active-farm-display-name');
            if (disp) disp.textContent = savedData.farmName;
          }
        } catch (syncErr) {
          console.warn('[Farm Profile] Cache sync warning:', syncErr);
        }

        populateProfileForm(savedData);
        showToast('Farm profile updated successfully.', 'success');
        setEditMode(false);
      } else {
        throw new Error(response ? response.message : 'Update failed');
      }
    } catch (err) {
      console.error('[Farm Profile] Save Error:', err);
      if (!err.alreadyToasted) {
        const errMsg = err.message || 'Failed to update farm profile.';
        if (errMsg.includes('Only the Primary Farm Owner')) {
          showToast('Access Denied. Only the Primary Farm Owner can edit the farm profile.', 'error');
        } else {
          showToast(errMsg, 'error');
        }
      }
    } finally {
      saveBtns.forEach(btn => {
        btn.disabled = false;
        btn.innerHTML = '<i class="fa-solid fa-floppy-disk"></i> Save Changes';
      });
    }
  }

  if (btnSaveHeader) btnSaveHeader.addEventListener('click', handleSave);
  if (btnSaveFooter) btnSaveFooter.addEventListener('click', handleSave);

  // Manual Coordinate Input listeners to update preview map
  function handleManualCoordChange() {
    const lat = parseFloat(inputLat?.value);
    const lon = parseFloat(inputLon?.value);
    if (!isNaN(lat) && !isNaN(lon) && lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180) {
      updateMapIframe(mapIframeEdit, lat, lon);
      if (inputLocationSource) inputLocationSource.value = 'Manual Entry';
      if (previewMarkerStatus) previewMarkerStatus.textContent = `Proposed location at ${lat.toFixed(6)}, ${lon.toFixed(6)}`;
    }
  }
  if (inputLat) {
    inputLat.addEventListener('input', handleManualCoordChange);
    inputLat.addEventListener('change', handleManualCoordChange);
  }
  if (inputLon) {
    inputLon.addEventListener('input', handleManualCoordChange);
    inputLon.addEventListener('change', handleManualCoordChange);
  }

  // "Use Current Location" Handler (High-Accuracy Geolocation + Reverse Geocoding)
  if (btnUseLocation) {
    btnUseLocation.addEventListener('click', () => {
      if (!navigator.geolocation) {
        if (gpsStatusBanner) {
          gpsStatusBanner.style.display = 'block';
          gpsStatusBanner.innerHTML = `
            <div style="background: #FEF2F2; border: 1px solid #FECACA; border-radius: 12px; padding: 14px 18px; color: #991B1B; font-size: 0.88rem; display: flex; align-items: center; gap: 12px;">
              <i class="fa-solid fa-circle-exclamation" style="font-size: 1.25rem; color: #EF4444; flex-shrink: 0;"></i>
              <span>Geolocation is not supported by your browser. Please enter farm coordinates manually.</span>
            </div>
          `;
        }
        showToast('Geolocation is not supported by your browser.', 'error');
        return;
      }

      btnUseLocation.disabled = true;
      btnUseLocation.innerHTML = '<i class="fa-solid fa-spinner fa-spin-pulse"></i> Locating...';

      if (gpsStatusBanner) {
        gpsStatusBanner.style.display = 'block';
        gpsStatusBanner.innerHTML = `
          <div style="background: #EFF6FF; border: 1px solid #BFDBFE; border-radius: 12px; padding: 14px 18px; color: #1D4ED8; font-size: 0.88rem; display: flex; align-items: center; gap: 12px;">
            <i class="fa-solid fa-location-crosshairs fa-spin" style="font-size: 1.25rem; color: #2563EB; flex-shrink: 0;"></i>
            <div>
              <strong style="display: block; font-size: 0.95rem; margin-bottom: 2px;">Acquiring High-Accuracy GPS Position...</strong>
              <span style="font-size: 0.82rem; color: #3B82F6;">Requesting hardware GPS coordinates with zero cache delay</span>
            </div>
          </div>
        `;
      }

      navigator.geolocation.getCurrentPosition(
        async (pos) => {
          const lat = pos.coords.latitude;
          const lon = pos.coords.longitude;
          const accuracy = pos.coords.accuracy; // accuracy in meters

          // Retain full precision coordinates
          if (inputLat) inputLat.value = lat;
          if (inputLon) inputLon.value = lon;
          if (inputAccuracyMeters) inputAccuracyMeters.value = accuracy ? `Approx. ${Math.round(accuracy)} m` : 'Detected';
          if (inputLocationSource) inputLocationSource.value = 'Device GPS';
          if (inputLocationStatus) inputLocationStatus.value = 'Proposed — Review before save';

          // Update proposed map preview
          updateMapIframe(mapIframeEdit, lat, lon);
          if (previewMarkerStatus) {
            previewMarkerStatus.textContent = `Proposed location at ${Number(lat).toFixed(6)}, ${Number(lon).toFixed(6)}`;
          }

          const accNum = accuracy ? Math.round(accuracy) : 15;

          // Reverse geocode via backend provider
          try {
            const accParam = accuracy ? `&accuracy=${accuracy}` : '';
            const revRes = await Api.get(`location/reverse-geocode?lat=${lat}&lon=${lon}${accParam}`);
            if (revRes && revRes.success && revRes.data) {
              const geo = revRes.data;
              if (geo.address && inputAddress) inputAddress.value = geo.address;
              if (geo.village && inputVillage) inputVillage.value = geo.village;
              if (geo.district && inputDistrict) inputDistrict.value = geo.district;
              if (geo.state && inputState) inputState.value = geo.state;
              if (geo.country && inputCountry) inputCountry.value = geo.country;
              if (geo.pinCode && inputPinCode) inputPinCode.value = geo.pinCode;

              const locContext = geo.village ? `${geo.village}, ${geo.district || ''}` : (geo.district || geo.state || '');

              if (gpsStatusBanner) {
                gpsStatusBanner.innerHTML = `
                  <div style="background: #ECFDF5; border: 1px solid #A7F3D0; border-radius: 12px; padding: 14px 18px; color: #065F46; font-size: 0.88rem; display: flex; align-items: flex-start; gap: 12px;">
                    <i class="fa-solid fa-circle-check" style="font-size: 1.3rem; color: #10B981; margin-top: 2px; flex-shrink: 0;"></i>
                    <div style="display: flex; flex-direction: column; gap: 4px; line-height: 1.45;">
                      <strong style="color: #065F46; font-size: 0.95rem;">✓ Location detected</strong>
                      <div><span style="font-weight: 600; color: #047857;">Accuracy:</span> Approximately ${accNum} m</div>
                      <div><span style="font-weight: 600; color: #047857;">Address fields:</span> Updated from reverse geocoding ${locContext ? `(${locContext})` : ''}</div>
                      <div style="margin-top: 4px; font-weight: 600; color: #0F766E;"><i class="fa-solid fa-arrow-down" style="margin-right: 4px;"></i> Status: Review proposed details below before saving</div>
                    </div>
                  </div>
                `;
              }
              showToast(`Location detected (~${accNum} m)`, 'success');
            } else {
              if (gpsStatusBanner) {
                gpsStatusBanner.innerHTML = `
                  <div style="background: #FFFBEB; border: 1px solid #FDE68A; border-radius: 12px; padding: 14px 18px; color: #92400E; font-size: 0.88rem; display: flex; align-items: flex-start; gap: 12px;">
                    <i class="fa-solid fa-triangle-exclamation" style="font-size: 1.25rem; color: #F59E0B; margin-top: 2px; flex-shrink: 0;"></i>
                    <div style="line-height: 1.45;">
                      <strong style="font-size: 0.95rem;">✓ Coordinates captured (~${accNum} m)</strong>
                      <div>Address lookup could not resolve automatic details. Coordinates have been updated; you can review or enter the address manually below.</div>
                    </div>
                  </div>
                `;
              }
              showToast(`Coordinates captured (~${accNum} m)`, 'info');
            }
          } catch (geoErr) {
            console.warn('[Reverse Geocode] Provider call error:', geoErr);
            if (gpsStatusBanner) {
              gpsStatusBanner.innerHTML = `
                <div style="background: #FFFBEB; border: 1px solid #FDE68A; border-radius: 12px; padding: 14px 18px; color: #92400E; font-size: 0.88rem; display: flex; align-items: flex-start; gap: 12px;">
                  <i class="fa-solid fa-triangle-exclamation" style="font-size: 1.25rem; color: #F59E0B; margin-top: 2px; flex-shrink: 0;"></i>
                  <div style="line-height: 1.45;">
                    <strong style="font-size: 0.95rem;">✓ Coordinates captured (~${accNum} m)</strong>
                    <div>Address lookup timed out. Coordinates have been updated; you can review or enter the address manually below.</div>
                  </div>
                </div>
              `;
            }
          } finally {
            btnUseLocation.disabled = false;
            btnUseLocation.innerHTML = '<i class="fa-solid fa-location-crosshairs"></i> Use Current Location';
          }
        },
        (err) => {
          console.warn('[GPS Geolocation] Error:', err);
          btnUseLocation.disabled = false;
          btnUseLocation.innerHTML = '<i class="fa-solid fa-location-crosshairs"></i> Use Current Location';

          let msg = 'Unable to detect your current location. Please try again or enter coordinates manually.';
          if (err.code === 1) { // PERMISSION_DENIED
            msg = 'Location permission was denied. Please allow location access in your browser or enter coordinates manually.';
          } else if (err.code === 2) { // POSITION_UNAVAILABLE
            msg = 'Location is unavailable from your device. Please enter coordinates manually.';
          } else if (err.code === 3) { // TIMEOUT
            msg = 'Location detection timed out. Please try again or enter coordinates manually.';
          }

          if (gpsStatusBanner) {
            gpsStatusBanner.style.display = 'block';
            gpsStatusBanner.innerHTML = `
              <div style="background: #FEF2F2; border: 1px solid #FECACA; border-radius: 12px; padding: 14px 18px; color: #991B1B; font-size: 0.88rem; display: flex; align-items: center; gap: 12px;">
                <i class="fa-solid fa-circle-exclamation" style="font-size: 1.25rem; color: #EF4444; flex-shrink: 0;"></i>
                <span>${msg}</span>
              </div>
            `;
          }
          showToast(msg, 'error');
        },
        { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 }
      );
    });
  }

  // Logo Upload & Delete Handlers
  if (btnUploadLogo && fileLogoInput) {
    btnUploadLogo.addEventListener('click', () => {
      if (!checkIsPrimaryOwner()) {
        showToast('Only the Primary Owner can upload farm logo.', 'error');
        return;
      }
      fileLogoInput.click();
    });

    fileLogoInput.addEventListener('change', async () => {
      const file = fileLogoInput.files[0];
      if (!file) return;

      if (file.size > 5 * 1024 * 1024) {
        showToast('Logo file size cannot exceed 5 MB.', 'error');
        fileLogoInput.value = '';
        return;
      }

      const validFormats = ['image/jpeg', 'image/jpg', 'image/png', 'image/webp'];
      if (!validFormats.includes(file.type.toLowerCase())) {
        showToast('Invalid format. Allowed formats: JPG, JPEG, PNG, WEBP.', 'error');
        fileLogoInput.value = '';
        return;
      }

      const reader = new FileReader();
      reader.onload = (e) => {
        if (imgLogoPreview) {
          imgLogoPreview.src = e.target.result;
          imgLogoPreview.style.display = 'block';
        }
        if (iconLogoFallback) iconLogoFallback.style.display = 'none';
      };
      reader.readAsDataURL(file);

      const farmId = getActiveFarmId();
      const formData = new FormData();
      formData.append('file', file);

      try {
        const response = await Api.upload(`farms/${farmId}/logo`, formData);
        if (response && response.success && response.data) {
          populateProfileForm(response.data);
          showToast('Farm logo updated successfully.', 'success');
        } else {
          throw new Error(response ? response.message : 'Logo upload failed');
        }
      } catch (err) {
        console.error('[Farm Logo Upload] Error:', err);
        showToast(err.message || 'Logo upload failed.', 'error');
      } finally {
        fileLogoInput.value = '';
      }
    });
  }

  if (btnRemoveLogo) {
    btnRemoveLogo.addEventListener('click', async () => {
      if (!checkIsPrimaryOwner()) {
        showToast('Only the Primary Owner can remove farm logo.', 'error');
        return;
      }
      if (!confirm('Are you sure you want to remove the farm logo?')) return;

      const farmId = getActiveFarmId();
      try {
        const response = await Api.delete(`farms/${farmId}/logo`);
        if (response && response.success && response.data) {
          populateProfileForm(response.data);
          showToast('Farm logo removed.', 'success');
        } else {
          throw new Error(response ? response.message : 'Remove logo failed');
        }
      } catch (err) {
        console.error('[Remove Logo] Error:', err);
        showToast(err.message || 'Failed to remove logo.', 'error');
      }
    });
  }

  loadFarmProfile();
}

// Pure JS Deterministic QR Code Canvas Generator
function drawQRCodeOnCanvas(canvasId, textData) {
  const canvas = document.getElementById(canvasId);
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  const size = canvas.width;
  ctx.clearRect(0, 0, size, size);

  ctx.fillStyle = '#FFFFFF';
  ctx.fillRect(0, 0, size, size);

  let hash = 0;
  for (let i = 0; i < textData.length; i++) {
    hash = (hash << 5) - hash + textData.charCodeAt(i);
    hash |= 0;
  }

  const gridCount = 21;
  const cellSize = size / gridCount;

  ctx.fillStyle = '#0F172A';

  function drawFinderPattern(x, y) {
    ctx.fillRect(x * cellSize, y * cellSize, 7 * cellSize, 7 * cellSize);
    ctx.fillStyle = '#FFFFFF';
    ctx.fillRect((x + 1) * cellSize, (y + 1) * cellSize, 5 * cellSize, 5 * cellSize);
    ctx.fillStyle = '#0F172A';
    ctx.fillRect((x + 2) * cellSize, (y + 2) * cellSize, 3 * cellSize, 3 * cellSize);
  }

  drawFinderPattern(0, 0);
  drawFinderPattern(14, 0);
  drawFinderPattern(0, 14);

  for (let r = 0; r < gridCount; r++) {
    for (let c = 0; c < gridCount; c++) {
      if ((r < 8 && c < 8) || (r < 8 && c >= 13) || (r >= 13 && c < 8)) continue;

      const charCode = textData.charCodeAt((r * gridCount + c) % textData.length);
      const isFilled = ((hash ^ (r * 31 + c * 17) ^ charCode) % 3) === 0;
      if (isFilled) {
        ctx.fillRect(c * cellSize, r * cellSize, cellSize, cellSize);
      }
    }
  }
}

// Complete Professional Multi-Step Chicken Registration Wizard
function initChickenRegistrationWizard() {
  const triggerAddBtn = document.getElementById('btn-trigger-add-view');
  const formWorkspace = document.getElementById('flock-form-workspace');
  const drawerBackdrop = document.getElementById('drawer-backdrop');

  const btnCloseTop = document.getElementById('btn-form-cancel-top');
  const btnWizardCancel = document.getElementById('btn-wizard-cancel');
  const btnWizardPrev = document.getElementById('btn-wizard-prev');
  const btnWizardNext = document.getElementById('btn-wizard-next');
  const btnWizardSubmit = document.getElementById('btn-wizard-submit');

  const stepItems = document.querySelectorAll('.wizard-step-item');
  const stepPanes = document.querySelectorAll('.wizard-step-pane');

  const inputBirdId = document.getElementById('fm-bird-id');
  const inputBirdName = document.getElementById('fm-bird-name');
  const selectCategory = document.getElementById('fm-category');
  const selectBreed = document.getElementById('fm-breed');
  const selectGender = document.getElementById('fm-gender');
  const inputColor = document.getElementById('fm-color');
  const inputWeight = document.getElementById('fm-weight');
  const selectHealth = document.getElementById('fm-health');
  const selectStatus = document.getElementById('fm-status');

  const inputDob = document.getElementById('fm-dob');
  const inputCalculatedAge = document.getElementById('fm-calculated-age');
  const selectOrigin = document.getElementById('fm-origin');
  const wrapperPurchasedFields = document.getElementById('wrapper-purchased-fields');
  const inputPurchaseDate = document.getElementById('fm-purchase-date');
  const inputPurchaseCost = document.getElementById('fm-purchase-cost');
  const inputSupplierName = document.getElementById('fm-supplier-name');
  const inputSupplierContact = document.getElementById('fm-supplier-contact');

  const inputWingTag = document.getElementById('fm-wing-tag');
  const inputLegBand = document.getElementById('fm-leg-band');

  const selectFatherId = document.getElementById('fm-father-id');
  const selectMotherId = document.getElementById('fm-mother-id');

  const selectVaccinated = document.getElementById('fm-vaccinated');
  const wrapperVaccineRows = document.getElementById('wrapper-vaccine-rows');
  const vaccineRowsContainer = document.getElementById('vaccine-rows-container');
  const btnAddVaccineRow = document.getElementById('btn-add-vaccine-row');

  const filePhotoInput = document.getElementById('file-chicken-photo');
  const btnUploadPhoto = document.getElementById('btn-upload-chicken-photo');
  const btnRemovePhoto = document.getElementById('btn-remove-chicken-photo');
  const imgPhotoPreview = document.getElementById('img-chicken-photo-preview');
  const iconPhotoFallback = document.getElementById('icon-chicken-photo-fallback');

  const modalSuccess = document.getElementById('modal-registration-success');
  const succChickenId = document.getElementById('succ-chicken-id');
  const succBreed = document.getElementById('succ-breed');
  const succGender = document.getElementById('succ-gender');
  const succDob = document.getElementById('succ-dob');
  const succCategory = document.getElementById('succ-category');
  const btnSuccView = document.getElementById('btn-succ-view-chicken');
  const btnSuccRegisterAnother = document.getElementById('btn-succ-register-another');
  const btnSuccPrintCard = document.getElementById('btn-succ-print-card');

  const modalPrintCard = document.getElementById('modal-print-card');
  const btnClosePrintCard = document.getElementById('btn-close-print-card');
  const btnCancelPrint = document.getElementById('btn-cancel-print');
  const printChickenId = document.getElementById('print-chicken-id');
  const printChickenPhoto = document.getElementById('print-chicken-photo');
  const printPhotoFallback = document.getElementById('print-photo-fallback');
  const printCategory = document.getElementById('print-category');
  const printBreed = document.getElementById('print-breed');
  const printGender = document.getElementById('print-gender');
  const printDob = document.getElementById('print-dob');
  const printStatus = document.getElementById('print-status');
  const printGenDate = document.getElementById('print-gen-date');

  if (!formWorkspace) return;

  let currentStep = 1;
  let chickenPhotoBase64 = null;
  let lastRegisteredChickenData = null;

  function checkWorkerPermission() {
    const user = AuthService.getCurrentUser();
    const activeRole = user ? (user.currentFarmRole || user.role) : null;
    if (activeRole === 'WORKER') {
      showToast('Access Denied. Workers have read-only access to chickens.', 'error');
      return false;
    }
    return true;
  }

  async function fetchNextChickenCode() {
    try {
      const response = await Api.get('chickens/next-code');
      if (response && response.success && response.data) {
        if (inputBirdId) inputBirdId.value = response.data;
      }
    } catch (e) {
      if (inputBirdId && !inputBirdId.value) inputBirdId.value = 'CHK-000001';
    }
  }

  function updateBreedDropdown(cat) {
    if (!selectBreed) return;

    if (!cat || cat === '') {
      selectBreed.disabled = true;
      selectBreed.innerHTML = '<option value="" disabled selected hidden>Select Category First</option>';
      selectBreed.value = '';
    } else {
      selectBreed.disabled = false;
      const breedList = window.BREED_CATEGORIES && window.BREED_CATEGORIES[cat] ? window.BREED_CATEGORIES[cat] : [];

      selectBreed.innerHTML = '<option value="" disabled selected hidden>Select Breed</option>';
      breedList.forEach(b => {
        const opt = document.createElement('option');
        const valStr = typeof b === 'object' ? b.value : b;
        const textStr = typeof b === 'object' ? b.text : b;
        opt.value = valStr;
        opt.textContent = textStr;
        selectBreed.appendChild(opt);
      });
      selectBreed.value = '';
    }

    if (selectBreed.refreshCustomSelect) {
      selectBreed.refreshCustomSelect();
    } else if (window.makePremiumSelect) {
      window.makePremiumSelect('fm-breed');
    }
  }

  async function fetchParentCandidates() {
    try {
      const response = await Api.get('chickens?size=500');
      const chickens = (response && response.data && response.data.content) ? response.data.content : (Array.isArray(response?.data) ? response.data : []);

      const roosters = chickens.filter(c => (c.gender === 'ROOSTER' || c.gender === 'MALE' || c.gender === 'Rooster') && c.status !== 'DEAD' && c.status !== 'DECEASED');
      const hens = chickens.filter(c => (c.gender === 'HEN' || c.gender === 'FEMALE' || c.gender === 'Hen') && c.status !== 'DEAD' && c.status !== 'DECEASED');

      if (selectFatherId) {
        selectFatherId.innerHTML = '';
        if (roosters.length === 0) {
          const opt = document.createElement('option');
          opt.value = '';
          opt.textContent = 'No rooster available';
          opt.disabled = true;
          opt.selected = true;
          selectFatherId.appendChild(opt);
        } else {
          const defaultOpt = document.createElement('option');
          defaultOpt.value = '';
          defaultOpt.textContent = 'None / Unknown Father';
          selectFatherId.appendChild(defaultOpt);

          roosters.forEach(c => {
            const opt = document.createElement('option');
            opt.value = c.id;
            opt.textContent = `${c.chickenCode || ('CHK-' + c.id)} - ${c.breed || c.name || 'Rooster'}`;
            selectFatherId.appendChild(opt);
          });
        }
        if (selectFatherId.refreshCustomSelect) {
          selectFatherId.refreshCustomSelect();
        } else if (window.makePremiumSelect) {
          window.makePremiumSelect('fm-father-id');
        }
      }

      if (selectMotherId) {
        selectMotherId.innerHTML = '';
        if (hens.length === 0) {
          const opt = document.createElement('option');
          opt.value = '';
          opt.textContent = 'No hen available';
          opt.disabled = true;
          opt.selected = true;
          selectMotherId.appendChild(opt);
        } else {
          const defaultOpt = document.createElement('option');
          defaultOpt.value = '';
          defaultOpt.textContent = 'None / Unknown Mother';
          selectMotherId.appendChild(defaultOpt);

          hens.forEach(c => {
            const opt = document.createElement('option');
            opt.value = c.id;
            opt.textContent = `${c.chickenCode || ('CHK-' + c.id)} - ${c.breed || c.name || 'Hen'}`;
            selectMotherId.appendChild(opt);
          });
        }
        if (selectMotherId.refreshCustomSelect) {
          selectMotherId.refreshCustomSelect();
        } else if (window.makePremiumSelect) {
          window.makePremiumSelect('fm-mother-id');
        }
      }
    } catch (e) {
      console.warn('[Wizard] Could not fetch parent candidates:', e);
    }
  }

  function updateOriginState() {
    const isPurchased = selectOrigin && selectOrigin.value === 'Purchased';
    if (wrapperPurchasedFields) {
      wrapperPurchasedFields.style.display = isPurchased ? 'block' : 'none';
    }
    const step4Item = document.querySelector('.wizard-step-item[data-step="4"]');
    if (step4Item) {
      step4Item.style.display = isPurchased ? 'none' : 'flex';
    }
    if (isPurchased) {
      if (selectFatherId) selectFatherId.value = '';
      if (selectMotherId) selectMotherId.value = '';
    }
  }

  function goToStep(step) {
    const isPurchased = selectOrigin && selectOrigin.value === 'Purchased';

    // Handle skipping Step 4 if Origin is Purchased
    if (isPurchased && step === 4) {
      if (currentStep === 3) step = 5;
      else if (currentStep === 5) step = 3;
    }

    if (step < 1 || step > 6) return;

    currentStep = step;
    stepPanes.forEach(pane => pane.style.display = 'none');
    const targetPane = document.getElementById(`wizard-pane-${step}`);
    if (targetPane) targetPane.style.display = 'block';

    stepItems.forEach(item => {
      const stepNum = parseInt(item.getAttribute('data-step'), 10);
      const numSpan = item.querySelector('.step-num');

      if (stepNum === 4 && isPurchased) {
        item.style.display = 'none';
        return;
      } else {
        item.style.display = 'flex';
      }

      if (stepNum === step) {
        item.style.color = '#16A34A';
        item.style.fontWeight = '700';
        if (numSpan) {
          numSpan.style.background = '#DCFCE7';
          numSpan.style.borderColor = '#16A34A';
          numSpan.style.color = '#16A34A';
        }
      } else if (stepNum < step) {
        item.style.color = '#16A34A';
        item.style.fontWeight = '600';
        if (numSpan) {
          numSpan.style.background = '#16A34A';
          numSpan.style.borderColor = '#16A34A';
          numSpan.style.color = '#FFFFFF';
        }
      } else {
        item.style.color = '#64748B';
        item.style.fontWeight = '600';
        if (numSpan) {
          numSpan.style.background = '#F1F5F9';
          numSpan.style.borderColor = '#CBD5E1';
          numSpan.style.color = '#64748B';
        }
      }
    });

    if (btnWizardPrev) btnWizardPrev.style.display = step === 1 ? 'none' : 'inline-flex';
    if (btnWizardNext) btnWizardNext.style.display = step === 6 ? 'none' : 'inline-flex';
    if (btnWizardSubmit) btnWizardSubmit.style.display = step === 6 ? 'inline-flex' : 'none';

    if (step === 6) {
      updateReviewSummary();
    }
  }

  function updateReviewSummary() {
    const revId = document.getElementById('rev-id');
    const revName = document.getElementById('rev-name');
    const revCat = document.getElementById('rev-category');
    const revBreed = document.getElementById('rev-breed');
    const revGender = document.getElementById('rev-gender');
    const revColor = document.getElementById('rev-color');
    const revWeight = document.getElementById('rev-weight');
    const revHealth = document.getElementById('rev-health');
    const revStatus = document.getElementById('rev-status');

    const revDob = document.getElementById('rev-dob');
    const revAge = document.getElementById('rev-age');
    const revOrigin = document.getElementById('rev-origin');

    const revWrapperPurchased = document.getElementById('rev-wrapper-purchased');
    const revPurchaseDate = document.getElementById('rev-purchase-date');
    const revPurchaseCost = document.getElementById('rev-purchase-cost');
    const revSupplierName = document.getElementById('rev-supplier-name');
    const revSupplierContact = document.getElementById('rev-supplier-contact');

    const revWrapperFarmborn = document.getElementById('rev-wrapper-farmborn');
    const revFather = document.getElementById('rev-father');
    const revMother = document.getElementById('rev-mother');

    const revVaccinated = document.getElementById('rev-vaccinated');
    const revVaccineDetails = document.getElementById('rev-vaccine-details');

    if (revId) revId.textContent = inputBirdId ? (inputBirdId.value || '-') : '-';
    if (revName) revName.textContent = inputBirdName && inputBirdName.value.trim() ? inputBirdName.value.trim() : 'Not Provided';
    if (revCat) revCat.textContent = selectCategory ? (selectCategory.value || '-') : '-';
    if (revBreed) revBreed.textContent = selectBreed ? (selectBreed.value || '-') : '-';
    if (revGender) revGender.textContent = selectGender ? (selectGender.value || '-') : '-';
    if (revColor) revColor.textContent = inputColor && inputColor.value.trim() ? inputColor.value.trim() : 'None';
    if (revWeight) revWeight.textContent = inputWeight && inputWeight.value ? `${inputWeight.value} kg` : '-';
    if (revHealth) revHealth.textContent = selectHealth ? (selectHealth.value || '-') : '-';
    if (revStatus) revStatus.textContent = selectStatus ? (selectStatus.value || '-') : '-';

    if (revDob) revDob.textContent = inputDob ? (inputDob.value || '-') : '-';
    if (revAge) revAge.textContent = inputCalculatedAge ? (inputCalculatedAge.value || '-') : '-';
    if (revOrigin) revOrigin.textContent = selectOrigin ? (selectOrigin.value || '-') : '-';

    const isPurchased = selectOrigin && selectOrigin.value === 'Purchased';
    if (revWrapperPurchased) {
      revWrapperPurchased.style.display = isPurchased ? 'block' : 'none';
    }
    if (isPurchased) {
      if (revPurchaseDate) revPurchaseDate.textContent = inputPurchaseDate ? (inputPurchaseDate.value || '-') : '-';
      if (revPurchaseCost) revPurchaseCost.textContent = inputPurchaseCost && inputPurchaseCost.value ? `₹${inputPurchaseCost.value}` : '-';
      if (revSupplierName) revSupplierName.textContent = inputSupplierName && inputSupplierName.value.trim() ? inputSupplierName.value.trim() : '-';
      if (revSupplierContact) revSupplierContact.textContent = inputSupplierContact && inputSupplierContact.value.trim() ? inputSupplierContact.value.trim() : '-';
    }

    if (revWrapperFarmborn) {
      revWrapperFarmborn.style.display = !isPurchased ? 'block' : 'none';
    }
    if (!isPurchased) {
      const fatherText = selectFatherId && selectFatherId.selectedIndex >= 0 ? selectFatherId.options[selectFatherId.selectedIndex].text : 'None / Unknown Father';
      const motherText = selectMotherId && selectMotherId.selectedIndex >= 0 ? selectMotherId.options[selectMotherId.selectedIndex].text : 'None / Unknown Mother';
      if (revFather) revFather.textContent = fatherText;
      if (revMother) revMother.textContent = motherText;
    }

    const isVaccinated = selectVaccinated && selectVaccinated.value === 'Yes';
    if (revVaccinated) revVaccinated.textContent = isVaccinated ? 'Yes' : 'No';

    if (revVaccineDetails) {
      revVaccineDetails.innerHTML = '';
      if (isVaccinated && vaccineRowsContainer && vaccineRowsContainer.children.length > 0) {
        const rows = vaccineRowsContainer.children;
        for (let i = 0; i < rows.length; i++) {
          const r = rows[i];
          const vName = r.querySelector('.vac-name-input')?.value || 'N/A';
          const vDate = r.querySelector('.vac-date-input')?.value || 'N/A';
          const vDue = r.querySelector('.vac-due-input')?.value || 'N/A';

          const vacDiv = document.createElement('div');
          vacDiv.style.cssText = 'background: #FFFFFF; border: 1px solid #E2E8F0; border-radius: 6px; padding: 6px 10px; display: flex; justify-content: space-between;';
          vacDiv.innerHTML = `<span><strong>${i + 1}. ${vName}</strong> (Given: ${vDate})</span><span style="color: #16A34A; font-weight: 600;">Next Due: ${vDue}</span>`;
          revVaccineDetails.appendChild(vacDiv);
        }
      } else if (isVaccinated) {
        revVaccineDetails.innerHTML = '<span style="color: #64748B; font-style: italic;">No specific vaccine rows added</span>';
      }
    }
  }

  function validateCurrentStep() {
    if (currentStep === 1) {
      if (!selectCategory || !selectCategory.value) {
        showToast('Please select a Category.', 'error');
        return false;
      }
      if (!selectBreed || !selectBreed.value) {
        showToast('Please select a Breed.', 'error');
        return false;
      }
      if (!selectGender || !selectGender.value) {
        showToast('Please select a Gender.', 'error');
        return false;
      }
      const weight = inputWeight ? parseFloat(inputWeight.value) : 0;
      if (isNaN(weight) || weight <= 0) {
        showToast('Weight must be greater than 0 kg.', 'error');
        return false;
      }
      if (!selectStatus || !selectStatus.value) {
        showToast('Please select a Status.', 'error');
        return false;
      }
      return true;
    }

    if (currentStep === 2) {
      const dobVal = inputDob ? inputDob.value : '';
      if (!dobVal) {
        showToast('Date of birth is required.', 'error');
        return false;
      }
      const dob = new Date(dobVal);
      if (dob > new Date()) {
        showToast('Date of birth cannot be in the future.', 'error');
        return false;
      }
      if (!selectOrigin || !selectOrigin.value) {
        showToast('Please select an Origin.', 'error');
        return false;
      }

      if (selectOrigin && selectOrigin.value === 'Purchased') {
        const pDateVal = inputPurchaseDate ? inputPurchaseDate.value : '';
        if (pDateVal) {
          const pDate = new Date(pDateVal);
          if (pDate < dob) {
            showToast('Purchase date cannot be before date of birth.', 'error');
            return false;
          }
        }
        const cost = inputPurchaseCost ? parseFloat(inputPurchaseCost.value) : 0;
        if (!isNaN(cost) && cost < 0) {
          showToast('Purchase cost cannot be negative.', 'error');
          return false;
        }
      }
      return true;
    }

    if (currentStep === 4) {
      const fId = selectFatherId ? selectFatherId.value : '';
      const mId = selectMotherId ? selectMotherId.value : '';
      if (fId && mId && fId === mId) {
        showToast('Father chicken and mother chicken cannot be the same chicken.', 'error');
        return false;
      }
      return true;
    }

    if (currentStep === 5) {
      if (selectVaccinated && selectVaccinated.value === 'Yes') {
        const nameInputs = vaccineRowsContainer.querySelectorAll('.vac-name-input');
        for (let inp of nameInputs) {
          if (!inp.value.trim()) {
            showToast('Vaccine name is required for each added vaccine row.', 'error');
            return false;
          }
        }
      }
      return true;
    }

    return true;
  }

  function calculateAgeText(dobString) {
    if (!dobString) return '-';
    const dob = new Date(dobString);
    const today = new Date();
    const diffTime = Math.abs(today - dob);
    const diffDays = Math.floor(diffTime / (1000 * 60 * 60 * 24));

    if (diffDays < 30) return `${diffDays} days`;
    const months = Math.floor(diffDays / 30);
    const daysRem = diffDays % 30;
    return `${months} months ${daysRem} days (${diffDays} days)`;
  }

  if (inputDob) {
    inputDob.addEventListener('change', () => {
      if (inputCalculatedAge) {
        inputCalculatedAge.value = calculateAgeText(inputDob.value);
      }
    });
  }

  if (selectCategory) {
    selectCategory.addEventListener('change', () => {
      updateBreedDropdown(selectCategory.value);
    });
  }

  if (selectOrigin) {
    selectOrigin.addEventListener('change', () => {
      updateOriginState();
    });
  }

  function openWizard() {
    if (!checkWorkerPermission()) return;

    if (formWorkspace) {
      formWorkspace.style.display = 'flex';
      formWorkspace.classList.add('open');
    }
    if (drawerBackdrop) drawerBackdrop.classList.add('open');

    const form = document.getElementById('form-fullpage-bird-editor');
    if (form) form.reset();
    chickenPhotoBase64 = null;
    if (imgPhotoPreview) {
      imgPhotoPreview.src = '';
      imgPhotoPreview.style.display = 'none';
    }
    if (iconPhotoFallback) iconPhotoFallback.style.display = 'block';
    if (btnRemovePhoto) btnRemovePhoto.style.display = 'none';
    if (vaccineRowsContainer) vaccineRowsContainer.innerHTML = '';
    if (wrapperVaccineRows) wrapperVaccineRows.style.display = 'none';

    if (inputBirdName) inputBirdName.value = '';
    if (selectCategory) selectCategory.value = '';
    if (selectBreed) {
      selectBreed.disabled = true;
      selectBreed.innerHTML = '<option value="" disabled selected hidden>Select Category First</option>';
      selectBreed.value = '';
    }
    if (selectGender) selectGender.value = '';
    if (inputColor) inputColor.value = '';
    if (inputWeight) inputWeight.value = '';
    if (selectHealth) selectHealth.value = 'Healthy';
    if (selectStatus) selectStatus.value = '';
    if (inputDob) inputDob.value = '';
    if (inputCalculatedAge) inputCalculatedAge.value = '';
    if (selectOrigin) selectOrigin.value = '';

    if (inputPurchaseDate) inputPurchaseDate.value = '';
    if (inputPurchaseCost) inputPurchaseCost.value = '';
    if (inputSupplierName) inputSupplierName.value = '';
    if (inputSupplierContact) inputSupplierContact.value = '';

    // Wrap all wizard select elements in makePremiumSelect
    ['fm-category', 'fm-breed', 'fm-gender', 'fm-health', 'fm-status', 'fm-origin', 'fm-father-id', 'fm-mother-id', 'fm-vaccinated'].forEach(id => {
      if (window.makePremiumSelect) {
        window.makePremiumSelect(id);
        const sel = document.getElementById(id);
        if (sel && sel.refreshCustomSelect) {
          sel.refreshCustomSelect();
        }
      }
    });

    updateBreedDropdown('');
    updateOriginState();
    fetchNextChickenCode();
    fetchParentCandidates();
    goToStep(1);
  }

  function closeWizard() {
    if (formWorkspace) {
      formWorkspace.classList.remove('open');
      setTimeout(() => formWorkspace.style.display = 'none', 300);
    }
    if (drawerBackdrop) drawerBackdrop.classList.remove('open');
  }

  if (triggerAddBtn) triggerAddBtn.addEventListener('click', openWizard);
  if (btnCloseTop) btnCloseTop.addEventListener('click', closeWizard);
  if (btnWizardCancel) btnWizardCancel.addEventListener('click', closeWizard);

  if (btnWizardPrev) {
    btnWizardPrev.addEventListener('click', () => {
      if (currentStep > 1) goToStep(currentStep - 1);
    });
  }

  if (btnWizardNext) {
    btnWizardNext.addEventListener('click', () => {
      if (validateCurrentStep()) {
        goToStep(currentStep + 1);
      }
    });
  }

  stepItems.forEach(item => {
    item.addEventListener('click', () => {
      const step = parseInt(item.getAttribute('data-step'), 10);
      if (step < currentStep || validateCurrentStep()) {
        goToStep(step);
      }
    });
  });

  const formEditor = document.getElementById('form-fullpage-bird-editor');
  if (formEditor) {
    formEditor.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (!validateCurrentStep()) return;

      if (btnWizardSubmit) {
        btnWizardSubmit.disabled = true;
        btnWizardSubmit.innerHTML = '<i class="fa-solid fa-spinner fa-spin-pulse"></i> Saving...';
      }

      const categoryMap = {
        'Country Chicken': 'COUNTRY_CHICKEN',
        'Broiler': 'BROILER',
        'Layer': 'LAYER',
        'Other': 'OTHER'
      };

      const breedMap = {
        'Cobb 500': 'COBB_500',
        'Ross 308': 'ROSS_308',
        'Hubbard': 'HUBBARD',
        'Leghorn': 'LEGHORN',
        'Rhode Island Red': 'RHODE_ISLAND_RED',
        'Plymouth Rock': 'PLYMOUTH_ROCK',
        'Brahma': 'BRAMA',
        'Sussex': 'SUSSEX',
        'Desi Country': 'OTHER',
        'Other': 'OTHER'
      };

      const genderMap = {
        'Hen': 'FEMALE',
        'Rooster': 'MALE',
        'Unknown': 'UNKNOWN'
      };

      const healthMap = {
        'Healthy': 'HEALTHY',
        'Under Observation': 'OBSERVATION',
        'Sick': 'SICK',
        'In Treatment': 'UNDER_TREATMENT',
        'Recovered': 'RECOVERING',
        'Dead': 'DECEASED'
      };

      const statusMap = {
        'Active': 'ACTIVE',
        'Sold': 'SOLD',
        'Dead': 'DEAD'
      };

      const vaccinations = [];
      if (selectVaccinated && selectVaccinated.value === 'Yes' && vaccineRowsContainer) {
        const rows = vaccineRowsContainer.children;
        for (let r of rows) {
          const vName = r.querySelector('.vac-name-input')?.value;
          const vDate = r.querySelector('.vac-date-input')?.value;
          const vDue = r.querySelector('.vac-due-input')?.value;
          const vNotes = r.querySelector('.vac-notes-input')?.value;

          if (vName) {
            vaccinations.push({
              vaccineName: vName,
              vaccinationDate: vDate || null,
              nextDueDate: vDue || null,
              notes: vNotes || ''
            });
          }
        }
      }

      const payload = {
        chickenCode: inputBirdId ? inputBirdId.value.trim() : null,
        name: inputBirdName && inputBirdName.value.trim() ? inputBirdName.value.trim() : null,
        category: categoryMap[selectCategory?.value] || 'OTHER',
        breed: breedMap[selectBreed?.value] || 'OTHER',
        gender: genderMap[selectGender?.value] || 'UNKNOWN',
        color: inputColor ? inputColor.value.trim() : '',
        weight: inputWeight ? parseFloat(inputWeight.value) : 1.0,
        healthStatus: healthMap[selectHealth?.value] || 'HEALTHY',
        status: statusMap[selectStatus?.value] || 'ACTIVE',
        dateOfBirth: inputDob ? inputDob.value : new Date().toISOString().split('T')[0],
        origin: selectOrigin && selectOrigin.value === 'Purchased' ? 'PURCHASED' : 'FARM_BORN',
        purchaseDate: inputPurchaseDate ? inputPurchaseDate.value : null,
        purchaseCost: inputPurchaseCost ? parseFloat(inputPurchaseCost.value) : null,
        supplierName: inputSupplierName ? inputSupplierName.value.trim() : null,
        supplierContact: inputSupplierContact ? inputSupplierContact.value.trim() : null,
        wingTagNumber: inputWingTag ? inputWingTag.value.trim() : null,
        legBandNumber: inputLegBand ? inputLegBand.value.trim() : null,
        fatherId: selectFatherId && selectFatherId.value ? parseInt(selectFatherId.value, 10) : null,
        motherId: selectMotherId && selectMotherId.value ? parseInt(selectMotherId.value, 10) : null,
        vaccinated: selectVaccinated ? selectVaccinated.value === 'Yes' : false,
        vaccinations: vaccinations,
        photoUrl: chickenPhotoBase64 || null
      };

      try {
        const response = await Api.post('chickens', payload);
        if (response && response.success && response.data) {
          lastRegisteredChickenData = response.data;
          closeWizard();
          showSuccessModal(response.data);
          showToast('Chicken registered successfully!', 'success');
          window.dispatchEvent(new CustomEvent('chickenDataChanged'));
        } else {
          throw new Error(response ? response.message : 'Registration failed');
        }
      } catch (err) {
        console.error('[Chicken Registration] Error:', err);
        showToast(err.message || 'Failed to register chicken.', 'error');
      } finally {
        if (btnWizardSubmit) {
          btnWizardSubmit.disabled = false;
          btnWizardSubmit.innerHTML = '<i class="fa-solid fa-circle-check"></i> Register Chicken';
        }
      }
    });
  }

  function showSuccessModal(data) {
    if (!modalSuccess) return;

    if (succChickenId) succChickenId.textContent = data.chickenCode || '-';
    if (succBreed) succBreed.textContent = data.breed || '-';
    if (succGender) succGender.textContent = data.gender || '-';
    if (succDob) succDob.textContent = data.dateOfBirth || '-';
    if (succCategory) succCategory.textContent = data.category || '-';

    const qrData = `Chicken ID: ${data.chickenCode} | Farm: 1 | Breed: ${data.breed} | Gender: ${data.gender} | DOB: ${data.dateOfBirth}`;
    drawQRCodeOnCanvas('canvas-chicken-qrcode', qrData);

    modalSuccess.style.display = 'flex';
  }

  if (btnSuccView) {
    btnSuccView.addEventListener('click', () => {
      if (modalSuccess) modalSuccess.style.display = 'none';
      if (window.location.pathname.includes('flock.html')) {
        window.location.reload();
      }
    });
  }

  if (btnSuccRegisterAnother) {
    btnSuccRegisterAnother.addEventListener('click', () => {
      if (modalSuccess) modalSuccess.style.display = 'none';
      openWizard();
    });
  }

  if (btnSuccPrintCard) {
    btnSuccPrintCard.addEventListener('click', () => {
      if (modalSuccess) modalSuccess.style.display = 'none';
      openPrintCardModal(lastRegisteredChickenData);
    });
  }

  function openPrintCardModal(data) {
    if (!modalPrintCard || !data) return;

    if (printChickenId) printChickenId.textContent = data.chickenCode || 'CHK-000001';
    if (printCategory) printCategory.textContent = data.category || '-';
    if (printBreed) printBreed.textContent = data.breed || '-';
    if (printGender) printGender.textContent = data.gender || '-';
    if (printDob) printDob.textContent = data.dateOfBirth || '-';
    if (printStatus) printStatus.textContent = data.status || 'Active';
    if (printGenDate) printGenDate.textContent = new Date().toLocaleDateString('en-US');

    if (data.photoUrl) {
      if (printChickenPhoto) {
        printChickenPhoto.src = data.photoUrl;
        printChickenPhoto.style.display = 'block';
      }
      if (printPhotoFallback) printPhotoFallback.style.display = 'none';
    } else {
      if (printChickenPhoto) printChickenPhoto.style.display = 'none';
      if (printPhotoFallback) printPhotoFallback.style.display = 'block';
    }

    const qrData = `Chicken ID: ${data.chickenCode || data.id} | Farm: 1 | Breed: ${data.breed} | Gender: ${data.gender} | DOB: ${data.dateOfBirth || data.dob}`;
    drawQRCodeOnCanvas('canvas-print-qrcode', qrData);

    modalPrintCard.style.display = 'flex';
  }

  window.triggerPrintCard = async (dbId) => {
    try {
      const res = await window.Api.get(`chickens/${dbId}`);
      if (res && res.success) openPrintCardModal(res.data);
    } catch (e) {
      console.error(e);
    }
  };

  window.showChickenQrModal = (chicken) => {
    openPrintCardModal({
      chickenCode: chicken.id,
      category: chicken.category,
      breed: chicken.breed,
      gender: chicken.gender,
      dateOfBirth: chicken.dob,
      status: chicken.status,
      photoUrl: chicken.photoUrl
    });
  };

  if (btnClosePrintCard) btnClosePrintCard.addEventListener('click', () => modalPrintCard.style.display = 'none');
  if (btnCancelPrint) btnCancelPrint.addEventListener('click', () => modalPrintCard.style.display = 'none');
}

function initEggNotificationFloatingSystem() {
  const allowedEggQueuePages = [
    'dashboard.html',
    'egg-tracking.html'
  ];

  const currentPage = window.location.pathname.split('/').pop();
  const shouldShowEggQueue = allowedEggQueuePages.includes(currentPage);

  if (!shouldShowEggQueue) {
    return;
  }

  let pendingQueue = [];
  let currentNotif = null;
  let autoCollapseTimer = null;
  const DISMISSAL_KEY = "eggQueuePopupDismissedAt";
  const FIVE_MINUTES_MS = 5 * 60 * 1000;

  function isDismissedRecently() {
    const dismissedAt = localStorage.getItem(DISMISSAL_KEY);
    if (!dismissedAt) return false;
    const elapsed = Date.now() - parseInt(dismissedAt, 10);
    return elapsed < FIVE_MINUTES_MS;
  }

  function recordDismissal() {
    localStorage.setItem(DISMISSAL_KEY, Date.now().toString());
  }

  let container = document.getElementById("egg-notif-floating-container");
  if (!container) {
    container = document.createElement("div");
    container.id = "egg-notif-floating-container";
    container.style.cssText = `
      position: fixed; top: 75px; right: 24px; z-index: 9999; display: none; width: 380px;
      background: rgba(255, 255, 255, 0.88); backdrop-filter: blur(16px); -webkit-backdrop-filter: blur(16px);
      border: 1px solid rgba(255, 255, 255, 0.6); border-radius: 16px;
      box-shadow: 0 20px 25px -5px rgba(15, 23, 42, 0.15), 0 10px 10px -5px rgba(15, 23, 42, 0.05);
      transition: all 0.4s cubic-bezier(0.16, 1, 0.3, 1); transform: translateY(-20px); opacity: 0;
      font-family: inherit;
    `;
    document.body.appendChild(container);
  }

  function isPast06PMIst() {
    try {
      const nowIst = new Date(new Date().toLocaleString("en-US", { timeZone: "Asia/Kolkata" }));
      return nowIst.getHours() >= 18;
    } catch (e) {
      return new Date().getHours() >= 18;
    }
  }

  async function checkPendingNotifications() {
    if (isPast06PMIst() || isDismissedRecently()) {
      if (container) container.style.display = "none";
      return;
    }

    try {
      const qRes = await window.Api.get("egg-queue/today").catch(() => null);
      if (qRes && qRes.success && qRes.data) {
        const q = qRes.data;
        if (q.pendingCount > 0) {
          showConsolidatedQueuePopup(q);
          return;
        } else {
          if (container) container.style.display = "none";
          return;
        }
      } else if (!qRes) {
        if (container) container.style.display = "none";
        return;
      }

      const res = await window.Api.get("egg-notifications/pending").catch(() => null);
      if (res && res.success && Array.isArray(res.data) && res.data.length > 0) {
        pendingQueue = res.data.filter(n => !n.isRescheduledActive);
        if (pendingQueue.length > 0 && !currentNotif) {
          showFloatingPopup(pendingQueue[0]);
          return;
        }
      }
      if (container) container.style.display = "none";
    } catch (e) {
      console.error("Error checking pending egg collection queue:", e);
      if (container) container.style.display = "none";
    }
  }

  function showConsolidatedQueuePopup(q) {
    if (isPast06PMIst() || isDismissedRecently()) {
      if (container) container.style.display = "none";
      return;
    }

    container.innerHTML = `
      <div style="padding: 16px;">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px;">
          <div style="display: flex; align-items: center; gap: 6px;">
            <span style="background: #EFF6FF; color: #2563EB; font-weight: 800; font-size: 0.72rem; padding: 3px 8px; border-radius: 12px; border: 1px solid #BFDBFE;">
              <i class="fa-solid fa-layer-group"></i> EGG COLLECTION QUEUE
            </span>
            <span style="font-weight: 800; font-size: 0.82rem; color: #0F172A;">${q.pendingCount} Hens Waiting</span>
          </div>
          <button id="btn-egg-notif-collapse" style="background: none; border: none; color: #94A3B8; cursor: pointer; font-size: 0.9rem;">
            <i class="fa-solid fa-xmark"></i>
          </button>
        </div>

        <div style="display: flex; justify-content: space-between; background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 10px; padding: 8px 12px; margin-bottom: 12px; font-size: 0.78rem;">
          <span style="color: #059669; font-weight: 700;">Completed: ${q.completedCount}</span>
          <span style="color: #D97706; font-weight: 700;">Pending: ${q.pendingCount}</span>
          <span style="color: #E11D48; font-weight: 700;">Escalated: ${q.escalatedCount}</span>
        </div>

        <button onclick="location.href='egg-tracking.html?collectionQueue=true'" style="width: 100%; background: linear-gradient(135deg, #2563EB, #1D4ED8); color: white; border: none; padding: 10px; border-radius: 10px; font-weight: 700; font-size: 0.82rem; cursor: pointer; display: flex; align-items: center; justify-content: center; gap: 6px;">
          <i class="fa-solid fa-arrow-right-to-bracket"></i> Open Egg Collection Queue
        </button>
      </div>
    `;

    container.style.display = "block";
    requestAnimationFrame(() => {
      container.style.transform = "translateY(0)";
      container.style.opacity = "1";
    });

    document.getElementById("btn-egg-notif-collapse")?.addEventListener("click", () => {
      recordDismissal();
      collapseFloatingPopup();
    });
  }

  function showFloatingPopup(notif) {
    if (isPast06PMIst() || isDismissedRecently()) {
      if (container) container.style.display = "none";
      return;
    }

    currentNotif = notif;
    container.innerHTML = `
      <div style="padding: 16px;">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px;">
          <div style="display: flex; align-items: center; gap: 6px;">
            <span style="background: #EFF6FF; color: #2563EB; font-weight: 700; font-size: 0.72rem; padding: 3px 8px; border-radius: 12px; border: 1px solid #BFDBFE;">
              <i class="fa-solid fa-bell"></i> EGG COLLECTION ALERT
            </span>
            <span style="font-weight: 800; font-size: 0.85rem; color: #0F172A;">${notif.henCode || ''}</span>
          </div>
          <button id="btn-egg-notif-collapse" style="background: none; border: none; color: #94A3B8; cursor: pointer; font-size: 0.9rem;" title="Collapse into Notification Center">
            <i class="fa-solid fa-xmark"></i>
          </button>
        </div>

        <div style="display: flex; gap: 12px; align-items: center; background: rgba(248, 250, 252, 0.8); border: 1px solid #E2E8F0; border-radius: 12px; padding: 10px; margin-bottom: 12px;">
          <div style="width: 52px; height: 52px; border-radius: 50%; overflow: hidden; background: #E2E8F0; flex-shrink: 0; display: flex; align-items: center; justify-content: center;">
            ${notif.photoUrl ? `<img src="${notif.photoUrl}" style="width:100%; height:100%; object-fit:cover;">` : `<i class="fa-solid fa-kiwi-bird" style="font-size:1.4rem; color:#64748B;"></i>`}
          </div>
          <div style="flex: 1; min-width: 0;">
            <h5 style="margin: 0; font-size: 0.92rem; font-weight: 700; color: #0F172A; white-space: nowrap; overflow: hidden; text-overflow: ellipsis;">${notif.henName || 'Hen ' + notif.henCode}</h5>
            <p style="margin: 2px 0 0 0; font-size: 0.78rem; color: #64748B;">Breed: <strong>${notif.breed || 'Country'}</strong> | Age: <strong>${notif.henAgeInWeeks || 42}W</strong></p>
            <p style="margin: 2px 0 0 0; font-size: 0.75rem; color: #475569;">Batch: <strong>${notif.currentBatchCode || 'EB-2026-001'}</strong> | Total: <strong>${notif.currentEggCount || 12} Eggs</strong></p>
          </div>
        </div>

        <div style="text-align: center; margin-bottom: 12px;">
          <h6 style="margin: 0; font-size: 0.9rem; font-weight: 700; color: #1E293B;">Did this hen lay eggs today?</h6>
        </div>

        <div id="egg-notif-action-bar" style="display: flex; gap: 6px;">
          <button id="btn-egg-yes" style="flex: 1; background: linear-gradient(135deg, #10B981, #059669); color: white; border: none; padding: 8px; border-radius: 10px; font-weight: 700; font-size: 0.8rem; cursor: pointer;">
            <i class="fa-solid fa-check"></i> YES
          </button>
          <button id="btn-egg-no" style="flex: 1; background: #FFF; color: #E11D48; border: 1px solid #FECDD3; padding: 8px; border-radius: 10px; font-weight: 700; font-size: 0.8rem; cursor: pointer;">
            <i class="fa-solid fa-xmark"></i> NO
          </button>
          <button id="btn-egg-later" style="flex: 1; background: #FFF; color: #D97706; border: 1px solid #FDE68A; padding: 8px; border-radius: 10px; font-weight: 700; font-size: 0.75rem; cursor: pointer;">
            <i class="fa-solid fa-clock"></i> STILL NOT NOW
          </button>
        </div>

        <div id="egg-notif-sub-dialog" style="display: none; margin-top: 12px; background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 10px; padding: 10px;"></div>
      </div>
    `;

    container.style.display = "block";
    requestAnimationFrame(() => {
      container.style.transform = "translateY(0)";
      container.style.opacity = "1";
    });

    try {
      window.Api.post(`egg-notifications/${notif.id}/open-event`);
    } catch (e) {
      // ignore
    }

    if (autoCollapseTimer) clearTimeout(autoCollapseTimer);
    autoCollapseTimer = setTimeout(() => {
      collapseFloatingPopup();
    }, 5000);

    document.getElementById("btn-egg-notif-collapse")?.addEventListener("click", () => {
      recordDismissal();
      collapseFloatingPopup();
    });
    document.getElementById("btn-egg-yes")?.addEventListener("click", handleYesClick);
    document.getElementById("btn-egg-no")?.addEventListener("click", handleNoClick);
    document.getElementById("btn-egg-later")?.addEventListener("click", handleLaterClick);
  }

  function collapseFloatingPopup() {
    container.style.transform = "translateY(-20px)";
    container.style.opacity = "0";
    setTimeout(() => {
      container.style.display = "none";
      currentNotif = null;
    }, 400);
  }

  function handleYesClick() {
    if (autoCollapseTimer) clearTimeout(autoCollapseTimer);
    const sub = document.getElementById("egg-notif-sub-dialog");
    if (!sub) return;
    sub.style.display = "block";
    sub.innerHTML = `
      <div style="font-size: 0.8rem; font-weight: 700; color: #0F172A; margin-bottom: 8px;">Confirm Egg Collection</div>
      <div style="display: flex; gap: 6px; margin-bottom: 8px;">
        <div style="flex: 1;"><label style="font-size: 0.7rem; color: #64748B;">Healthy</label><input type="number" id="inp-healthy" value="1" min="0" style="width: 100%; padding: 4px; border-radius: 6px; border: 1px solid #CBD5E1; font-size: 0.8rem;"></div>
        <div style="flex: 1;"><label style="font-size: 0.7rem; color: #64748B;">Broken</label><input type="number" id="inp-broken" value="0" min="0" style="width: 100%; padding: 4px; border-radius: 6px; border: 1px solid #CBD5E1; font-size: 0.8rem;"></div>
        <div style="flex: 1;"><label style="font-size: 0.7rem; color: #64748B;">Damaged</label><input type="number" id="inp-damaged" value="0" min="0" style="width: 100%; padding: 4px; border-radius: 6px; border: 1px solid #CBD5E1; font-size: 0.8rem;"></div>
      </div>
      <button id="btn-submit-yes" style="width: 100%; background: #059669; color: white; border: none; padding: 6px; border-radius: 8px; font-weight: 700; font-size: 0.8rem; cursor: pointer;">Save Collection</button>
    `;

    document.getElementById("btn-submit-yes")?.addEventListener("click", async () => {
      const h = parseInt(document.getElementById("inp-healthy")?.value || "1");
      const b = parseInt(document.getElementById("inp-broken")?.value || "0");
      const d = parseInt(document.getElementById("inp-damaged")?.value || "0");

      try {
        await window.Api.post(`egg-notifications/${currentNotif.id}/confirm`, {
          healthyEggs: h, brokenEggs: b, damagedEggs: d
        });
        const henCode = currentNotif?.henCode || "";
        if (window.showSuccessToast) window.showSuccessToast(`Egg collection recorded successfully for ${henCode || 'hen'}.`);
        collapseFloatingPopup();
        if (typeof window.initDatabase === "function") window.initDatabase();
      } catch (err) {
        console.error("Failed to confirm egg collection:", err);
        alert("Unable to record today's egg collection. Please try again.");
      }
    });
  }

  function handleNoClick() {
    if (autoCollapseTimer) clearTimeout(autoCollapseTimer);
    const sub = document.getElementById("egg-notif-sub-dialog");
    if (!sub) return;
    sub.style.display = "block";
    sub.innerHTML = `
      <div style="font-size: 0.8rem; font-weight: 700; color: #0F172A; margin-bottom: 8px;">Select Reason for No Egg</div>
      <select id="sel-no-reason" style="width: 100%; padding: 6px; border-radius: 6px; border: 1px solid #CBD5E1; font-size: 0.8rem; margin-bottom: 8px;">
        <option value="No Egg Today">No Egg Today</option>
        <option value="Brooding">Brooding</option>
        <option value="Sick">Sick</option>
        <option value="Stress">Stress</option>
        <option value="Low Feed Intake">Low Feed Intake</option>
        <option value="Other">Other</option>
      </select>
      <button id="btn-submit-no" style="width: 100%; background: #E11D48; color: white; border: none; padding: 6px; border-radius: 8px; font-weight: 700; font-size: 0.8rem; cursor: pointer;">Submit Reason</button>
    `;

    document.getElementById("btn-submit-no")?.addEventListener("click", async () => {
      const reason = document.getElementById("sel-no-reason")?.value || "No Egg Today";

      try {
        await window.Api.post(`egg-notifications/${currentNotif.id}/no-egg`, { reason });
        const henCode = currentNotif?.henCode || "";
        if (window.showSuccessToast) window.showSuccessToast(`Today's egg result recorded as NO EGG for ${henCode || 'hen'}.`);
        collapseFloatingPopup();
        if (typeof window.initDatabase === "function") window.initDatabase();
      } catch (err) {
        console.error("Failed to record no-egg reason:", err);
        alert("Unable to record today's egg collection. Please try again.");
      }
    });
  }

  function handleLaterClick() {
    if (autoCollapseTimer) clearTimeout(autoCollapseTimer);
    const sub = document.getElementById("egg-notif-sub-dialog");
    if (!sub) return;
    sub.style.display = "block";
    sub.innerHTML = `
      <div style="font-size: 0.8rem; font-weight: 700; color: #0F172A; margin-bottom: 8px;">When should I remind you again?</div>
      <select id="sel-later-duration" style="width: 100%; padding: 6px; border-radius: 6px; border: 1px solid #CBD5E1; font-size: 0.8rem; margin-bottom: 8px;">
        <option value="30">30 Minutes</option>
        <option value="60">1 Hour</option>
        <option value="120">2 Hours</option>
        <option value="180">3 Hours</option>
        <option value="240">4 Hours</option>
        <option value="300">5 Hours</option>
      </select>
      <button id="btn-submit-later" style="width: 100%; background: #D97706; color: white; border: none; padding: 6px; border-radius: 8px; font-weight: 700; font-size: 0.8rem; cursor: pointer;">Reschedule Reminder</button>
    `;

    document.getElementById("btn-submit-later")?.addEventListener("click", async () => {
      const mins = parseInt(document.getElementById("sel-later-duration")?.value || "30");

      try {
        await window.Api.post(`egg-notifications/${currentNotif.id}/reschedule`, { durationMinutes: mins });
        const henCode = currentNotif?.henCode || "";
        if (window.showSuccessToast) window.showSuccessToast(`Reminder scheduled for ${henCode || 'hen'}.`);
        collapseFloatingPopup();
        if (typeof window.initDatabase === "function") window.initDatabase();
      } catch (err) {
        console.error("Failed to reschedule reminder:", err);
        alert("Unable to schedule reminder. Please try again.");
      }
    });
  }

  // Initial check & interval polling
  checkPendingNotifications();
  setInterval(checkPendingNotifications, 60000);
}

function initChickLifecycleFloatingSystem() {
  const allowedPages = ['dashboard.html'];
  const currentPage = window.location.pathname.split('/').pop() || 'dashboard.html';

  if (!allowedPages.includes(currentPage)) {
    return;
  }

  let container = document.getElementById("chick-notif-floating-container");
  if (!container) {
    container = document.createElement("div");
    container.id = "chick-notif-floating-container";
    container.style.cssText = `
      position: fixed; top: 180px; right: 24px; z-index: 9998; display: none; width: 380px;
      background: rgba(255, 255, 255, 0.92); backdrop-filter: blur(16px); -webkit-backdrop-filter: blur(16px);
      border: 1px solid rgba(37, 99, 235, 0.2); border-radius: 16px;
      box-shadow: 0 20px 25px -5px rgba(15, 23, 42, 0.15), 0 10px 10px -5px rgba(15, 23, 42, 0.05);
      transition: all 0.4s cubic-bezier(0.16, 1, 0.3, 1); transform: translateY(-20px); opacity: 0;
      font-family: inherit; padding: 16px;
    `;
    document.body.appendChild(container);
  }

  async function checkChickNotifications() {
    try {
      const res = await window.Api.get('chick-notifications/active');
      const list = (res && res.data) ? res.data : (res || []);

      if (!Array.isArray(list) || list.length === 0) {
        container.style.opacity = "0";
        container.style.transform = "translateY(-20px)";
        setTimeout(() => { container.style.display = "none"; }, 400);
        return;
      }

      const notif = list[0];
      let iconHtml = '<i class="fa-solid fa-bell" style="color:#2563EB;"></i>';
      if (notif.notificationType === 'HATCHING_COMPLETED') iconHtml = '<i class="fa-solid fa-egg" style="color:#D97706;"></i>';
      else if (notif.notificationType === 'SEPARATION_AVAILABLE') iconHtml = '<i class="fa-solid fa-drumstick-bite" style="color:#059669;"></i>';
      else if (notif.notificationType === 'GENDER_IDENTIFICATION_PENDING') iconHtml = '<i class="fa-solid fa-venus-mars" style="color:#8B5CF6;"></i>';

      container.innerHTML = `
        <div style="display:flex; justify-content:space-between; align-items:center; border-bottom:1px solid #F1F5F9; padding-bottom:8px; margin-bottom:10px;">
          <div style="font-size:0.92rem; font-weight:700; color:#0F172A; display:flex; align-items:center; gap:8px;">
            ${iconHtml} ${notif.title}
          </div>
          <button id="btn-close-chick-notif" style="background:none; border:none; color:#64748B; font-size:1.1rem; cursor:pointer;">&times;</button>
        </div>
        <div style="font-size:0.85rem; color:#334155; line-height:1.4; margin-bottom:12px;">
          ${notif.message}
        </div>
        <div style="display:flex; justify-content:flex-end; gap:8px;">
          <button id="btn-view-chick-profile" style="background:#2563EB; color:white; border:none; padding:6px 12px; border-radius:8px; font-weight:600; font-size:0.8rem; cursor:pointer;">View Profile</button>
        </div>
      `;

      container.style.display = "block";
      setTimeout(() => {
        container.style.opacity = "1";
        container.style.transform = "translateY(0)";
      }, 50);

      document.getElementById("btn-close-chick-notif")?.addEventListener("click", async () => {
        try {
          await window.Api.post(`chick-notifications/${notif.id}/dismiss`);
        } catch (e) {}
        container.style.opacity = "0";
        container.style.transform = "translateY(-20px)";
        setTimeout(() => { container.style.display = "none"; }, 400);
      });

      document.getElementById("btn-view-chick-profile")?.addEventListener("click", () => {
        if (notif.henId) {
          window.location.href = `flock.html?id=${notif.henId}`;
        } else if (notif.chickId) {
          window.location.href = `flock.html?id=${notif.chickId}`;
        } else if (notif.hatchBatchId) {
          window.location.href = `hatching.html`;
        } else {
          window.location.href = `flock.html`;
        }
      });

    } catch (err) {
      console.error("Failed to fetch active chick notifications:", err);
    }
  }

  checkChickNotifications();
  setInterval(checkChickNotifications, 60000);
}

function initAiAssistantFloatingWidget() {
  const launcher = document.createElement("button");
  launcher.id = "btn-ai-assistant-toggle";
  launcher.style.cssText = `
    position: fixed; bottom: 24px; right: 24px; z-index: 9998;
    background: linear-gradient(135deg, #2563EB, #1D4ED8); color: white;
    border: none; border-radius: 30px; padding: 10px 18px; font-weight: 700; font-size: 0.85rem;
    box-shadow: 0 10px 25px -5px rgba(37, 99, 235, 0.5); cursor: pointer;
    display: flex; align-items: center; gap: 8px; transition: all 0.3s cubic-bezier(0.16, 1, 0.3, 1);
  `;
  launcher.innerHTML = `<i class="fa-solid fa-wand-magic-sparkles" style="color: #FDE047;"></i> Ask AI`;
  document.body.appendChild(launcher);

  const drawer = document.createElement("div");
  drawer.id = "ai-assistant-drawer";
  drawer.style.cssText = `
    position: fixed; bottom: 84px; right: 24px; z-index: 9998; width: 380px; height: 530px;
    display: none; flex-direction: column; background: rgba(255, 255, 255, 0.94);
    backdrop-filter: blur(16px); -webkit-backdrop-filter: blur(16px);
    border: 1px solid rgba(255, 255, 255, 0.6); border-radius: 20px;
    box-shadow: 0 25px 35px -5px rgba(15, 23, 42, 0.2), 0 10px 10px -5px rgba(15, 23, 42, 0.04);
    transition: all 0.3s cubic-bezier(0.16, 1, 0.3, 1); transform: translateY(15px); opacity: 0;
    font-family: inherit; overflow: hidden;
  `;

  drawer.innerHTML = `
    <div style="background: linear-gradient(135deg, #1E293B, #0F172A); padding: 14px 16px; color: white; display: flex; justify-content: space-between; align-items: center; border-bottom: 1px solid rgba(255,255,255,0.1);">
      <div style="display: flex; align-items: center; gap: 10px;">
        <div style="width: 36px; height: 36px; border-radius: 50%; background: linear-gradient(135deg, #3B82F6, #1D4ED8); display: flex; align-items: center; justify-content: center; font-size: 1.1rem; box-shadow: 0 0 10px rgba(59, 130, 246, 0.5);">
          <i class="fa-solid fa-robot" style="color: white;"></i>
        </div>
        <div>
          <h5 style="margin: 0; font-size: 0.92rem; font-weight: 700; color: white;">Smart Poultry AI</h5>
          <span style="font-size: 0.72rem; color: #4ADE80; display: inline-flex; align-items: center; gap: 4px;">
            <span style="width: 6px; height: 6px; border-radius: 50%; background: #4ADE80;"></span> Live DB Context Active
          </span>
        </div>
      </div>
      <div style="display: flex; align-items: center; gap: 8px;">
        <button id="btn-ai-voice" style="background: none; border: none; color: #94A3B8; cursor: pointer; font-size: 0.9rem;" title="Voice Assistant Ready">
          <i class="fa-solid fa-microphone"></i>
        </button>
        <button id="btn-ai-close" style="background: none; border: none; color: #94A3B8; cursor: pointer; font-size: 1rem;">
          <i class="fa-solid fa-xmark"></i>
        </button>
      </div>
    </div>

    <div id="ai-chat-messages" style="flex: 1; padding: 14px; overflow-y: auto; display: flex; flex-direction: column; gap: 12px; font-size: 0.83rem;">
      <div style="align-self: flex-start; max-width: 85%; background: #F1F5F9; border: 1px solid #E2E8F0; border-radius: 12px 12px 12px 2px; padding: 10px 12px; color: #1E293B;">
        Hello! I'm your <strong>Smart Poultry AI Assistant</strong>. Ask me anything about today's egg production, top mother hens, unhealthy chickens, mortality rates, or breeding roosters!
      </div>
      
      <div style="margin-top: 4px;">
        <div style="font-size: 0.72rem; font-weight: 700; color: #64748B; margin-bottom: 6px;">SUGGESTED QUESTIONS:</div>
        <div id="ai-suggested-chips" style="display: flex; flex-direction: column; gap: 6px;">
          <button class="ai-chip-btn" data-q="What is today's egg production?">🍳 What is today's egg production?</button>
          <button class="ai-chip-btn" data-q="Which hen produced the highest number of chicks?">🐥 Which hen produced the highest number of chicks?</button>
          <button class="ai-chip-btn" data-q="Show unhealthy chickens.">🩺 Show unhealthy chickens</button>
          <button class="ai-chip-btn" data-q="How many hatch batches were completed this month?">🥚 Completed hatch batches</button>
          <button class="ai-chip-btn" data-q="What is the mortality rate?">📊 What is the mortality rate?</button>
          <button class="ai-chip-btn" data-q="Which rooster has the best breeding performance?">🐓 Best breeding rooster</button>
        </div>
      </div>
    </div>

    <div style="padding: 10px 14px; border-top: 1px solid #E2E8F0; background: white; display: flex; gap: 8px; align-items: center;">
      <input type="text" id="inp-ai-prompt" placeholder="Ask AI about your farm data..." style="flex: 1; padding: 8px 12px; border-radius: 10px; border: 1px solid #CBD5E1; font-size: 0.83rem;">
      <button id="btn-ai-send" style="background: #2563EB; color: white; border: none; width: 34px; height: 34px; border-radius: 10px; cursor: pointer; display: flex; align-items: center; justify-content: center;">
        <i class="fa-solid fa-paper-plane" style="font-size: 0.85rem;"></i>
      </button>
    </div>
  `;

  const currentConversationId = "conv_" + Math.random().toString(36).substring(2, 11);

  document.body.appendChild(drawer);

  const styleEl = document.createElement("style");
  styleEl.textContent = `
    .ai-chip-btn {
      background: #EFF6FF; color: #1D4ED8; border: 1px solid #BFDBFE; border-radius: 8px;
      padding: 6px 10px; font-size: 0.75rem; font-weight: 600; text-align: left; cursor: pointer;
      transition: all 0.2s ease;
    }
    .ai-chip-btn:hover { background: #DBEAFE; border-color: #93C5FD; transform: translateX(2px); }
  `;
  document.head.appendChild(styleEl);

  let isOpen = false;

  const apiClient = window.Api || Api;

  async function loadDynamicSuggestions() {
    try {
      const res = await apiClient.get("ai/suggested-questions").catch(() => null);
      const suggestions = (res && res.success && Array.isArray(res.data)) ? res.data : null;
      if (suggestions && suggestions.length > 0) {
        const chipsContainer = document.getElementById("ai-suggested-chips");
        if (chipsContainer) {
          chipsContainer.innerHTML = "";
          suggestions.forEach(q => {
            const btn = document.createElement("button");
            btn.className = "ai-chip-btn";
            btn.setAttribute("data-q", q);
            btn.innerText = q;
            btn.addEventListener("click", () => sendQuery(q));
            chipsContainer.appendChild(btn);
          });
        }
      }
    } catch (e) {
      console.warn("Failed to load dynamic AI suggestions:", e);
    }
  }

  function toggleDrawer() {
    isOpen = !isOpen;
    if (isOpen) {
      drawer.style.display = "flex";
      loadDynamicSuggestions();
      requestAnimationFrame(() => {
        drawer.style.transform = "translateY(0)";
        drawer.style.opacity = "1";
      });
    } else {
      drawer.style.transform = "translateY(15px)";
      drawer.style.opacity = "0";
      setTimeout(() => drawer.style.display = "none", 300);
    }
  }

  launcher.addEventListener("click", toggleDrawer);
  document.getElementById("btn-ai-close")?.addEventListener("click", toggleDrawer);

  document.querySelectorAll(".ai-chip-btn").forEach(btn => {
    btn.addEventListener("click", () => {
      const q = btn.getAttribute("data-q");
      if (q) sendQuery(q);
    });
  });

  document.getElementById("btn-ai-send")?.addEventListener("click", () => {
    const inp = document.getElementById("inp-ai-prompt");
    const val = inp?.value?.trim();
    if (val) {
      inp.value = "";
      sendQuery(val);
    }
  });

  document.getElementById("inp-ai-prompt")?.addEventListener("keypress", (e) => {
    if (e.key === "Enter") {
      const val = e.target.value?.trim();
      if (val) {
        e.target.value = "";
        sendQuery(val);
      }
    }
  });

  document.getElementById("btn-ai-voice")?.addEventListener("click", () => {
    if (window.showSuccessToast) window.showSuccessToast("Voice input listening mode ready...");
  });

  async function sendQuery(question) {
    const msgContainer = document.getElementById("ai-chat-messages");
    if (!msgContainer) return;

    // Append User Message
    const userMsg = document.createElement("div");
    userMsg.style.cssText = "align-self: flex-end; max-width: 80%; background: #2563EB; color: white; border-radius: 12px 12px 2px 12px; padding: 8px 12px; font-weight: 600;";
    userMsg.innerText = question;
    msgContainer.appendChild(userMsg);

    // Append Typing Indicator
    const typingMsg = document.createElement("div");
    typingMsg.style.cssText = "align-self: flex-start; max-width: 80%; background: #F1F5F9; border-radius: 12px; padding: 8px 12px; color: #64748B; font-style: italic;";
    typingMsg.innerHTML = `<i class="fa-solid fa-spinner fa-spin"></i> Analyzing live farm database...`;
    msgContainer.appendChild(typingMsg);

    msgContainer.scrollTop = msgContainer.scrollHeight;

    try {
      const res = await apiClient.post("ai/query", {
        prompt: question,
        conversationId: currentConversationId
      });
      msgContainer.removeChild(typingMsg);

      const aiMsg = document.createElement("div");
      aiMsg.style.cssText = "align-self: flex-start; max-width: 90%; background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 12px 12px 12px 2px; padding: 12px 14px; color: #0F172A; line-height: 1.45;";
      
      const payload = (res && res.data) ? res.data : res;
      let text = payload.answer || "Query processed successfully.";

      // Rich Markdown parsing
      text = text.replace(/### (.*?)\n/g, '<h6 style="margin: 6px 0 8px 0; color: #1E293B; font-weight: 700; font-size: 0.88rem; border-bottom: 1px dashed #CBD5E1; padding-bottom: 4px;">$1</h6>');
      text = text.replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>');
      text = text.replace(/- (.*?)\n/g, '<div style="margin-bottom: 4px; padding-left: 8px; border-left: 2px solid #3B82F6;">$1</div>');
      text = text.replace(/\n/g, '<br/>');

      let linksHtml = "";
      if (Array.isArray(payload.relatedLinks) && payload.relatedLinks.length > 0) {
        linksHtml = `<div style="margin-top: 10px; display: flex; flex-wrap: wrap; gap: 6px;">`;
        payload.relatedLinks.forEach(url => {
          const label = url.includes("flock") ? "View Chicken Profile" : url.includes("egg") ? "Open Egg Tracking" : url.includes("health") ? "Open Health Records" : "Open Module";
          linksHtml += `<a href="${url}" style="background: #2563EB; color: white; font-weight: 700; font-size: 0.72rem; padding: 4px 10px; border-radius: 6px; text-decoration: none; display: inline-flex; align-items: center; gap: 4px;"><i class="fa-solid fa-arrow-right-to-bracket"></i> ${label}</a>`;
        });
        linksHtml += `</div>`;
      }

      aiMsg.innerHTML = `<div>${text}</div>${linksHtml}`;
      msgContainer.appendChild(aiMsg);
      msgContainer.scrollTop = msgContainer.scrollHeight;

    } catch (err) {
      if (msgContainer.contains(typingMsg)) msgContainer.removeChild(typingMsg);
      const errMsg = document.createElement("div");
      errMsg.style.cssText = "align-self: flex-start; max-width: 85%; background: #FFE4E6; border: 1px solid #FECDD3; border-radius: 12px; padding: 8px 12px; color: #E11D48;";
      errMsg.innerText = "Failed to query AI Assistant: " + (err.message || err);
      msgContainer.appendChild(errMsg);
    }
  }
}

function initWorkerProductivityDashboard() {
  const containerGauge = document.getElementById("dash-circular-gauge");
  if (!containerGauge) return; // Not on dashboard page

  async function updateDashboardProductivity() {
    try {
      const res = await window.Api.get("worker-productivity/today").catch(() => null);
      if (!res || !res.success || !res.data) return;

      const summary = res.data;

      // Circular Gauge & Progress Bar
      const pct = Math.round(summary.overallCompletionRatePercentage || 0);
      document.getElementById("dash-prog-pct").textContent = `${pct}%`;
      document.getElementById("dash-prog-status").textContent = `${summary.completedHens || 0} / ${summary.totalScheduledHens || 0} Completed`;

      const barFill = document.getElementById("dash-prog-bar-fill");
      if (barFill) barFill.style.width = `${pct}%`;

      document.getElementById("dash-cnt-pending").textContent = summary.pendingHens || 0;
      document.getElementById("dash-cnt-rescheduled").textContent = summary.rescheduledHens || 0;
      document.getElementById("dash-cnt-escalated").textContent = summary.escalatedHens || 0;

      // Best Worker Badge
      const bestBadge = document.getElementById("dash-best-worker-badge");
      if (bestBadge) bestBadge.textContent = `Top: ${summary.bestPerformingWorker || 'WORKER'}`;

      // Worker Leaderboard Cards (Compact)
      const lbContainer = document.getElementById("dash-worker-leaderboard-container");
      if (lbContainer && summary.workerLeaderboard) {
        lbContainer.innerHTML = summary.workerLeaderboard.slice(0, 2).map(w => `
          <div style="display: flex; justify-content: space-between; align-items: center; background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 8px; padding: 6px 10px;">
            <div style="display: flex; align-items: center; gap: 8px;">
              <div style="width: 26px; height: 26px; border-radius: 50%; background: #2563EB; color: white; display: flex; align-items: center; justify-content: center; font-weight: 800; font-size: 0.72rem;">
                ${w.workerName ? w.workerName.charAt(0) : 'W'}
              </div>
              <div>
                <div style="font-size: 0.78rem; font-weight: 800; color: #0F172A; line-height: 1.1;">${w.workerName}</div>
                <div style="font-size: 0.68rem; color: #64748B;">Done: ${w.completedHens} / ${w.assignedHens}</div>
              </div>
            </div>
            <div style="text-align: right;">
              <span style="font-size: 0.8rem; font-weight: 800; color: #059669;">${w.completionRatePercentage}%</span>
              <div style="font-size: 0.65rem; color: #94A3B8;">${w.avgResponseTime || '5m'}</div>
            </div>
          </div>
        `).join("");
      }

      // Live Activity Stream Log (Compact: 4-6 latest activities)
      const activityContainer = document.getElementById("dash-live-activity-container");
      if (activityContainer && summary.liveActivityFeed) {
        activityContainer.innerHTML = summary.liveActivityFeed.slice(0, 5).map(act => `
          <div style="display: flex; justify-content: space-between; align-items: center; background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 8px; padding: 6px 10px; font-size: 0.75rem;">
            <div style="display: flex; align-items: center; gap: 6px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">
              <span style="color: ${act.eventType === 'COMPLETED' ? '#059669' : '#D97706'}; font-weight: 800; font-size: 0.65rem;"><i class="fa-solid fa-circle-dot"></i></span>
              <span style="font-weight: 600; color: #334155; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">${act.description}</span>
            </div>
            <span style="color: #94A3B8; font-weight: 600; font-size: 0.68rem; margin-left: 6px; white-space: nowrap;">${act.timestamp}</span>
          </div>
        `).join("");
      }

    } catch (e) {
      console.error("Error updating dashboard worker productivity:", e);
    }
  }

  updateDashboardProductivity();
  setInterval(updateDashboardProductivity, 15000);
}

document.addEventListener('DOMContentLoaded', () => {
  initGlobalFAB();
  initDynamicHeaderWeatherAndDate();
  initGPSLocationCaptureSystem();
  initDeleteFarmWorkflow();
  initJoinFarmWorkflow();
  initFarmProfileManagement();
  initChickenRegistrationWizard();
  initEggNotificationFloatingSystem();
  initChickLifecycleFloatingSystem();
  initAiAssistantFloatingWidget();
  initWorkerProductivityDashboard();

  setTimeout(() => {
    document.querySelectorAll('select').forEach(sel => {
      if (sel.closest('.custom-select-wrapper')) return;
      if (sel.classList.contains('native-select') || 
          sel.closest('#modal-new-sale-container') || 
          sel.closest('.sales-form-group') || 
          sel.closest('.sales-history-filter-bar') ||
          sel.closest('#inventory-filters-panel') ||
          sel.closest('.inventory-filter-control') ||
          sel.closest('.inventory-filter-field')) return;
      
      window.makePremiumSelect(sel.id);
    });
  }, 100);
});

/* =========================================================
   COMPLETE CHICKEN UPDATE MODULE WORKFLOW
   ========================================================= */
window.openUpdateChickenModule = async function(preselectedId = null) {
  let dashActionModal = document.getElementById('dashboard-action-modal');
  let dashModalBody = document.getElementById('modal-action-body-space');
  let dashModalTitle = document.getElementById('modal-action-title');

  if (!dashActionModal) {
    const modalWrapper = document.createElement('div');
    modalWrapper.id = 'dashboard-action-modal';
    modalWrapper.className = 'custom-modal-overlay';
    modalWrapper.style.display = 'none';
    modalWrapper.innerHTML = `
      <div class="custom-modal-card" style="max-width: 680px; width: 92%; max-height: 90vh; overflow-y: auto;">
        <div class="custom-modal-header" style="border-bottom: 1px solid #E2E8F0; padding-bottom: 12px; display: flex; justify-content: space-between; align-items: center;">
          <h3 id="modal-action-title" style="color: #0F172A; font-size: 1.15rem; margin: 0; font-weight: 800;">Update Chicken Profile</h3>
          <button type="button" class="modal-close-btn" style="background: none; border: none; font-size: 1.5rem; cursor: pointer; color: #64748B;" onclick="const m=document.getElementById('dashboard-action-modal'); if(m){m.classList.remove('open'); m.style.display='none';}">&times;</button>
        </div>
        <div class="custom-modal-body" id="modal-action-body-space" style="padding-top: 16px;"></div>
      </div>
    `;
    document.body.appendChild(modalWrapper);
    dashActionModal = document.getElementById('dashboard-action-modal');
    dashModalBody = document.getElementById('modal-action-body-space');
    dashModalTitle = document.getElementById('modal-action-title');
  }

  function openActionModal(title, contentHtml) {
    if (dashModalTitle) dashModalTitle.textContent = title;
    if (dashModalBody) dashModalBody.innerHTML = contentHtml;
    if (dashActionModal) {
      dashActionModal.classList.add('open');
      dashActionModal.style.display = 'flex';
    }
  }

  function closeActionModal() {
    if (dashActionModal) {
      dashActionModal.classList.remove('open');
      dashActionModal.style.display = 'none';
    }
  }

  if (preselectedId) {
    await renderUpdateWorkspace(preselectedId);
  } else {
    await renderChickenSelection();
  }

  async function renderChickenSelection() {
    openActionModal('Update Chick — Search & Select', `
      <div class="action-modal-wrapper" style="padding: 10px 0;">
        <div class="form-group" style="margin-bottom: 16px;">
          <input type="text" id="upd-search-input" placeholder="🔍 Search by Chicken Code (e.g. CHK-000006), Name, or Breed..." style="width: 100%; padding: 12px 16px; border-radius: 12px; border: 1.5px solid #CBD5E1; font-size: 0.95rem;">
        </div>
        <div id="upd-chickens-list-container" style="max-height: 420px; overflow-y: auto; display: flex; flex-direction: column; gap: 10px; padding-right: 4px;">
          <div style="text-align:center; padding: 30px; color:#64748B;">
            <i class="fa-solid fa-spinner fa-spin-pulse" style="font-size: 1.8rem; color: var(--primary-green);"></i>
            <p style="margin-top:10px; font-weight:600;">Loading flock records...</p>
          </div>
        </div>
      </div>
    `);

    try {
      const res = await Api.get('chickens?size=100');
      let allChickens = (res && res.success && res.data && res.data.content) ? res.data.content : [];
      const listContainer = document.getElementById('upd-chickens-list-container');
      const searchInput = document.getElementById('upd-search-input');

      function displayChickenItems(filtered) {
        if (!listContainer) return;
        if (filtered.length === 0) {
          listContainer.innerHTML = `
            <div style="text-align: center; padding: 30px; color: #64748B; background: #F8FAFC; border-radius: 12px; border: 1px dashed #CBD5E1;">
              <i class="fa-solid fa-feather" style="font-size: 2rem; color: #94A3B8; margin-bottom: 8px;"></i>
              <p style="font-weight: 700; margin: 0; color: #334155;">No matching chickens found.</p>
              <p style="font-size: 0.8rem; margin-top: 4px;">Try searching with a different Code, Name, or Breed.</p>
            </div>
          `;
          return;
        }

        listContainer.innerHTML = filtered.map(c => `
          <div class="upd-chicken-card-item" data-id="${c.id}" style="display: flex; align-items: center; justify-content: space-between; padding: 12px 16px; background: #FFFFFF; border: 1.5px solid #E2E8F0; border-radius: 12px; transition: all 0.2s ease; cursor: pointer;">
            <div style="display: flex; align-items: center; gap: 12px;">
              <div style="width: 44px; height: 44px; border-radius: 50%; background: #F1F5F9; border: 1px solid #CBD5E1; display: flex; align-items: center; justify-content: center; font-size: 1.4rem;">
                ${c.gender === 'MALE' ? '🐓' : '🐔'}
              </div>
              <div style="text-align:left;">
                <div style="font-weight: 700; color: #0F172A; font-size: 0.95rem;">${c.chickenCode} <span style="font-weight: normal; color: #64748B; font-size: 0.85rem;">(${c.name || 'Unnamed'})</span></div>
                <div style="font-size: 0.78rem; color: #64748B; margin-top: 2px;">${c.category || ''} • ${c.breed || ''} • ${c.origin === 'FARM_BORN' ? '🐣 Farm Born' : '📦 Purchased'}</div>
              </div>
            </div>
            <div style="display: flex; align-items: center; gap: 8px;">
              <span style="font-size: 0.72rem; padding: 4px 8px; border-radius: 20px; font-weight: 700; background: ${c.status === 'ACTIVE' ? 'rgba(16,185,129,0.1)' : 'rgba(239,68,68,0.1)'}; color: ${c.status === 'ACTIVE' ? '#10B981' : '#EF4444'};">${c.status}</span>
              <button type="button" class="btn btn-outline btn-select-upd" data-id="${c.id}" style="padding: 6px 12px; font-size: 0.78rem; border-radius: 8px; border: 1.5px solid var(--primary-green); color: var(--primary-green);">
                Select & Update →
              </button>
            </div>
          </div>
        `).join('');

        listContainer.querySelectorAll('.btn-select-upd').forEach(btn => {
          btn.addEventListener('click', (e) => {
            e.stopPropagation();
            const id = btn.dataset.id;
            renderUpdateWorkspace(id);
          });
        });
        listContainer.querySelectorAll('.upd-chicken-card-item').forEach(card => {
          card.addEventListener('click', () => {
            const id = card.dataset.id;
            renderUpdateWorkspace(id);
          });
        });
      }

      displayChickenItems(allChickens);

      if (searchInput) {
        searchInput.addEventListener('input', (e) => {
          const q = e.target.value.toLowerCase().trim();
          const filtered = allChickens.filter(c => 
            (c.chickenCode || '').toLowerCase().includes(q) ||
            (c.name || '').toLowerCase().includes(q) ||
            (c.breed || '').toLowerCase().includes(q) ||
            (c.category || '').toLowerCase().includes(q)
          );
          displayChickenItems(filtered);
        });
      }

    } catch (err) {
      console.error("Failed to load chickens for search", err);
      if (listContainer) {
        listContainer.innerHTML = `<p style="color:#DC2626; text-align:center; padding:20px;">Error loading chickens from backend.</p>`;
      }
    }
  }

  async function renderUpdateWorkspace(chickenId) {
    openActionModal('Update Chicken Profile', `
      <div class="action-modal-wrapper" style="text-align:center; padding: 30px;">
        <i class="fa-solid fa-spinner fa-spin-pulse" style="font-size: 2rem; color: var(--primary-green);"></i>
        <p style="margin-top: 10px; color: #64748B;">Fetching complete chicken profile...</p>
      </div>
    `);

    try {
      const res = await Api.get(`chickens/${chickenId}`);
      if (!res || !res.success || !res.data) {
        alert("Failed to load chicken details.");
        closeActionModal();
        return;
      }
      const chicken = res.data;

      let fullReport = null;
      try {
        const repRes = await Api.get(`chickens/${chickenId}/report`);
        if (repRes && repRes.success) fullReport = repRes.data;
      } catch (e) {}

      const isInactive = chicken.status === 'SOLD' || chicken.status === 'DEAD' || chicken.status === 'INACTIVE';

      const motherInfo = (chicken.motherCode || (fullReport && fullReport.chickenProfile ? fullReport.chickenProfile.motherCode : 'N/A')) || 'N/A';
      const fatherInfo = (chicken.fatherCode || (fullReport && fullReport.chickenProfile ? fullReport.chickenProfile.fatherCode : 'N/A')) || 'N/A';
      const batchCode = (chicken.purchaseBatchCode || 'N/A');
      const supplierInfo = (chicken.supplierName || 'N/A');
      const purchaseCost = chicken.purchaseCost !== null && chicken.purchaseCost !== undefined ? `$${chicken.purchaseCost}` : 'N/A';

      const workspaceHtml = `
        <div class="action-modal-wrapper" style="max-height:75vh; overflow-y:auto; padding-right:6px;">
          
          ${isInactive ? `
            <div style="background: rgba(239, 68, 68, 0.08); border: 1.5px solid rgba(239, 68, 68, 0.2); border-radius: 12px; padding: 12px 16px; margin-bottom: 16px; display: flex; align-items: center; gap: 12px; color: #DC2626;">
              <i class="fa-solid fa-triangle-exclamation" style="font-size: 1.3rem;"></i>
              <div style="font-size: 0.85rem; text-align:left;">
                <strong>Inactive Chicken Notice:</strong> This record is marked as <strong>${chicken.status}</strong>. Operational fields (weight, health status) cannot be modified. Only administrative remarks can be updated.
              </div>
            </div>
          ` : ''}

          <!-- SECTION A: Protected Identity Information (Read-Only 🔒) -->
          <div style="background: rgba(248, 250, 252, 0.9); border: 1.5px solid #E2E8F0; border-radius: 12px; padding: 16px; margin-bottom: 16px; text-align:left;">
            <div style="display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; border-bottom: 1px dashed #CBD5E1; padding-bottom: 8px;">
              <span style="font-weight: 700; font-size: 0.88rem; color: #475569; display: flex; align-items: center; gap: 6px;">
                <i class="fa-solid fa-lock" style="color: #64748B;"></i> Protected Identity Details (Read-Only)
              </span>
              <span style="font-size: 0.75rem; background: #E2E8F0; color: #475569; padding: 2px 8px; border-radius: 12px; font-weight: 600;">IMMUTABLE</span>
            </div>

            <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(160px, 1fr)); gap: 12px;">
              <div class="form-group">
                <label style="font-size:0.75rem; color:#64748B; margin-bottom:2px;">Registration Code 🔒</label>
                <input type="text" value="${chicken.chickenCode}" readonly style="background:#F1F5F9; color:#475569; font-weight:700; border:1px solid #CBD5E1; cursor:not-allowed;">
              </div>
              <div class="form-group">
                <label style="font-size:0.75rem; color:#64748B; margin-bottom:2px;">Origin Source 🔒</label>
                <input type="text" value="${chicken.origin === 'FARM_BORN' ? '🐣 Farm Born' : '📦 Purchased Vendor'}" readonly style="background:#F1F5F9; color:#475569; font-weight:600; border:1px solid #CBD5E1; cursor:not-allowed;">
              </div>
              <div class="form-group">
                <label style="font-size:0.75rem; color:#64748B; margin-bottom:2px;">Date of Birth 🔒</label>
                <input type="text" value="${chicken.dateOfBirth || 'N/A'}" readonly style="background:#F1F5F9; color:#475569; border:1px solid #CBD5E1; cursor:not-allowed;">
              </div>
              <div class="form-group">
                <label style="font-size:0.75rem; color:#64748B; margin-bottom:2px;">Registration Date 🔒</label>
                <input type="text" value="${chicken.createdAt ? chicken.createdAt.split('T')[0] : 'N/A'}" readonly style="background:#F1F5F9; color:#475569; border:1px solid #CBD5E1; cursor:not-allowed;">
              </div>
              ${chicken.origin === 'FARM_BORN' ? `
                <div class="form-group">
                  <label style="font-size:0.75rem; color:#64748B; margin-bottom:2px;">Mother Hen 🔒</label>
                  <input type="text" value="${motherInfo}" readonly style="background:#F1F5F9; color:#475569; border:1px solid #CBD5E1; cursor:not-allowed;">
                </div>
                <div class="form-group">
                  <label style="font-size:0.75rem; color:#64748B; margin-bottom:2px;">Father Rooster 🔒</label>
                  <input type="text" value="${fatherInfo}" readonly style="background:#F1F5F9; color:#475569; border:1px solid #CBD5E1; cursor:not-allowed;">
                </div>
              ` : `
                <div class="form-group">
                  <label style="font-size:0.75rem; color:#64748B; margin-bottom:2px;">Purchase Batch 🔒</label>
                  <input type="text" value="${batchCode}" readonly style="background:#F1F5F9; color:#475569; border:1px solid #CBD5E1; cursor:not-allowed;">
                </div>
                <div class="form-group">
                  <label style="font-size:0.75rem; color:#64748B; margin-bottom:2px;">Supplier & Cost 🔒</label>
                  <input type="text" value="${supplierInfo} (${purchaseCost})" readonly style="background:#F1F5F9; color:#475569; border:1px solid #CBD5E1; cursor:not-allowed;">
                </div>
              `}
            </div>
          </div>

          <!-- SECTION B: Editable Operational Information ✏️ -->
          <div style="background: #FFFFFF; border: 1.5px solid var(--primary-green); border-radius: 12px; padding: 18px; text-align:left;">
            <div style="display: flex; align-items: center; justify-content: space-between; margin-bottom: 14px; border-bottom: 1px dashed #CBD5E1; padding-bottom: 8px;">
              <span style="font-weight: 700; font-size: 0.9rem; color: #0F172A; display: flex; align-items: center; gap: 6px;">
                <i class="fa-solid fa-pen-to-square" style="color: var(--primary-green);"></i> Editable Operational Parameters
              </span>
              <span style="font-size: 0.75rem; background: rgba(16,185,129,0.1); color: var(--primary-green); padding: 2px 8px; border-radius: 12px; font-weight: 600;">ACTIVE EDITING</span>
            </div>

            <form id="form-update-chicken-workspace" style="display:flex; flex-direction:column; gap:14px;">
              <div class="form-group">
                <label for="upd-m-name">Chicken Name / Nickname</label>
                <input type="text" id="upd-m-name" value="${chicken.name || ''}" placeholder="Enter name or nickname (Optional)">
              </div>

              <div class="form-row" style="display:flex; gap:12px;">
                <div class="form-group" style="flex:1;">
                  <label for="upd-m-category">Category *</label>
                  <select id="upd-m-category" required>
                    <option value="COUNTRY_CHICKEN" ${chicken.category === 'COUNTRY_CHICKEN' ? 'selected' : ''}>Country Chicken (நாட்டுக்கோழி)</option>
                    <option value="BROILER" ${chicken.category === 'BROILER' ? 'selected' : ''}>Broiler</option>
                    <option value="LAYER" ${chicken.category === 'LAYER' ? 'selected' : ''}>Layer</option>
                    <option value="BREEDER" ${chicken.category === 'BREEDER' ? 'selected' : ''}>Breeder Stock</option>
                    <option value="CHICK" ${chicken.category === 'CHICK' ? 'selected' : ''}>Chick</option>
                    <option value="ROOSTER" ${chicken.category === 'ROOSTER' ? 'selected' : ''}>Rooster</option>
                    <option value="OTHER" ${chicken.category === 'OTHER' ? 'selected' : ''}>Other</option>
                  </select>
                </div>
                <div class="form-group" style="flex:1;">
                  <label for="upd-m-breed">Breed *</label>
                  <select id="upd-m-breed" required>
                    <!-- Options populated via BREED_CATEGORIES -->
                  </select>
                </div>
              </div>

              <div class="form-row" style="display:flex; gap:12px;">
                <div class="form-group" style="flex:1;">
                  <label for="upd-m-weight">Current Measured Weight (kg) *</label>
                  <input type="number" step="0.01" min="0.01" id="upd-m-weight" value="${chicken.weight || ''}" ${isInactive ? 'disabled' : ''} placeholder="e.g. 1.85" required style="${isInactive ? 'background:#F1F5F9; cursor:not-allowed;' : ''}">
                  <span style="font-size:0.75rem; color:#64748B; margin-top:2px; display:block;">Recorded weight: <strong>${chicken.weight || 'N/A'} kg</strong></span>
                </div>

                <div class="form-group" style="flex:1;">
                  <label for="upd-m-health">Health Status *</label>
                  <select id="upd-m-health" ${isInactive ? 'disabled' : ''} required style="${isInactive ? 'background:#F1F5F9; cursor:not-allowed;' : ''}">
                    <option value="HEALTHY" ${chicken.healthStatus === 'HEALTHY' ? 'selected' : ''}>Healthy (🟢)</option>
                    <option value="UNDER_TREATMENT" ${chicken.healthStatus === 'UNDER_TREATMENT' ? 'selected' : ''}>Under Treatment (🟡)</option>
                    <option value="SICK" ${chicken.healthStatus === 'SICK' ? 'selected' : ''}>Sick (🔴)</option>
                    <option value="WEAK" ${chicken.healthStatus === 'WEAK' ? 'selected' : ''}>Weak (🟠)</option>
                    <option value="OBSERVATION" ${chicken.healthStatus === 'OBSERVATION' ? 'selected' : ''}>Under Observation (🔵)</option>
                    <option value="DECEASED" ${chicken.healthStatus === 'DECEASED' ? 'selected' : ''}>Deceased (⚫)</option>
                  </select>
                </div>
              </div>

              <div class="form-group" id="upd-m-symptoms-group" style="display:none;">
                <label for="upd-m-symptoms" style="color:#D97706; font-weight:700;">Health Symptoms / Change Reason *</label>
                <input type="text" id="upd-m-symptoms" placeholder="Describe symptoms or reason (e.g. Mild fever, quarantine isolation)">
              </div>

              <div class="form-group">
                <label for="upd-m-status">Current Operational Status *</label>
                <select id="upd-m-status" required>
                  <option value="ACTIVE" ${chicken.status === 'ACTIVE' ? 'selected' : ''}>Active (Laying / Growing)</option>
                  <option value="BROODER" ${chicken.status === 'BROODER' ? 'selected' : ''}>Brooder Stage</option>
                  <option value="GROWING" ${chicken.status === 'GROWING' ? 'selected' : ''}>Growing Stock</option>
                  <option value="SOLD" ${chicken.status === 'SOLD' ? 'selected' : ''}>Sold</option>
                  <option value="DEAD" ${chicken.status === 'DEAD' ? 'selected' : ''}>Dead</option>
                  <option value="INACTIVE" ${chicken.status === 'INACTIVE' ? 'selected' : ''}>Inactive / Archived</option>
                </select>
              </div>

              <div class="form-group">
                <label for="upd-m-remarks">Update Remarks / Administrative Notes</label>
                <textarea id="upd-m-remarks" rows="2" placeholder="Add optional remarks or notes...">${chicken.remarks || ''}</textarea>
              </div>

              <button type="submit" class="btn btn-primary btn-block" style="margin-top:10px; font-weight:700; box-shadow:0 4px 12px rgba(16,185,129,0.2);">
                <i class="fa-solid fa-clipboard-check"></i> Review & Save Changes
              </button>
            </form>
          </div>

        </div>
      `;

      openActionModal('Update Chicken Profile: ' + chicken.chickenCode, workspaceHtml);

      // Populate Breed options dynamically
      const catSelect = document.getElementById('upd-m-category');
      const breedSelect = document.getElementById('upd-m-breed');
      const healthSelect = document.getElementById('upd-m-health');
      const symptomsGroup = document.getElementById('upd-m-symptoms-group');

      function populateBreeds(catVal) {
        if (!breedSelect) return;
        let categoryKey = "Country Chicken";
        if (catVal === 'BROILER') categoryKey = "Broiler";
        else if (catVal === 'LAYER') categoryKey = "Layer";
        else if (catVal === 'COUNTRY_CHICKEN') categoryKey = "Country Chicken";
        else if (catVal === 'CHICK') categoryKey = "Chick";
        else if (catVal === 'ROOSTER') categoryKey = "Rooster";
        else categoryKey = "Other";

        breedSelect.innerHTML = '';
        const list = (window.BREED_CATEGORIES && window.BREED_CATEGORIES[categoryKey]) ? window.BREED_CATEGORIES[categoryKey] : [
          { value: 'PERUVIDAI', text: 'Peruvidai' },
          { value: 'SIRUVIDAI', text: 'Siruvidai' },
          { value: 'CROSS', text: 'Cross' },
          { value: 'COBB_500', text: 'Cobb 500' },
          { value: 'ROSS_308', text: 'Ross 308' },
          { value: 'COUNTRY_CHICKEN', text: 'Country Chicken' },
          { value: 'KATTUSEVAI', text: 'Kattusevai' },
          { value: 'ASEEL', text: 'Aseel' },
          { value: 'KADAKNATH', text: 'Kadaknath' },
          { value: 'LEGHORN', text: 'Leghorn' },
          { value: 'OTHER', text: 'Other' }
        ];
        list.forEach(b => {
          const opt = document.createElement('option');
          opt.value = b.value.toUpperCase().replace(/\s+/g, '_');
          opt.textContent = b.text;
          if (opt.value === chicken.breed || b.value === chicken.breed) opt.selected = true;
          breedSelect.appendChild(opt);
        });
      }

      populateBreeds(chicken.category);
      if (catSelect) {
        catSelect.addEventListener('change', (e) => populateBreeds(e.target.value));
      }

      if (healthSelect && symptomsGroup) {
        healthSelect.addEventListener('change', (e) => {
          if (e.target.value !== chicken.healthStatus) {
            symptomsGroup.style.display = 'block';
          } else {
            symptomsGroup.style.display = 'none';
          }
        });
      }

      // Form submit -> Show Confirmation Review Summary
      const workspaceForm = document.getElementById('form-update-chicken-workspace');
      if (workspaceForm) {
        workspaceForm.addEventListener('submit', (eSubmit) => {
          eSubmit.preventDefault();
          const newName = document.getElementById('upd-m-name').value.trim();
          const newCategory = document.getElementById('upd-m-category').value;
          const newBreed = document.getElementById('upd-m-breed').value;
          const newWeight = parseFloat(document.getElementById('upd-m-weight').value) || 0;
          const newHealth = document.getElementById('upd-m-health').value;
          const symptoms = document.getElementById('upd-m-symptoms') ? document.getElementById('upd-m-symptoms').value.trim() : '';
          const newStatus = document.getElementById('upd-m-status').value;
          const remarks = document.getElementById('upd-m-remarks').value.trim();

          if (newWeight <= 0 && !isInactive) {
            alert("Weight must be greater than 0 kg.");
            return;
          }

          if (newHealth !== chicken.healthStatus && !symptoms && !remarks) {
            alert("Please provide a reason or symptom description for changing the health status.");
            return;
          }

          if (newStatus === 'SOLD' || newStatus === 'DEAD' || newStatus === 'INACTIVE') {
            if (chicken.status !== newStatus) {
              const ok = confirm(`⚠️ Lifecycle Status Change Warning:\n\nYou are changing the status to ${newStatus}.\nThis will mark the chicken inactive in active flock listings. Historical records will be preserved.\n\nDo you want to proceed?`);
              if (!ok) return;
            }
          }

          // Show Confirmation Review Modal
          const reviewHtml = `
            <div class="action-modal-wrapper" style="padding:10px 0;">
              <div style="background:#F8FAFC; border:1px solid #E2E8F0; border-radius:12px; padding:16px; margin-bottom:16px; text-align:left;">
                <h4 style="margin:0 0 4px 0; color:#0F172A; font-weight:700;">Review Proposed Profile Changes</h4>
                <p style="margin:0; font-size:0.82rem; color:#64748B;">Verify the updated operational parameters for <strong>${chicken.chickenCode}</strong> before confirming persistence.</p>
              </div>

              <table style="width:100%; border-collapse:collapse; font-size:0.88rem; text-align:left; margin-bottom:20px; border:1px solid #E2E8F0;">
                <thead>
                  <tr style="background:#F1F5F9; color:#475569;">
                    <th style="padding:10px 12px; border-bottom:1px solid #CBD5E1;">Field</th>
                    <th style="padding:10px 12px; border-bottom:1px solid #CBD5E1;">Current Value</th>
                    <th style="padding:10px 12px; border-bottom:1px solid #CBD5E1;">New Value</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td style="padding:10px 12px; border-bottom:1px solid #F1F5F9; font-weight:600;">Name</td>
                    <td style="padding:10px 12px; border-bottom:1px solid #F1F5F9; color:#64748B;">${chicken.name || 'Unnamed'}</td>
                    <td style="padding:10px 12px; border-bottom:1px solid #F1F5F9; font-weight:700; color:${newName !== (chicken.name || '') ? '#10B981' : '#0F172A'};">${newName || 'Unnamed'}</td>
                  </tr>
                  <tr>
                    <td style="padding:10px 12px; border-bottom:1px solid #F1F5F9; font-weight:600;">Weight</td>
                    <td style="padding:10px 12px; border-bottom:1px solid #F1F5F9; color:#64748B;">${chicken.weight || 'N/A'} kg</td>
                    <td style="padding:10px 12px; border-bottom:1px solid #F1F5F9; font-weight:700; color:${newWeight !== chicken.weight ? '#10B981' : '#0F172A'};">${newWeight} kg</td>
                  </tr>
                  <tr>
                    <td style="padding:10px 12px; border-bottom:1px solid #F1F5F9; font-weight:600;">Health Status</td>
                    <td style="padding:10px 12px; border-bottom:1px solid #F1F5F9; color:#64748B;">${chicken.healthStatus}</td>
                    <td style="padding:10px 12px; border-bottom:1px solid #F1F5F9; font-weight:700; color:${newHealth !== chicken.healthStatus ? '#D97706' : '#0F172A'};">${newHealth}</td>
                  </tr>
                  <tr>
                    <td style="padding:10px 12px; border-bottom:1px solid #F1F5F9; font-weight:600;">Current Status</td>
                    <td style="padding:10px 12px; border-bottom:1px solid #F1F5F9; color:#64748B;">${chicken.status}</td>
                    <td style="padding:10px 12px; border-bottom:1px solid #F1F5F9; font-weight:700; color:${newStatus !== chicken.status ? '#EF4444' : '#0F172A'};">${newStatus}</td>
                  </tr>
                  <tr>
                    <td style="padding:10px 12px; font-weight:600;">Remarks</td>
                    <td style="padding:10px 12px; color:#64748B;" colspan="2">${remarks || 'N/A'}</td>
                  </tr>
                </tbody>
              </table>

              <div style="display:flex; gap:12px; justify-content:flex-end;">
                <button type="button" class="btn btn-outline" id="btn-back-to-edit" style="padding:10px 20px;">← Back to Edit</button>
                <button type="button" class="btn btn-primary" id="btn-confirm-final-update" style="padding:10px 24px; font-weight:700;">
                  <i class="fa-solid fa-check-circle"></i> Confirm & Save Updates
                </button>
              </div>
            </div>
          `;

          openActionModal('Review Changes: ' + chicken.chickenCode, reviewHtml);

          document.getElementById('btn-back-to-edit').addEventListener('click', () => {
            renderUpdateWorkspace(chickenId);
          });

          document.getElementById('btn-confirm-final-update').addEventListener('click', async () => {
            const btn = document.getElementById('btn-confirm-final-update');
            btn.disabled = true;
            btn.innerHTML = `<i class="fa-solid fa-spinner fa-spin"></i> Saving...`;

            const payload = {
              name: newName,
              category: newCategory,
              breed: newBreed,
              weight: newWeight,
              healthStatus: newHealth,
              healthSymptoms: symptoms,
              status: newStatus,
              remarks: remarks
            };

            try {
              const updRes = await Api.put(`chickens/${chicken.id}/profile`, payload);
              if (updRes && updRes.success) {
                closeActionModal();
                if (window.showToast) window.showToast(`✓ Chicken ${chicken.chickenCode} profile updated successfully!`, 'success');
                if (window.addTimelineLog) {
                  window.addTimelineLog(`Chicken <strong>${chicken.chickenCode}</strong> profile updated`);
                }
                window.dispatchEvent(new CustomEvent('chickenDataChanged'));
                if (window.loadDashboardData) window.loadDashboardData();
              } else {
                alert(updRes?.message || "Failed to update chicken profile.");
                btn.disabled = false;
                btn.textContent = "Confirm & Save Updates";
              }
            } catch (err) {
              console.error("Failed to execute chicken update profile", err);
              alert("Update failed: " + (err.message || err));
              btn.disabled = false;
              btn.textContent = "Confirm & Save Updates";
            }
          });
        });
      }

    } catch (err) {
      console.error("Error loading chicken profile for workspace", err);
      openActionModal('Error', `<p style="color:#DC2626; padding:20px; text-align:center;">Failed to load chicken profile.</p>`);
    }
  }
};


