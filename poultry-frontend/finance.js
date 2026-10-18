import { Api, showToast } from './api.js';
import { Storage } from './storage.js';
import { AuthService } from './authService.js';
import { masterDataService } from './masterDataService.js';

// Currency & Date Formatting Helpers
export function formatINR(val) {
  if (val === null || val === undefined || isNaN(val)) return '₹0.00';
  return '₹' + Number(val).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

export function formatDate(dateStr) {
  if (!dateStr) return '—';
  try {
    const d = new Date(dateStr);
    return d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
  } catch (e) {
    return dateStr;
  }
}

// Module State
const state = {
  transactions: [],
  page: 0,
  size: 20,
  totalPages: 0,
  totalElements: 0,
  filters: {
    type: 'all',
    category: 'all',
    paymentMethod: 'all',
    search: '',
    startDate: '',
    endDate: ''
  },
  categories: {
    income: [],
    expense: []
  },
  accounts: [],
  defaultAccountId: null,
  financeReport: null,
  financeReportPeriod: null,
  cashFlowPeriod: 'this_month',
  salesOrders: [],
  feedPurchases: [],
  activeTab: 'ledger'
};

// Modal Scroll Lock Manager (Requirement 31)
const ModalManager = {
  openModals: [],
  
  open(modalId) {
    const modal = document.getElementById(modalId);
    if (!modal) return;
    modal.classList.add('open');
    this.openModals.push(modalId);
    document.body.style.overflow = 'hidden';
  },
  
  close(modalId) {
    const modal = document.getElementById(modalId);
    if (modal) {
      modal.classList.remove('open');
    }
    this.openModals = this.openModals.filter(id => id !== modalId);
    if (this.openModals.length === 0) {
      document.body.style.overflow = '';
    }
  },
  
  closeTopmost() {
    if (this.openModals.length > 0) {
      const topId = this.openModals.pop();
      const modal = document.getElementById(topId);
      if (modal) modal.classList.remove('open');
      if (this.openModals.length === 0) {
        document.body.style.overflow = '';
      }
    }
  }
};

// Global helper for opening modals from action buttons
window.financeApp = {
  openRecordIncome: () => {
    const today = new Date().toISOString().slice(0, 10);
    const dateInput = document.getElementById('inc-date');
    if (dateInput && !dateInput.value) dateInput.value = today;
    ModalManager.open('modal-record-income');
  },
  openRecordExpense: () => {
    const today = new Date().toISOString().slice(0, 10);
    const dateInput = document.getElementById('exp-date');
    if (dateInput && !dateInput.value) dateInput.value = today;
    ModalManager.open('modal-record-expense');
  },
  openModal: (id) => ModalManager.open(id),
  closeModal: (id) => ModalManager.close(id),
  refreshFinanceForFarm: (newFarmId) => refreshFinanceForFarm(newFarmId)
};

// Setup Listeners for ESC and Backdrop Clicks
function initModalListeners() {
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && ModalManager.openModals.length > 0) {
      ModalManager.closeTopmost();
    }
  });

  document.querySelectorAll('.finance-modal-overlay').forEach(overlay => {
    overlay.addEventListener('click', (e) => {
      if (e.target === overlay) {
        ModalManager.close(overlay.id);
      }
    });
  });

  document.querySelectorAll('[data-close]').forEach(btn => {
    btn.addEventListener('click', () => {
      const targetId = btn.getAttribute('data-close');
      ModalManager.close(targetId);
    });
  });

  // Open Record Income
  document.getElementById('btn-open-record-income')?.addEventListener('click', () => {
    const today = new Date().toISOString().slice(0, 10);
    const dateInput = document.getElementById('inc-date');
    if (dateInput && !dateInput.value) dateInput.value = today;
    ModalManager.open('modal-record-income');
  });

  // Open Record Expense
  document.getElementById('btn-open-record-expense')?.addEventListener('click', () => {
    const today = new Date().toISOString().slice(0, 10);
    const dateInput = document.getElementById('exp-date');
    if (dateInput && !dateInput.value) dateInput.value = today;
    ModalManager.open('modal-record-expense');
  });

  // Open Export Modal
  document.getElementById('btn-open-export-report')?.addEventListener('click', () => {
    ModalManager.open('modal-export-report');
  });
}

// Sub-Tabs Switching
function initSubTabs() {
  const tabs = [
    { btnId: 'btn-tab-ledger', paneId: 'pane-ledger' },
    { btnId: 'btn-tab-pnl', paneId: 'pane-pnl' },
    { btnId: 'btn-tab-cashflow', paneId: 'pane-cashflow' },
    { btnId: 'btn-tab-expense-breakdown', paneId: 'pane-expense-breakdown' },
    { btnId: 'btn-tab-payments', paneId: 'pane-payments' },
    { btnId: 'btn-tab-reports', paneId: 'pane-reports' }
  ];

  tabs.forEach(t => {
    const btn = document.getElementById(t.btnId);
    if (!btn) return;
    btn.addEventListener('click', () => {
      tabs.forEach(other => {
        document.getElementById(other.btnId)?.classList.remove('active');
        const p = document.getElementById(other.paneId);
        if (p) p.style.display = 'none';
      });
      btn.classList.add('active');
      const pane = document.getElementById(t.paneId);
      if (pane) pane.style.display = 'block';
      state.activeTab = t.paneId.replace('pane-', '');

      // Trigger subtab specific loads
      if (state.activeTab === 'pnl') renderProfitAndLoss();
      if (state.activeTab === 'cashflow') renderCashFlow();
      if (state.activeTab === 'expense-breakdown') renderExpenseBreakdown();
      if (state.activeTab === 'payments') loadPaymentTracking();
    });
  });
}

// Current Farm Identifier Helper
export function getCurrentFarmId() {
  return localStorage.getItem('poultry_active_farm_id') || '1';
}

// Multi-Farm Isolated Finance Report Cache: Keyed by `${farmId}:${period}`
const reportCache = new Map();

async function getFinanceReport(period = 'this_month', forceRefresh = false) {
  const currentFarmId = getCurrentFarmId();
  const cacheKey = `${currentFarmId}:${period}`;

  if (!forceRefresh && reportCache.has(cacheKey)) {
    const cached = reportCache.get(cacheKey);
    state.financeReport = cached;
    state.financeReportPeriod = period;
    return cached;
  }

  const res = await Api.get(`reports/finance?dateFilter=${period}&farmId=${currentFarmId}`);
  const data = res && res.data ? res.data : (res || {});
  reportCache.set(cacheKey, data);
  state.financeReport = data;
  state.financeReportPeriod = period;
  return data;
}

export function invalidateFinanceReportCache() {
  reportCache.clear();
  state.financeReport = null;
  state.financeReportPeriod = null;
}

// 1. Load Top 8 KPIs from Real Backend Data (Requirement 4)
async function loadFinanceKPIs(forceRefresh = false) {
  try {
    const data = await getFinanceReport('this_month', forceRefresh);

    // 1. Today's Income
    const elTodayInc = document.getElementById('kpi-today-income');
    if (elTodayInc) elTodayInc.textContent = formatINR(data.todayIncome || 0);

    // 2. Today's Expenses
    const elTodayExp = document.getElementById('kpi-today-expenses');
    if (elTodayExp) elTodayExp.textContent = formatINR(data.todayExpense || 0);

    // 3. Monthly Income
    const elMonInc = document.getElementById('kpi-monthly-income');
    const monInc = data.monthlyIncome !== undefined ? data.monthlyIncome : (data.totalIncome || 0);
    if (elMonInc) elMonInc.textContent = formatINR(monInc);

    // 4. Monthly Expenses
    const elMonExp = document.getElementById('kpi-monthly-expenses');
    const monExp = data.monthlyExpense !== undefined ? data.monthlyExpense : (data.totalExpense !== undefined ? data.totalExpense : (data.totalExpenses || 0));
    if (elMonExp) elMonExp.textContent = formatINR(monExp);

    // 5. Net Profit
    const elProfit = document.getElementById('kpi-net-profit');
    if (elProfit) {
      const profit = data.netProfit !== undefined ? data.netProfit : (monInc - monExp);
      elProfit.textContent = formatINR(profit);
      elProfit.style.color = profit >= 0 ? '#16A34A' : '#DC2626';
    }

    // 6. Cash Balance
    const elCash = document.getElementById('kpi-cash-balance');
    if (elCash) elCash.textContent = formatINR(data.cashBalance || 0);

    // 7. Outstanding Receivables
    const elRec = document.getElementById('kpi-receivables');
    if (elRec) elRec.textContent = formatINR(data.outstandingReceivables || 0);

    // 8. Outstanding Payables
    const elPay = document.getElementById('kpi-payables');
    if (elPay) elPay.textContent = formatINR(data.outstandingPayables || 0);

  } catch (err) {
    console.error('Failed to load finance KPIs:', err);
  }
}

// 2. Load Categories and Ledger Accounts
async function loadCategoriesAndAccounts() {
  try {
    const [incRes, expRes, accRes] = await Promise.all([
      Api.get('income-categories').catch(() => ({ data: [] })),
      Api.get('expense-categories').catch(() => ({ data: [] })),
      Api.get('ledger-accounts').catch(() => ({ data: [] }))
    ]);

    state.categories.income = incRes && incRes.data ? incRes.data : (Array.isArray(incRes) ? incRes : []);
    state.categories.expense = expRes && expRes.data ? expRes.data : (Array.isArray(expRes) ? expRes : []);
    state.accounts = accRes && accRes.data ? accRes.data : (Array.isArray(accRes) ? accRes : []);

    if (state.accounts.length > 0) {
      const defaultCash = state.accounts.find(a => a.accountCode === 'CASH_01' || a.accountType === 'ASSET') || state.accounts[0];
      state.defaultAccountId = defaultCash.id;
    }

    populateCategoryDropdowns();
  } catch (err) {
    console.error('Failed to load categories/accounts:', err);
  }
}

function populateCategoryDropdowns() {
  // Ledger filter category dropdown
  const filterCat = document.getElementById('filter-ledger-category');
  if (filterCat) {
    let opts = '<option value="all">All Categories</option>';
    if (state.categories.income.length > 0) {
      opts += '<optgroup label="Income Categories">';
      state.categories.income.forEach(c => {
        opts += `<option value="INC_${c.id}">${c.categoryName || c.name}</option>`;
      });
      opts += '</optgroup>';
    }
    if (state.categories.expense.length > 0) {
      opts += '<optgroup label="Expense Categories">';
      state.categories.expense.forEach(c => {
        opts += `<option value="EXP_${c.id}">${c.categoryName || c.name}</option>`;
      });
      opts += '</optgroup>';
    }
    filterCat.innerHTML = opts;
  }

  // Modal Record Income dropdown
  const modalIncCat = document.getElementById('inc-category');
  if (modalIncCat && state.categories.income.length > 0) {
    let opts = '<option value="">Select category...</option>';
    state.categories.income.forEach(c => {
      opts += `<option value="${c.id}">${c.categoryName || c.name}</option>`;
    });
    modalIncCat.innerHTML = opts;
  }

  // Modal Record Expense dropdown
  const modalExpCat = document.getElementById('exp-category');
  if (modalExpCat && state.categories.expense.length > 0) {
    let opts = '<option value="">Select category...</option>';
    state.categories.expense.forEach(c => {
      opts += `<option value="${c.id}">${c.categoryName || c.name}</option>`;
    });
    modalExpCat.innerHTML = opts;
  }
}

// 3. Load & Render Financial Ledger Book (Requirement 7)
async function loadLedgerBook() {
  const tbody = document.getElementById('ledger-table-tbody');
  if (!tbody) return;

  tbody.innerHTML = `<tr><td colspan="10" style="text-align: center; padding: 32px; color: #64748B;"><i class="fa-solid fa-spinner fa-spin fa-2x"></i><p style="margin-top: 8px;">Loading ledger transactions...</p></td></tr>`;

  try {
    let query = `ledger-transactions?page=${state.page}&size=${state.size}&sort=id,desc&farmId=${getCurrentFarmId()}`;
    if (state.filters.type !== 'all') {
      query += `&transactionType=${encodeURIComponent(state.filters.type)}`;
    }
    if (state.filters.category !== 'all') {
      if (state.filters.category.startsWith('INC_')) {
        query += `&incomeCategoryId=${state.filters.category.replace('INC_', '')}`;
      } else if (state.filters.category.startsWith('EXP_')) {
        query += `&expenseCategoryId=${state.filters.category.replace('EXP_', '')}`;
      }
    }
    if (state.filters.paymentMethod !== 'all') {
      query += `&paymentMethod=${encodeURIComponent(state.filters.paymentMethod)}`;
    }
    if (state.filters.startDate) {
      query += `&startDate=${encodeURIComponent(state.filters.startDate)}`;
    }
    if (state.filters.endDate) {
      query += `&endDate=${encodeURIComponent(state.filters.endDate)}`;
    }

    const res = await Api.get(query);
    const data = res && res.data ? res.data : res;
    const content = data && data.content ? data.content : (Array.isArray(data) ? data : []);

    state.transactions = content;
    state.totalPages = data.totalPages || (content.length > 0 ? 1 : 0);
    state.totalElements = data.totalElements !== undefined ? data.totalElements : content.length;

    renderLedgerTable();
    updateLedgerPagination();
  } catch (err) {
    console.error('Failed to load ledger transactions:', err);
    tbody.innerHTML = `<tr><td colspan="10" style="text-align: center; padding: 24px; color: #DC2626;"><i class="fa-solid fa-triangle-exclamation"></i> Error loading ledger records. Please refresh.</td></tr>`;
  }
}

function renderLedgerTable() {
  const tbody = document.getElementById('ledger-table-tbody');
  if (!tbody) return;

  // Search filter applied locally for responsive typing
  const search = state.filters.search.toLowerCase().trim();
  const filtered = state.transactions.filter(t => {
    if (!search) return true;
    const ref = (t.transactionCode || '').toLowerCase();
    const desc = (t.description || '').toLowerCase();
    const remarks = (t.remarks || '').toLowerCase();
    const cat = (t.incomeCategoryName || t.expenseCategoryName || '').toLowerCase();
    return ref.includes(search) || desc.includes(search) || remarks.includes(search) || cat.includes(search);
  });

  if (filtered.length === 0) {
    tbody.innerHTML = `
      <tr>
        <td colspan="10">
          <div class="finance-empty-state">
            <i class="fa-solid fa-book-open finance-empty-state-icon"></i>
            <h4>No financial transactions for this farm yet</h4>
            <p>Transactions recorded for this farm will appear here.</p>
            <div style="display: flex; gap: 8px; justify-content: center;">
              <button class="btn btn-outline" onclick="window.financeApp?.openRecordIncome?.() || document.getElementById('btn-open-record-income')?.click()"><i class="fa-solid fa-plus"></i> Record Income</button>
              <button class="btn btn-primary" onclick="window.financeApp?.openRecordExpense?.() || document.getElementById('btn-open-record-expense')?.click()" style="background: #DC2626; border-color: #DC2626;"><i class="fa-solid fa-plus"></i> Record Farm Expense</button>
            </div>
          </div>
        </td>
      </tr>
    `;
    return;
  }

  tbody.innerHTML = filtered.map(t => {
    const isIncome = t.transactionType === 'INCOME';
    const isExpense = t.transactionType === 'EXPENSE';
    const amountClass = isIncome ? 'amount-income' : (isExpense ? 'amount-expense' : '');
    const amountSign = isIncome ? '+ ' : (isExpense ? '− ' : '');
    
    // Category Name
    const categoryName = t.incomeCategoryName || t.expenseCategoryName || (isIncome ? 'Farm Income' : 'Farm Expense');
    
    // Party Extraction
    let party = '—';
    if (t.remarks && t.remarks.includes('Customer/Party:')) {
      const match = t.remarks.match(/Customer\/Party:\s*([^|]+)/);
      if (match) party = match[1].trim();
    } else if (t.remarks && t.remarks.includes('Supplier:')) {
      const match = t.remarks.match(/Supplier:\s*([^|]+)/);
      if (match) party = match[1].trim();
    } else if (t.remarks) {
      party = t.remarks;
    }

    // Source Tag
    let sourceClass = 'source-tag manual';
    let sourceLabel = 'Manual Entry';
    if (t.referenceType === 'SALE') {
      sourceClass = 'source-tag sales';
      sourceLabel = 'Sales Mgmt';
    } else if (t.referenceType === 'FEED_PURCHASE') {
      sourceClass = 'source-tag feed';
      sourceLabel = 'Feed Mgmt';
    }

    return `
      <tr style="border-bottom: 1px solid var(--neutral-light-gray); cursor: pointer;" data-txn-id="${t.id}" class="ledger-row">
        <td style="padding: 12px 16px; font-size: 0.82rem; color: #475569; white-space: nowrap;">${formatDate(t.transactionDate)}</td>
        <td style="padding: 12px 16px; font-weight: 700; font-size: 0.82rem; color: var(--neutral-dark); font-family: monospace;">${t.transactionCode || ('TXN-' + t.id)}</td>
        <td style="padding: 12px 16px; font-size: 0.82rem; color: #334155; max-width: 200px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis;" title="${t.description || ''}">${t.description || '—'}</td>
        <td style="padding: 12px 16px; font-size: 0.8rem; font-weight: 600; color: #475569;">${categoryName}</td>
        <td style="padding: 12px 16px;">
          <span style="font-size: 0.72rem; font-weight: 700; padding: 2px 8px; border-radius: 12px; background: ${isIncome ? 'rgba(22, 163, 74, 0.12)' : (isExpense ? 'rgba(220, 38, 38, 0.12)' : '#F1F5F9')}; color: ${isIncome ? '#15803D' : (isExpense ? '#DC2626' : '#475569')};">
            ${t.transactionType}
          </span>
        </td>
        <td style="padding: 12px 16px; font-size: 0.88rem;" class="${amountClass}">${amountSign}${formatINR(t.amount)}</td>
        <td style="padding: 12px 16px; font-size: 0.8rem; color: #64748B;">${t.paymentMethod || 'CASH'}</td>
        <td style="padding: 12px 16px; font-size: 0.8rem; color: #334155; font-weight: 500;">${party}</td>
        <td style="padding: 12px 16px;"><span class="${sourceClass}">${sourceLabel}</span></td>
        <td style="padding: 12px 16px; text-align: center;">
          <button class="btn btn-outline btn-view-txn" data-id="${t.id}" style="padding: 4px 10px; font-size: 0.75rem;"><i class="fa-solid fa-eye"></i> Audit</button>
        </td>
      </tr>
    `;
  }).join('');

  // Row click opens transaction detail
  tbody.querySelectorAll('.btn-view-txn, .ledger-row').forEach(el => {
    el.addEventListener('click', (e) => {
      e.stopPropagation();
      const id = el.getAttribute('data-txn-id') || el.getAttribute('data-id');
      if (id) openTransactionDetailModal(id);
    });
  });
}

function updateLedgerPagination() {
  const summary = document.getElementById('lbl-ledger-pagination-summary');
  const btnPrev = document.getElementById('btn-ledger-prev');
  const btnNext = document.getElementById('btn-ledger-next');

  const start = state.totalElements === 0 ? 0 : state.page * state.size + 1;
  const end = Math.min((state.page + 1) * state.size, state.totalElements);

  if (summary) {
    summary.textContent = `Showing ${start} to ${end} of ${state.totalElements} entries`;
  }
  if (btnPrev) btnPrev.disabled = state.page <= 0;
  if (btnNext) btnNext.disabled = state.page >= state.totalPages - 1;
}

// 4. Open Transaction Detail Modal (Requirement 8)
async function openTransactionDetailModal(txnId) {
  const modalBody = document.getElementById('txn-detail-modal-body');
  if (!modalBody) return;

  modalBody.innerHTML = `<div style="text-align: center; padding: 32px;"><i class="fa-solid fa-spinner fa-spin fa-2x"></i><p style="margin-top: 8px;">Loading audit details...</p></div>`;
  ModalManager.open('modal-txn-detail');

  try {
    const res = await Api.get(`ledger-transactions/${txnId}`);
    const txn = res && res.data ? res.data : res;

    const isIncome = txn.transactionType === 'INCOME';
    const isExpense = txn.transactionType === 'EXPENSE';
    const categoryName = txn.incomeCategoryName || txn.expenseCategoryName || (isIncome ? 'Farm Income' : 'Farm Expense');

    let sourceModule = 'Manual Accounting';
    let sourceRef = 'Direct entry';
    if (txn.referenceType === 'SALE') {
      sourceModule = 'Sales Management';
      sourceRef = `Sales Order #${txn.referenceId || 'N/A'}`;
    } else if (txn.referenceType === 'FEED_PURCHASE') {
      sourceModule = 'Feed Management';
      sourceRef = `Feed Purchase #${txn.referenceId || 'N/A'}`;
    }

    modalBody.innerHTML = `
      <div style="background: #F8FAFC; border: 1px solid var(--neutral-light-gray); border-radius: 8px; padding: 18px; margin-bottom: 20px;">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; border-bottom: 1px solid #E2E8F0; padding-bottom: 10px;">
          <div>
            <span style="font-size: 0.72rem; text-transform: uppercase; font-weight: 700; color: #64748B;">Transaction ID & Code</span>
            <div style="font-size: 1.15rem; font-weight: 800; color: var(--neutral-dark); font-family: monospace;">${txn.transactionCode || ('TXN-' + txn.id)} (#${txn.id})</div>
          </div>
          <div style="text-align: right;">
            <span style="font-size: 0.72rem; text-transform: uppercase; font-weight: 700; color: #64748B;">Type</span>
            <div>
              <span style="font-size: 0.85rem; font-weight: 700; padding: 3px 10px; border-radius: 12px; background: ${isIncome ? 'rgba(22, 163, 74, 0.15)' : (isExpense ? 'rgba(220, 38, 38, 0.15)' : '#E2E8F0')}; color: ${isIncome ? '#15803D' : (isExpense ? '#DC2626' : '#1E293B')};">
                ${txn.transactionType}
              </span>
            </div>
          </div>
        </div>

        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 14px; font-size: 0.84rem;">
          <div><strong style="color: #64748B;">Net Amount:</strong> <span style="font-size: 1.1rem; font-weight: 800; color: ${isIncome ? '#16A34A' : '#DC2626'};">${isIncome ? '+' : '−'} ${formatINR(txn.amount)}</span></div>
          <div><strong style="color: #64748B;">Transaction Date:</strong> <span>${formatDate(txn.transactionDate)}</span></div>
          <div><strong style="color: #64748B;">Category:</strong> <span>${categoryName}</span></div>
          <div><strong style="color: #64748B;">Payment Method:</strong> <span>${txn.paymentMethod || 'CASH'}</span></div>
          <div><strong style="color: #64748B;">Ledger Account:</strong> <span>${txn.ledgerAccountName || 'Default Cash Account'}</span></div>
          <div><strong style="color: #64748B;">Created By:</strong> <span>${txn.createdBy || 'System Administrator'}</span></div>
        </div>
      </div>

      <!-- Traceability Banner (Requirement 8) -->
      <div style="background: rgba(59, 130, 246, 0.08); border-left: 4px solid #3B82F6; padding: 12px 16px; border-radius: 0 6px 6px 0; margin-bottom: 20px;">
        <h5 style="margin: 0 0 4px 0; font-size: 0.84rem; color: #1E40AF;"><i class="fa-solid fa-fingerprint"></i> Audit Traceability</h5>
        <div style="font-size: 0.8rem; color: #334155;">
          <strong>Source Module:</strong> ${sourceModule} &nbsp;|&nbsp; <strong>Reference Code:</strong> ${sourceRef}
        </div>
      </div>

      <div style="margin-bottom: 16px;">
        <label style="font-size: 0.75rem; text-transform: uppercase; font-weight: 700; color: #64748B; display: block; margin-bottom: 4px;">Description / Particulars</label>
        <div style="padding: 10px 14px; background: #FFFFFF; border: 1px solid var(--neutral-light-gray); border-radius: 6px; font-size: 0.85rem; color: #1E293B;">
          ${txn.description || 'No specific description provided.'}
        </div>
      </div>

      <div style="margin-bottom: 10px;">
        <label style="font-size: 0.75rem; text-transform: uppercase; font-weight: 700; color: #64748B; display: block; margin-bottom: 4px;">Remarks & Party Meta</label>
        <div style="padding: 10px 14px; background: #FFFFFF; border: 1px solid var(--neutral-light-gray); border-radius: 6px; font-size: 0.85rem; color: #475569;">
          ${txn.remarks || 'None'}
        </div>
      </div>
    `;
  } catch (err) {
    console.error('Failed to load transaction audit:', err);
    modalBody.innerHTML = `<div style="text-align: center; padding: 24px; color: #DC2626;"><i class="fa-solid fa-triangle-exclamation"></i> Failed to retrieve transaction record.</div>`;
  }
}

// 5. Submit Record Income (Requirement 5)
function initRecordIncomeForm() {
  const form = document.getElementById('form-record-income');
  if (!form) return;

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const btnSubmit = document.getElementById('btn-submit-income');
    if (btnSubmit) btnSubmit.disabled = true;

    try {
      const categoryId = document.getElementById('inc-category').value;
      const amount = parseFloat(document.getElementById('inc-amount').value);
      const transactionDate = document.getElementById('inc-date').value;
      const paymentMethod = document.getElementById('inc-payment').value;
      const party = document.getElementById('inc-party').value.trim();
      const ref = document.getElementById('inc-ref').value.trim();
      const description = document.getElementById('inc-desc').value.trim();

      if (!amount || amount <= 0) {
        showToast('Amount must be greater than zero.', 'error');
        if (btnSubmit) btnSubmit.disabled = false;
        return;
      }
      if (!transactionDate) {
        showToast('Transaction date is required.', 'error');
        if (btnSubmit) btnSubmit.disabled = false;
        return;
      }

      const remarks = `Customer/Party: ${party || 'Walk-in'} | Ref: ${ref || 'MANUAL'}`;

      const payload = {
        transactionType: 'INCOME',
        ledgerAccountId: state.defaultAccountId || 1,
        incomeCategoryId: categoryId ? parseInt(categoryId) : null,
        amount: amount,
        paymentMethod: paymentMethod,
        transactionDate: transactionDate,
        description: description || 'Farm income receipt',
        remarks: remarks,
        farmId: parseInt(getCurrentFarmId(), 10)
      };

      await Api.post('ledger-transactions', payload);
      showToast('Farm income recorded successfully in ledger.', 'success');
      form.reset();
      ModalManager.close('modal-record-income');
      
      // Refresh Data
      invalidateFinanceReportCache();
      await loadFinanceKPIs(true);
      await loadLedgerBook();
      if (state.activeTab === 'pnl') renderProfitAndLoss();
      if (state.activeTab === 'cashflow') renderCashFlow(state.cashFlowPeriod);
      if (state.activeTab === 'expense-breakdown') renderExpenseBreakdown();
    } catch (err) {
      console.error('Failed to record income:', err);
      showToast(err.message || 'Failed to record income.', 'error');
    } finally {
      if (btnSubmit) btnSubmit.disabled = false;
    }
  });
}

// 6. Submit Record Expense (Requirement 6)
function initRecordExpenseForm() {
  const form = document.getElementById('form-record-expense');
  if (!form) return;

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const btnSubmit = document.getElementById('btn-submit-expense');
    if (btnSubmit) btnSubmit.disabled = true;

    try {
      const categoryId = document.getElementById('exp-category').value;
      const amount = parseFloat(document.getElementById('exp-amount').value);
      const transactionDate = document.getElementById('exp-date').value;
      const paymentMethod = document.getElementById('exp-payment').value;
      const party = document.getElementById('exp-party').value.trim();
      const ref = document.getElementById('exp-ref').value.trim();
      const description = document.getElementById('exp-desc').value.trim();

      if (!amount || amount <= 0) {
        showToast('Amount must be greater than zero.', 'error');
        if (btnSubmit) btnSubmit.disabled = false;
        return;
      }
      if (!transactionDate) {
        showToast('Transaction date is required.', 'error');
        if (btnSubmit) btnSubmit.disabled = false;
        return;
      }

      const remarks = `Supplier: ${party || 'Vendor'} | Bill: ${ref || 'MANUAL'}`;

      const payload = {
        transactionType: 'EXPENSE',
        ledgerAccountId: state.defaultAccountId || 1,
        expenseCategoryId: categoryId ? parseInt(categoryId) : null,
        amount: amount,
        paymentMethod: paymentMethod,
        transactionDate: transactionDate,
        description: description || 'Farm operating expense',
        remarks: remarks,
        farmId: parseInt(getCurrentFarmId(), 10)
      };

      await Api.post('ledger-transactions', payload);
      showToast('Farm expense recorded successfully in ledger.', 'success');
      form.reset();
      ModalManager.close('modal-record-expense');
      
      // Refresh Data
      invalidateFinanceReportCache();
      await loadFinanceKPIs(true);
      await loadLedgerBook();
      if (state.activeTab === 'pnl') renderProfitAndLoss();
      if (state.activeTab === 'cashflow') renderCashFlow(state.cashFlowPeriod);
      if (state.activeTab === 'expense-breakdown') renderExpenseBreakdown();
    } catch (err) {
      console.error('Failed to record expense:', err);
      showToast(err.message || 'Failed to record expense.', 'error');
    } finally {
      if (btnSubmit) btnSubmit.disabled = false;
    }
  });
}

// 7. Render Profit & Loss (Requirement 9)
async function renderProfitAndLoss() {
  try {
    const data = await getFinanceReport('this_month');

    const totalIncome = data.monthlyIncome !== undefined ? data.monthlyIncome : (data.totalIncome || 0);
    const totalExpenses = data.monthlyExpense !== undefined ? data.monthlyExpense : (data.totalExpense !== undefined ? data.totalExpense : (data.totalExpenses || 0));
    const netProfit = data.netProfit !== undefined ? data.netProfit : (totalIncome - totalExpenses);

    document.getElementById('pnl-total-income').textContent = formatINR(totalIncome);
    document.getElementById('pnl-total-expenses').textContent = formatINR(totalExpenses);
    
    const elPnlNet = document.getElementById('pnl-net-profit');
    elPnlNet.textContent = formatINR(netProfit);
    elPnlNet.style.color = netProfit >= 0 ? '#16A34A' : '#DC2626';

    // Income Category Breakdown
    const incContainer = document.getElementById('pnl-income-bars-container');
    const incMap = data.incomeByCategory || {};
    const incEntries = Object.entries(incMap);

    if (incEntries.length === 0) {
      incContainer.innerHTML = `
        <div class="finance-empty-state" style="padding: 24px;">
          <i class="fa-solid fa-hand-holding-dollar finance-empty-state-icon" style="font-size: 2rem;"></i>
          <h4>No income recorded this month</h4>
          <p>Sales revenue and farm receipts will appear here once transactions occur.</p>
        </div>
      `;
    } else {
      const maxInc = Math.max(...incEntries.map(e => e[1]), 1);
      incContainer.innerHTML = incEntries.map(([cat, val]) => {
        const pct = Math.round((val / (totalIncome || 1)) * 100);
        const barWidth = Math.min(100, Math.round((val / maxInc) * 100));
        return `
          <div class="pnl-bar-row">
            <div class="pnl-bar-header">
              <span style="color: #334155;">${cat.replace(/_/g, ' ')}</span>
              <span style="color: #16A34A;">${formatINR(val)} (${pct}%)</span>
            </div>
            <div class="pnl-track">
              <div class="pnl-fill-income" style="width: ${barWidth}%;"></div>
            </div>
          </div>
        `;
      }).join('');
    }

    // Expense Category Breakdown
    const expContainer = document.getElementById('pnl-expense-bars-container');
    const expMap = data.expenseByCategory || data.expensesByCategory || {};
    const expEntries = Object.entries(expMap);

    if (expEntries.length === 0) {
      expContainer.innerHTML = `
        <div class="finance-empty-state" style="padding: 24px;">
          <i class="fa-solid fa-receipt finance-empty-state-icon" style="font-size: 2rem;"></i>
          <h4>No expenses recorded this month</h4>
          <p>Recorded operating expenses will be catalogued here with percentage breakdown.</p>
        </div>
      `;
    } else {
      const maxExp = Math.max(...expEntries.map(e => e[1]), 1);
      expContainer.innerHTML = expEntries.map(([cat, val]) => {
        const pct = Math.round((val / (totalExpenses || 1)) * 100);
        const barWidth = Math.min(100, Math.round((val / maxExp) * 100));
        return `
          <div class="pnl-bar-row">
            <div class="pnl-bar-header">
              <span style="color: #334155;">${cat.replace(/_/g, ' ')}</span>
              <span style="color: #DC2626;">${formatINR(val)} (${pct}%)</span>
            </div>
            <div class="pnl-track">
              <div class="pnl-fill-expense" style="width: ${barWidth}%;"></div>
            </div>
          </div>
        `;
      }).join('');
    }
  } catch (err) {
    console.error('Failed to render P&L:', err);
  }
}

// 8. Render Cash Flow Overview (Requirement 10)
async function renderCashFlow(period = state.cashFlowPeriod) {
  try {
    const data = await getFinanceReport(period);

    const inflows = data.monthlyIncome !== undefined ? data.monthlyIncome : (data.totalIncome || 0);
    const outflows = data.monthlyExpense !== undefined ? data.monthlyExpense : (data.totalExpense !== undefined ? data.totalExpense : (data.totalExpenses || 0));
    const netChange = inflows - outflows;
    const closingBalance = data.cashBalance || 0;
    const openingBalance = closingBalance - netChange;

    document.getElementById('cf-opening-balance').textContent = formatINR(openingBalance);
    document.getElementById('cf-inflows').textContent = formatINR(inflows);
    document.getElementById('cf-outflows').textContent = formatINR(outflows);
    document.getElementById('cf-closing-balance').textContent = formatINR(closingBalance);

    // Ledger Accounts Table
    const tbody = document.getElementById('cf-accounts-tbody');
    if (tbody) {
      if (state.accounts.length === 0) {
        tbody.innerHTML = `<tr><td colspan="6" style="text-align: center; padding: 20px; color: #64748B;">No ledger accounts configured yet.</td></tr>`;
      } else {
        tbody.innerHTML = state.accounts.map(acc => `
          <tr style="border-bottom: 1px solid var(--neutral-light-gray);">
            <td style="padding: 10px 14px; font-weight: 700; font-family: monospace;">${acc.accountCode}</td>
            <td style="padding: 10px 14px; font-weight: 600; color: #1E293B;">${acc.accountName}</td>
            <td style="padding: 10px 14px;"><span style="font-size: 0.72rem; padding: 2px 8px; border-radius: 10px; background: #F1F5F9; color: #475569;">${acc.accountType}</span></td>
            <td style="padding: 10px 14px; color: #64748B;">${formatINR(acc.openingBalance || 0)}</td>
            <td style="padding: 10px 14px; font-weight: 700; color: ${(acc.currentBalance || 0) >= 0 ? '#16A34A' : '#DC2626'};">${formatINR(acc.currentBalance || 0)}</td>
            <td style="padding: 10px 14px;"><span style="font-size: 0.72rem; padding: 2px 8px; border-radius: 10px; background: ${acc.active ? 'rgba(22,163,74,0.1)' : '#FEE2E2'}; color: ${acc.active ? '#15803D' : '#991B1B'};">${acc.active ? 'ACTIVE' : 'INACTIVE'}</span></td>
          </tr>
        `).join('');
      }
    }
  } catch (err) {
    console.error('Failed to render cash flow:', err);
  }
}

// 9. Render Expense Breakdown (Requirement 11)
async function renderExpenseBreakdown() {
  const tbody = document.getElementById('expense-breakdown-tbody');
  if (!tbody) return;

  try {
    const data = await getFinanceReport('this_month');
    const expMap = data.expenseByCategory || data.expensesByCategory || {};
    const entries = Object.entries(expMap);
    const totalExpenses = data.monthlyExpense !== undefined ? data.monthlyExpense : (data.totalExpense !== undefined ? data.totalExpense : (data.totalExpenses || 0));

    if (entries.length === 0 || totalExpenses === 0) {
      tbody.innerHTML = `
        <tr>
          <td colspan="4">
            <div class="finance-empty-state">
              <i class="fa-solid fa-chart-pie finance-empty-state-icon"></i>
              <h4>No expense transactions yet</h4>
              <p>Record your first farm expense to start tracking and analyzing costs.</p>
              <button class="btn btn-primary" onclick="window.financeApp?.openRecordExpense?.() || document.getElementById('btn-open-record-expense')?.click()" style="background: #DC2626; border-color: #DC2626;"><i class="fa-solid fa-plus"></i> Record Farm Expense</button>
            </div>
          </td>
        </tr>
      `;
      return;
    }

    // Sort by amount descending
    entries.sort((a, b) => b[1] - a[1]);

    tbody.innerHTML = entries.map(([category, amount]) => {
      const pct = totalExpenses > 0 ? ((amount / totalExpenses) * 100).toFixed(1) : 0;
      return `
        <tr style="border-bottom: 1px solid var(--neutral-light-gray);">
          <td style="padding: 12px 16px; font-weight: 600; color: #1E293B;">${category.replace(/_/g, ' ')}</td>
          <td style="padding: 12px 16px; font-weight: 700; color: #DC2626;">${formatINR(amount)}</td>
          <td style="padding: 12px 16px; font-weight: 700; color: #475569;">${pct}%</td>
          <td style="padding: 12px 16px; width: 35%;">
            <div class="pnl-track" style="height: 8px;">
              <div class="pnl-fill-expense" style="width: ${pct}%;"></div>
            </div>
          </td>
        </tr>
      `;
    }).join('');
  } catch (err) {
    console.error('Failed to render expense breakdown:', err);
  }
}


// 10. Load Payment Tracking (Requirement 12)
async function loadPaymentTracking() {
  const custTbody = document.getElementById('pt-customers-tbody');
  const suppTbody = document.getElementById('pt-suppliers-tbody');

  try {
    const [salesRes, feedRes] = await Promise.all([
      Api.get(`sales-orders?page=0&size=50&farmId=${getCurrentFarmId()}`).catch(() => ({ data: { content: [] } })),
      Api.get(`feed-purchases?page=0&size=50&farmId=${getCurrentFarmId()}`).catch(() => ({ data: { content: [] } }))
    ]);

    const sales = (salesRes && salesRes.data && salesRes.data.content) ? salesRes.data.content : [];
    const purchases = (feedRes && feedRes.data && feedRes.data.content) ? feedRes.data.content : [];

    // Aggregate Customer Receivables
    const customerMap = {};
    let paidAmount = 0;
    let pendingAmount = 0;
    let paidCount = 0;
    let pendingCount = 0;

    sales.forEach(s => {
      const custName = s.customerName || (s.customer ? s.customer.name : 'Unknown Customer');
      if (!customerMap[custName]) {
        customerMap[custName] = {
          name: custName,
          phone: s.customerPhone || '—',
          totalAmount: 0,
          amountPaid: 0,
          outstandingDue: 0,
          status: s.paymentStatus || 'PENDING',
          lastDate: s.orderDate
        };
      }
      const total = Number(s.totalAmount || 0);
      const paid = Number(s.amountPaid || (s.paymentStatus === 'PAID' ? total : 0));
      const due = Math.max(0, total - paid);

      customerMap[custName].totalAmount += total;
      customerMap[custName].amountPaid += paid;
      customerMap[custName].outstandingDue += due;

      if (due > 0) {
        pendingAmount += due;
        pendingCount++;
      } else {
        paidAmount += total;
        paidCount++;
      }
    });

    // Update KPI Cards in Payment Tracking
    document.getElementById('pt-paid-amount').textContent = formatINR(paidAmount);
    document.getElementById('pt-paid-count').textContent = `${paidCount} orders settled`;
    document.getElementById('pt-pending-amount').textContent = formatINR(pendingAmount);
    document.getElementById('pt-pending-count').textContent = `${pendingCount} orders awaiting payment`;
    document.getElementById('pt-parties-count').textContent = Object.keys(customerMap).length + purchases.length;

    // Render Customer Receivables Table
    const custList = Object.values(customerMap);
    if (custList.length === 0) {
      custTbody.innerHTML = `<tr><td colspan="7" style="text-align: center; padding: 24px; color: #64748B;">No customer receivable records found. Orders from Sales Management will appear here.</td></tr>`;
    } else {
      custTbody.innerHTML = custList.map(c => `
        <tr style="border-bottom: 1px solid var(--neutral-light-gray);">
          <td style="padding: 10px 14px; font-weight: 700; color: #1E293B;">${c.name}</td>
          <td style="padding: 10px 14px; color: #64748B;">${c.phone}</td>
          <td style="padding: 10px 14px; font-weight: 600;">${formatINR(c.totalAmount)}</td>
          <td style="padding: 10px 14px; color: #16A34A; font-weight: 600;">${formatINR(c.amountPaid)}</td>
          <td style="padding: 10px 14px; font-weight: 700; color: ${c.outstandingDue > 0 ? '#DC2626' : '#64748B'};">${formatINR(c.outstandingDue)}</td>
          <td style="padding: 10px 14px;">
            <span style="font-size: 0.72rem; padding: 2px 8px; border-radius: 12px; background: ${c.outstandingDue === 0 ? 'rgba(22,163,74,0.1)' : 'rgba(245,158,11,0.1)'}; color: ${c.outstandingDue === 0 ? '#15803D' : '#B45309'}; font-weight: 700;">
              ${c.outstandingDue === 0 ? 'PAID' : 'OUTSTANDING'}
            </span>
          </td>
          <td style="padding: 10px 14px; color: #64748B; font-size: 0.8rem;">${formatDate(c.lastDate)}</td>
        </tr>
      `).join('');
    }

    // Render Supplier Payables Table
    if (purchases.length === 0) {
      suppTbody.innerHTML = `<tr><td colspan="7" style="text-align: center; padding: 24px; color: #64748B;">No supplier payable records found. Recorded feed purchases will appear here.</td></tr>`;
    } else {
      suppTbody.innerHTML = purchases.map(p => {
        const total = Number(p.totalCost || p.cost || 0);
        const paid = Number(p.amountPaid || (p.paymentStatus === 'PAID' ? total : 0));
        const due = Math.max(0, total - paid);
        return `
          <tr style="border-bottom: 1px solid var(--neutral-light-gray);">
            <td style="padding: 10px 14px; font-weight: 700; color: #1E293B;">${p.supplierName || 'Agro Feeds Supply'}</td>
            <td style="padding: 10px 14px; color: #64748B;">${p.feedItemName || 'Poultry Feed'}</td>
            <td style="padding: 10px 14px; font-weight: 600;">${formatINR(total)}</td>
            <td style="padding: 10px 14px; color: #16A34A; font-weight: 600;">${formatINR(paid)}</td>
            <td style="padding: 10px 14px; font-weight: 700; color: ${due > 0 ? '#DC2626' : '#64748B'};">${formatINR(due)}</td>
            <td style="padding: 10px 14px;">
              <span style="font-size: 0.72rem; padding: 2px 8px; border-radius: 12px; background: ${due === 0 ? 'rgba(22,163,74,0.1)' : 'rgba(220,38,38,0.1)'}; color: ${due === 0 ? '#15803D' : '#DC2626'}; font-weight: 700;">
                ${due === 0 ? 'PAID' : 'UNPAID'}
              </span>
            </td>
            <td style="padding: 10px 14px; color: #64748B; font-size: 0.8rem;">${formatDate(p.purchaseDate)}</td>
          </tr>
        `;
      }).join('');
    }
  } catch (err) {
    console.error('Failed to load payment tracking:', err);
  }
}

// 11. Financial Reports Quick Generate & Preview (Requirement 13)
function initFinancialReports() {
  document.querySelectorAll('.btn-quick-report').forEach(btn => {
    btn.addEventListener('click', () => {
      const type = btn.getAttribute('data-type');
      generateStatementPreview(type);
    });
  });

  document.getElementById('btn-preview-csv')?.addEventListener('click', () => {
    exportCurrentReportCSV();
  });

  document.getElementById('btn-preview-print')?.addEventListener('click', () => {
    window.print();
  });

  // Modal Export Trigger
  document.getElementById('btn-trigger-export')?.addEventListener('click', () => {
    const type = document.getElementById('export-report-type').value;
    const format = document.getElementById('export-format').value;
    ModalManager.close('modal-export-report');

    if (format === 'csv') {
      exportCurrentReportCSV(type);
    } else if (format === 'print' || format === 'pdf') {
      generateStatementPreview(type);
      window.print();
    }
  });
}

function generateStatementPreview(type) {
  const previewBox = document.getElementById('financial-report-preview');
  const previewTitle = document.getElementById('preview-report-title');
  const previewContent = document.getElementById('preview-report-content');
  if (!previewBox || !previewContent) return;

  previewBox.style.display = 'block';
  previewBox.scrollIntoView({ behavior: 'smooth' });

  const now = new Date().toLocaleString('en-IN');
  let text = `SMARTPOULTRY FARM MANAGEMENT SYSTEM\nFINANCIAL ACCOUNTING STATEMENT AUDIT REPORT\nGenerated: ${now}\n------------------------------------------------------------\n`;

  if (type === 'income') {
    previewTitle.innerHTML = `<i class="fa-solid fa-arrow-trend-up" style="color: #16A34A;"></i> Income Statement Statement`;
    text += `STATEMENT OF REVENUE & FARM RECEIPTS\n\n`;
    text += `Total Monthly Income Recognized: ${document.getElementById('kpi-monthly-income').textContent}\n`;
    text += `Today's Receipts:               ${document.getElementById('kpi-today-income').textContent}\n\n`;
    text += `Breakdown of Revenue by Category:\n`;
    if (state.financeReport && state.financeReport.incomeByCategory) {
      Object.entries(state.financeReport.incomeByCategory).forEach(([k, v]) => {
        text += `  • ${k.padEnd(25)} : ${formatINR(v)}\n`;
      });
    } else {
      text += `  No categorized receipts found for this period.\n`;
    }
  } else if (type === 'expense') {
    previewTitle.innerHTML = `<i class="fa-solid fa-receipt" style="color: #DC2626;"></i> Expense Audit Statement`;
    text += `STATEMENT OF OPERATING EXPENDITURES\n\n`;
    text += `Total Monthly Expenses:         ${document.getElementById('kpi-monthly-expenses').textContent}\n`;
    text += `Today's Expenses:               ${document.getElementById('kpi-today-expenses').textContent}\n\n`;
    text += `Breakdown of Expenses by Activity:\n`;
    const expMap = state.financeReport ? (state.financeReport.expenseByCategory || state.financeReport.expensesByCategory || {}) : {};
    const expEntries = Object.entries(expMap);
    if (expEntries.length > 0) {
      expEntries.forEach(([k, v]) => {
        text += `  • ${k.padEnd(25)} : ${formatINR(v)}\n`;
      });
    } else {
      text += `  No categorized expenses found for this period.\n`;
    }
  } else if (type === 'pnl') {
    previewTitle.innerHTML = `<i class="fa-solid fa-scale-balanced" style="color: #2563EB;"></i> Profit & Loss Statement`;
    text += `PROFIT AND LOSS AUDIT REPORT\n\n`;
    text += `Gross Farm Income:              ${document.getElementById('pnl-total-income').textContent}\n`;
    text += `Total Operating Expenses:       ${document.getElementById('pnl-total-expenses').textContent}\n`;
    text += `============================================================\n`;
    text += `NET PROFIT / (LOSS):            ${document.getElementById('pnl-net-profit').textContent}\n`;
  } else if (type === 'cashflow') {
    previewTitle.innerHTML = `<i class="fa-solid fa-money-bill-transfer" style="color: #D97706;"></i> Cash Flow Statement`;
    text += `STATEMENT OF CASH FLOWS & LIQUIDITY\n\n`;
    text += `Opening Cash Balance:           ${document.getElementById('cf-opening-balance').textContent}\n`;
    text += `+ Cash Inflows:                 ${document.getElementById('cf-inflows').textContent}\n`;
    text += `− Cash Outflows:                ${document.getElementById('cf-outflows').textContent}\n`;
    text += `============================================================\n`;
    text += `Closing Cash Balance:           ${document.getElementById('cf-closing-balance').textContent}\n`;
  } else {
    previewTitle.innerHTML = `<i class="fa-solid fa-book" style="color: #0F172A;"></i> General Ledger Audit Registry`;
    text += `TRANSACTIONAL LEDGER EXTRACT (${state.transactions.length} active transactions)\n\n`;
    text += `DATE       | REFERENCE  | TYPE     | AMOUNT        | PARTY\n`;
    text += `-----------+------------+----------+---------------+-------------------\n`;
    state.transactions.forEach(t => {
      const d = formatDate(t.transactionDate).padEnd(10);
      const code = (t.transactionCode || ('TXN-' + t.id)).padEnd(10);
      const typ = t.transactionType.padEnd(8);
      const amt = formatINR(t.amount).padEnd(13);
      text += `${d} | ${code} | ${typ} | ${amt} | ${t.remarks || '—'}\n`;
    });
  }

  text += `\n------------------------------------------------------------\nEnd of Official Statement. Authenticated by SmartPoultry ERP.`;
  previewContent.textContent = text;
}

function exportCurrentReportCSV(type = 'ledger') {
  let csv = [];
  if (type === 'ledger') {
    csv.push(['Date', 'Reference', 'Type', 'Category', 'Amount', 'Payment Method', 'Party', 'Description']);
    state.transactions.forEach(t => {
      csv.push([
        t.transactionDate,
        t.transactionCode || ('TXN-' + t.id),
        t.transactionType,
        t.incomeCategoryName || t.expenseCategoryName || '',
        t.amount,
        t.paymentMethod || 'CASH',
        t.remarks || '',
        `"${(t.description || '').replace(/"/g, '""')}"`
      ]);
    });
  } else {
    csv.push(['Metric', 'Value']);
    csv.push(['Monthly Income', document.getElementById('kpi-monthly-income').textContent]);
    csv.push(['Monthly Expenses', document.getElementById('kpi-monthly-expenses').textContent]);
    csv.push(['Net Profit', document.getElementById('kpi-net-profit').textContent]);
    csv.push(['Cash Balance', document.getElementById('kpi-cash-balance').textContent]);
  }

  const csvContent = "data:text/csv;charset=utf-8," + csv.map(e => e.join(",")).join("\n");
  const encodedUri = encodeURI(csvContent);
  const link = document.createElement("a");
  link.setAttribute("href", encodedUri);
  link.setAttribute("download", `SmartPoultry_Finance_${type}_${new Date().toISOString().slice(0, 10)}.csv`);
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
}

// 12. Ledger Filter Events
function initLedgerFilters() {
  document.getElementById('ledger-search-input')?.addEventListener('input', (e) => {
    state.filters.search = e.target.value;
    renderLedgerTable();
  });

  document.getElementById('filter-ledger-type')?.addEventListener('change', (e) => {
    state.filters.type = e.target.value;
    state.page = 0;
    loadLedgerBook();
  });

  document.getElementById('filter-ledger-category')?.addEventListener('change', (e) => {
    state.filters.category = e.target.value;
    state.page = 0;
    loadLedgerBook();
  });

  document.getElementById('filter-ledger-payment')?.addEventListener('change', (e) => {
    state.filters.paymentMethod = e.target.value;
    state.page = 0;
    loadLedgerBook();
  });

  document.getElementById('filter-ledger-start')?.addEventListener('change', (e) => {
    state.filters.startDate = e.target.value;
    state.page = 0;
    loadLedgerBook();
  });

  document.getElementById('filter-ledger-end')?.addEventListener('change', (e) => {
    state.filters.endDate = e.target.value;
    state.page = 0;
    loadLedgerBook();
  });

  document.getElementById('btn-reset-ledger-filters')?.addEventListener('click', () => {
    state.filters.type = 'all';
    state.filters.category = 'all';
    state.filters.paymentMethod = 'all';
    state.filters.search = '';
    state.filters.startDate = '';
    state.filters.endDate = '';
    state.page = 0;

    document.getElementById('ledger-search-input').value = '';
    document.getElementById('filter-ledger-type').value = 'all';
    document.getElementById('filter-ledger-category').value = 'all';
    document.getElementById('filter-ledger-payment').value = 'all';
    document.getElementById('filter-ledger-start').value = '';
    document.getElementById('filter-ledger-end').value = '';

    loadLedgerBook();
  });

  document.getElementById('btn-ledger-prev')?.addEventListener('click', () => {
    if (state.page > 0) {
      state.page--;
      loadLedgerBook();
    }
  });

  document.getElementById('btn-ledger-next')?.addEventListener('click', () => {
    if (state.page < state.totalPages - 1) {
      state.page++;
      loadLedgerBook();
    }
  });

  // Export buttons in Ledger toolbar
  document.getElementById('btn-export-ledger-csv')?.addEventListener('click', () => {
    exportCurrentReportCSV('ledger');
  });
  document.getElementById('btn-export-ledger-pdf')?.addEventListener('click', () => {
    generateStatementPreview('ledger');
    window.print();
  });
  document.getElementById('btn-print-ledger')?.addEventListener('click', () => {
    window.print();
  });

  // Cash flow period filter buttons
  document.querySelectorAll('.btn-period-filter').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('.btn-period-filter').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      state.cashFlowPeriod = btn.getAttribute('data-period');
      renderCashFlow(state.cashFlowPeriod);
    });
  });
}

let isInitialized = false;

function init() {
  if (isInitialized) return;
  isInitialized = true;

  document.body?.classList.add('page-loaded');

  // Sync farm name in nav
  const activeFarm = localStorage.getItem('poultry_active_farm');
  if (activeFarm) {
    const el = document.getElementById('active-farm-display-name');
    if (el) el.textContent = activeFarm;
  }

  // Sidebar toggle
  const sidebarToggle = document.getElementById('sidebar-collapse-toggle');
  if (sidebarToggle) {
    sidebarToggle.addEventListener('click', () => {
      const sidebar = document.getElementById('finance-sidebar');
      if (sidebar) sidebar.classList.toggle('collapsed');
    });
  }

  initModalListeners();
  initSubTabs();
  initRecordIncomeForm();
  initRecordExpenseForm();
  initLedgerFilters();
  initFinancialReports();

  // Farm switch listeners
  window.addEventListener('storage', (e) => {
    if (e.key === 'poultry_active_farm_id') {
      refreshFinanceForFarm();
    }
  });
  window.addEventListener('farmChanged', (e) => {
    refreshFinanceForFarm(e.detail?.farmId);
  });

  // Real-time Master-Data synchronization
  const currentFarm = getCurrentFarmId();
  masterDataService.initRealTimeSync(currentFarm);
  masterDataService.syncPaymentMethods(currentFarm);
  window.addEventListener('smartpoultry:masterdata-updated', (e) => {
    masterDataService.syncPaymentMethods(e.detail?.farmId || getCurrentFarmId());
    loadCategoriesAndAccounts();
  });

  // Load Initial Data
  loadFinanceKPIs();
  loadCategoriesAndAccounts();
  loadLedgerBook();
}

export async function refreshFinanceForFarm(farmId) {
  if (farmId) {
    localStorage.setItem('poultry_active_farm_id', String(farmId));
  }
  const activeFarm = localStorage.getItem('poultry_active_farm');
  if (activeFarm) {
    const el = document.getElementById('active-farm-display-name');
    if (el) el.textContent = activeFarm;
  }
  invalidateFinanceReportCache();
  state.page = 0;
  await Promise.all([
    loadFinanceKPIs(true),
    loadCategoriesAndAccounts(),
    loadLedgerBook()
  ]);
  if (state.activeTab === 'pnl') renderProfitAndLoss();
  if (state.activeTab === 'cashflow') renderCashFlow(state.cashFlowPeriod);
  if (state.activeTab === 'expense-breakdown') renderExpenseBreakdown();
  if (state.activeTab === 'payments') loadPaymentTracking();
}

if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', init);
} else {
  init();
}

