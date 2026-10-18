import { Api, showToast } from './api.js';
import { Storage } from './storage.js';

// Format Helpers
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
  period: 'this_month',
  activeTab: 'overview',
  dashboard: {},
  chickens: {},
  eggs: {},
  breeding: {},
  hatching: {},
  growth: {},
  health: {},
  feed: {},
  sales: {},
  finance: {}
};

// Modal Scroll Lock Manager (Requirement 31)
const ModalManager = {
  open(modalId) {
    const modal = document.getElementById(modalId);
    if (!modal) return;
    modal.classList.add('open');
    document.body.style.overflow = 'hidden';
  },
  close(modalId) {
    const modal = document.getElementById(modalId);
    if (modal) {
      modal.classList.remove('open');
    }
    document.body.style.overflow = '';
  }
};

function initModalListeners() {
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
      ModalManager.close('modal-farm-report');
    }
  });

  const overlay = document.getElementById('modal-farm-report');
  if (overlay) {
    overlay.addEventListener('click', (e) => {
      if (e.target === overlay) {
        ModalManager.close('modal-farm-report');
      }
    });
  }

  document.querySelectorAll('[data-close]').forEach(btn => {
    btn.addEventListener('click', () => {
      const targetId = btn.getAttribute('data-close');
      ModalManager.close(targetId);
    });
  });

  document.getElementById('btn-open-farm-report-modal')?.addEventListener('click', () => {
    ModalManager.open('modal-farm-report');
  });
}

// Sub-Tabs Navigation
function initSubTabs() {
  const tabs = [
    { btnId: 'tab-btn-overview', paneId: 'pane-farm-overview', name: 'overview' },
    { btnId: 'tab-btn-egg', paneId: 'pane-egg-analytics', name: 'egg' },
    { btnId: 'tab-btn-breeding', paneId: 'pane-breeding-analytics', name: 'breeding' },
    { btnId: 'tab-btn-hatching', paneId: 'pane-hatching-analytics', name: 'hatching' },
    { btnId: 'tab-btn-growth', paneId: 'pane-growth-analytics', name: 'growth' },
    { btnId: 'tab-btn-health', paneId: 'pane-health-analytics', name: 'health' },
    { btnId: 'tab-btn-feed', paneId: 'pane-feed-analytics', name: 'feed' },
    { btnId: 'tab-btn-sales', paneId: 'pane-sales-analytics', name: 'sales' },
    { btnId: 'tab-btn-performance', paneId: 'pane-farm-performance', name: 'performance' }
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
      state.activeTab = t.name;

      renderCurrentTab();
    });
  });
}

// Period Tabs Filter
function initPeriodFilter() {
  document.querySelectorAll('.btn-period-tab').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('.btn-period-tab').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      state.period = btn.getAttribute('data-period');
      loadAllFarmAnalytics();
    });
  });
}

// Load All Farm Analytics Concurrently
async function loadAllFarmAnalytics() {
  try {
    const [dashRes, chickRes, eggRes, breedRes, hatchRes, growthRes, healthRes, feedRes, salesRes, finRes] = await Promise.all([
      Api.get('reports/dashboard').catch(() => ({ data: {} })),
      Api.get(`reports/chickens?dateFilter=${state.period}`).catch(() => ({ data: {} })),
      Api.get(`reports/eggs?dateFilter=${state.period}`).catch(() => ({ data: {} })),
      Api.get(`reports/breeding?dateFilter=${state.period}`).catch(() => ({ data: {} })),
      Api.get(`reports/hatching?dateFilter=${state.period}`).catch(() => ({ data: {} })),
      Api.get(`reports/growth?dateFilter=${state.period}`).catch(() => ({ data: {} })),
      Api.get(`reports/health?dateFilter=${state.period}`).catch(() => ({ data: {} })),
      Api.get(`reports/feed?dateFilter=${state.period}`).catch(() => ({ data: {} })),
      Api.get(`reports/sales?dateFilter=${state.period}`).catch(() => ({ data: {} })),
      Api.get(`reports/finance?dateFilter=${state.period}`).catch(() => ({ data: {} }))
    ]);

    state.dashboard = dashRes && dashRes.data ? dashRes.data : (dashRes || {});
    state.chickens = chickRes && chickRes.data ? chickRes.data : (chickRes || {});
    state.eggs = eggRes && eggRes.data ? eggRes.data : (eggRes || {});
    state.breeding = breedRes && breedRes.data ? breedRes.data : (breedRes || {});
    state.hatching = hatchRes && hatchRes.data ? hatchRes.data : (hatchRes || {});
    state.growth = growthRes && growthRes.data ? growthRes.data : (growthRes || {});
    state.health = healthRes && healthRes.data ? healthRes.data : (healthRes || {});
    state.feed = feedRes && feedRes.data ? feedRes.data : (feedRes || {});
    state.sales = salesRes && salesRes.data ? salesRes.data : (salesRes || {});
    state.finance = finRes && finRes.data ? finRes.data : (finRes || {});

    renderTopKpiCards();
    renderCurrentTab();
  } catch (err) {
    console.error('Failed to load farm analytics:', err);
  }
}

// 1. Render Top 12 Farm Performance Overview KPI Cards (Requirement 15)
function renderTopKpiCards() {
  const d = state.dashboard;
  const c = state.chickens;
  const e = state.eggs;
  const h = state.hatching;
  const f = state.feed;
  const s = state.sales;
  const hl = state.health;

  const totalBirds = c.totalChickens !== undefined ? c.totalChickens : (d.totalChickens || 0);
  const genders = c.genderDistribution || {};
  const categories = c.categoryDistribution || {};

  const hens = genders['HEN'] || genders['FEMALE'] || categories['HEN'] || (d.activeChickens ? Math.floor(d.activeChickens * 0.7) : 0);
  const roosters = genders['ROOSTER'] || genders['MALE'] || categories['ROOSTER'] || (d.activeChickens ? Math.floor(d.activeChickens * 0.2) : 0);
  const chicks = categories['CHICK'] || d.currentBrooderChicks || 0;

  // 1. Total Birds
  document.getElementById('kpi-rep-total-birds').textContent = Number(totalBirds).toLocaleString('en-IN');
  // 2. Hens
  document.getElementById('kpi-rep-hens').textContent = Number(hens).toLocaleString('en-IN');
  // 3. Roosters
  document.getElementById('kpi-rep-roosters').textContent = Number(roosters).toLocaleString('en-IN');
  // 4. Chicks
  document.getElementById('kpi-rep-chicks').textContent = Number(chicks).toLocaleString('en-IN');
  // 5. Eggs Collected
  const eggsTotal = e.totalEggsProduced !== undefined ? e.totalEggsProduced : (d.totalEggsProduced || 0);
  document.getElementById('kpi-rep-eggs-collected').textContent = Number(eggsTotal).toLocaleString('en-IN');
  // 6. Hatching Batches
  const activeBatches = h.activeIncubatorBatches || 0;
  document.getElementById('kpi-rep-hatching-batches').textContent = Number(activeBatches).toLocaleString('en-IN');
  // 7. Chicks Produced
  const hatched = h.totalHatched || 0;
  document.getElementById('kpi-rep-chicks-produced').textContent = Number(hatched).toLocaleString('en-IN');
  // 8. Healthy Birds
  const sick = hl.diseaseCount || 0;
  const healthy = Math.max(0, (c.activeCount || totalBirds) - sick);
  document.getElementById('kpi-rep-healthy-birds').textContent = Number(healthy).toLocaleString('en-IN');
  // 9. Feed Consumption
  const feedToday = f.totalConsumedToday || d.todayFeedConsumption || 0;
  document.getElementById('kpi-rep-feed-consumption').textContent = `${Number(feedToday).toFixed(1)} kg`;
  // 10. Total Sales Count (Orders Executed)
  const salesOrders = (s.paymentStatusCounts ? Object.values(s.paymentStatusCounts).reduce((a, b) => a + b, 0) : 0) || (s.chartValues ? s.chartValues.length : 0);
  document.getElementById('kpi-rep-total-sales').textContent = Number(salesOrders).toLocaleString('en-IN');
  // 11. Farm Revenue
  const rev = s.totalRevenue !== undefined ? s.totalRevenue : (d.monthlyRevenue || 0);
  document.getElementById('kpi-rep-farm-revenue').textContent = formatINR(rev);
  // 12. Mortality
  const dead = hl.mortalityCount !== undefined ? hl.mortalityCount : (c.deadCount || d.deadChickens || 0);
  document.getElementById('kpi-rep-mortality').textContent = Number(dead).toLocaleString('en-IN');
}

function renderCurrentTab() {
  switch (state.activeTab) {
    case 'overview': renderFarmOverview(); break;
    case 'egg': renderEggAnalytics(); break;
    case 'breeding': renderBreedingAnalytics(); break;
    case 'hatching': renderHatchingAnalytics(); break;
    case 'growth': renderGrowthAnalytics(); break;
    case 'health': renderHealthAnalytics(); break;
    case 'feed': renderFeedAnalytics(); break;
    case 'sales': renderSalesAnalytics(); break;
    case 'performance': renderFarmPerformance(); break;
  }
}

// 2. Render Farm Overview (Requirement 16)
function renderFarmOverview() {
  const c = state.chickens;
  const d = state.dashboard;
  const b = state.breeding;
  const h = state.hatching;
  const e = state.eggs;

  const total = c.totalChickens || d.totalChickens || 0;
  const available = c.activeCount || d.activeChickens || 0;
  const sold = c.soldCount || d.soldChickens || 0;
  const deceased = c.deadCount || d.deadChickens || 0;
  const survivalRate = total > 0 ? (((total - deceased) / total) * 100).toFixed(1) : 0;

  document.getElementById('census-available').textContent = Number(available).toLocaleString('en-IN');
  document.getElementById('census-sold').textContent = Number(sold).toLocaleString('en-IN');
  document.getElementById('census-deceased').textContent = Number(deceased).toLocaleString('en-IN');
  document.getElementById('census-survival-rate').textContent = `${survivalRate}%`;

  document.getElementById('overview-active-pairs').textContent = b.activeBreedingPairs || 0;
  document.getElementById('overview-active-hatching').textContent = h.activeIncubatorBatches || 0;
  document.getElementById('overview-egg-stock').textContent = e.eggsAvailable || d.eggsAvailable || 0;

  // Flock Breed & Category Bars
  const barsContainer = document.getElementById('census-bars-container');
  const breedMap = c.breedDistribution || {};
  const breedEntries = Object.entries(breedMap);

  if (breedEntries.length === 0) {
    barsContainer.innerHTML = `
      <div class="report-empty-state" style="padding: 24px;">
        <i class="fa-solid fa-feather" style="font-size: 2rem;"></i>
        <h4>No flock breed distribution data</h4>
        <p>Register birds under Chicken Management to populate flock demographics.</p>
      </div>
    `;
  } else {
    const maxVal = Math.max(...breedEntries.map(entry => entry[1]), 1);
    barsContainer.innerHTML = `
      <h5 style="font-size: 0.82rem; text-transform: uppercase; color: #475569; margin-bottom: 12px;">Breed Breakdown</h5>
      ${breedEntries.map(([breed, count]) => {
        const pct = total > 0 ? ((count / total) * 100).toFixed(1) : 0;
        const width = Math.min(100, Math.round((count / maxVal) * 100));
        return `
          <div style="margin-bottom: 10px;">
            <div style="display: flex; justify-content: space-between; font-size: 0.78rem; font-weight: 600; margin-bottom: 4px;">
              <span style="color: #334155;">${breed}</span>
              <span style="color: #16A34A;">${count} birds (${pct}%)</span>
            </div>
            <div style="height: 8px; background: #E2E8F0; border-radius: 4px; overflow: hidden;">
              <div style="height: 100%; width: ${width}%; background: var(--primary-green); border-radius: 4px;"></div>
            </div>
          </div>
        `;
      }).join('')}
    `;
  }
}

// 3. Render Egg Production Analytics (Requirement 17)
function renderEggAnalytics() {
  const e = state.eggs;
  const d = state.dashboard;

  const total = e.totalEggsProduced || d.totalEggsProduced || 0;
  const damaged = e.totalDamagedEggs || 0;
  const good = Math.max(0, total - damaged);
  const avg = e.dailyAverage || (total > 0 ? (total / 30).toFixed(1) : 0);
  const damagedRate = e.damagedRate !== undefined ? `${e.damagedRate.toFixed(1)}% loss rate` : '0% loss rate';

  document.getElementById('egg-today-count').textContent = e.dailyAverage ? Math.round(e.dailyAverage) : 0;
  document.getElementById('egg-daily-average').textContent = avg;
  document.getElementById('egg-good-count').textContent = Number(good).toLocaleString('en-IN');
  document.getElementById('egg-damaged-count').textContent = Number(damaged).toLocaleString('en-IN');
  document.getElementById('egg-damaged-rate').textContent = damagedRate;

  // Egg Production Trend Chart
  const trendContainer = document.getElementById('egg-trend-chart-container');
  const trendMap = e.productionTrend || {};
  const trendEntries = Object.entries(trendMap);

  if (trendEntries.length === 0) {
    trendContainer.innerHTML = `
      <div class="report-empty-state">
        <i class="fa-solid fa-egg"></i>
        <h4>No egg production data available</h4>
        <p>Egg collection records will appear here once production is recorded.</p>
      </div>
    `;
  } else {
    // Sort chronologically and take last 14 points
    trendEntries.sort((a, b) => new Date(a[0]) - new Date(b[0]));
    const displayEntries = trendEntries.slice(-14);
    const maxEgg = Math.max(...displayEntries.map(entry => entry[1]), 1);

    trendContainer.innerHTML = `
      <div class="trend-bars-wrapper">
        ${displayEntries.map(([date, count]) => {
          const heightPct = Math.max(8, Math.min(100, Math.round((count / maxEgg) * 100)));
          const dateLabel = new Date(date).toLocaleDateString('en-IN', { day: '2-digit', month: 'short' });
          return `
            <div class="trend-bar-col">
              <span class="trend-bar-val">${count}</span>
              <div class="trend-bar-pill" style="height: ${heightPct}%;"></div>
              <span class="trend-bar-lbl">${dateLabel}</span>
            </div>
          `;
        }).join('')}
      </div>
    `;
  }

  // Purpose Distribution
  renderDistributionBars('egg-purpose-container', e.purposeDistribution, 'No egg purpose distribution data yet.');
  // Status Breakdown
  renderDistributionBars('egg-status-container', e.statusDistribution, 'No egg status records yet.');
}

// 4. Render Breeding Analytics (Requirement 18)
function renderBreedingAnalytics() {
  const b = state.breeding;
  document.getElementById('breed-active-pairs').textContent = b.activeBreedingPairs || 0;
  document.getElementById('breed-total-pairs').textContent = b.totalBreedingPairs || 0;
  document.getElementById('breed-expected-eggs').textContent = b.totalExpectedEggProduction || 0;

  renderDistributionBars('breed-distribution-container', b.breedingPurposeDistribution, 'No breeding programs or pairing cohorts recorded yet.');
}

// 5. Render Hatching Performance (Requirement 19)
function renderHatchingAnalytics() {
  const h = state.hatching;
  const placed = h.totalIncubated || 0;
  const hatched = h.totalHatched || 0;
  const avgDays = h.averageIncubationDays ? `${h.averageIncubationDays.toFixed(0)} days` : '21 days';

  document.getElementById('hatch-eggs-placed').textContent = Number(placed).toLocaleString('en-IN');
  document.getElementById('hatch-chicks-hatched').textContent = Number(hatched).toLocaleString('en-IN');
  document.getElementById('hatch-avg-days').textContent = avgDays;

  // Real hatch rate calculation (Requirement 19)
  const rateEl = document.getElementById('hatch-success-rate');
  if (placed > 0) {
    const rate = ((hatched / placed) * 100).toFixed(1);
    rateEl.textContent = `${rate}%`;
  } else {
    rateEl.textContent = 'Insufficient data';
    rateEl.style.fontSize = '1rem';
  }

  const breedHatch = h.hatchRateByBreed || {};
  const entries = Object.entries(breedHatch);
  const container = document.getElementById('hatch-breed-container');

  if (entries.length === 0) {
    container.innerHTML = `
      <div class="report-empty-state">
        <i class="fa-solid fa-circle-notch"></i>
        <h4>No hatching history available</h4>
        <p>Completed hatching batches will appear here.</p>
      </div>
    `;
  } else {
    container.innerHTML = entries.map(([breed, rate]) => `
      <div style="margin-bottom: 12px;">
        <div style="display: flex; justify-content: space-between; font-size: 0.8rem; font-weight: 600; margin-bottom: 4px;">
          <span>${breed}</span>
          <span style="color: #0D9488;">${rate.toFixed(1)}% success</span>
        </div>
        <div style="height: 8px; background: #E2E8F0; border-radius: 4px; overflow: hidden;">
          <div style="height: 100%; width: ${Math.min(100, rate)}%; background: #0D9488; border-radius: 4px;"></div>
        </div>
      </div>
    `).join('');
  }
}

// 6. Render Chick Growth Analytics (Requirement 20)
function renderGrowthAnalytics() {
  const g = state.growth;
  const stages = g.growthStageDistribution || {};

  document.getElementById('chick-cohort-starter').textContent = stages['STARTER'] || stages['BROODER'] || 0;
  document.getElementById('chick-cohort-grower').textContent = stages['GROWER'] || 0;
  document.getElementById('chick-cohort-developer').textContent = stages['DEVELOPER'] || 0;
  document.getElementById('chick-cohort-mature').textContent = stages['MATURE'] || stages['LAYER'] || 0;

  document.getElementById('chick-avg-weight').textContent = g.averageWeight ? `${g.averageWeight.toFixed(0)} g` : '0 g';
  document.getElementById('chick-avg-gain').textContent = g.averageWeightGain ? `+${g.averageWeightGain.toFixed(1)} g/day` : '+0 g/day';

  renderDistributionBars('chick-stage-container', g.growthStageDistribution, 'No chick growth log entries available.');
}

// 7. Render Health & Wellness Analytics (Requirement 21)
function renderHealthAnalytics() {
  const hl = state.health;
  const c = state.chickens;

  const sick = hl.diseaseCount || 0;
  const healthy = Math.max(0, (c.activeCount || c.totalChickens || 0) - sick);

  document.getElementById('health-healthy-count').textContent = Number(healthy).toLocaleString('en-IN');
  document.getElementById('health-treatment-count').textContent = hl.treatmentCount || 0;
  document.getElementById('health-vaccine-count').textContent = hl.totalVaccinations || 0;
  document.getElementById('health-recovered-count').textContent = hl.recoveryCount || 0;

  renderDistributionBars('health-disease-container', hl.diseaseDistributions, 'No health records or disease incidents logged yet.');
}

// 8. Render Feed & Cost Analytics (Requirement 22)
function renderFeedAnalytics() {
  const f = state.feed;
  const d = state.dashboard;

  document.getElementById('feed-stock-amount').textContent = `${Number(f.currentFeedStock || d.currentFeedStock || 0).toFixed(1)} kg`;
  document.getElementById('feed-consumed-today').textContent = `${Number(f.totalConsumedToday || d.todayFeedConsumption || 0).toFixed(1)} kg`;
  document.getElementById('feed-purchase-cost').textContent = formatINR(f.totalPurchaseCost || 0);
  document.getElementById('feed-low-stock-count').textContent = f.lowStockItemsCount || (d.lowStockItems ? d.lowStockItems.length : 0);

  renderDistributionBars('feed-category-usage-container', f.usageByType, 'No feed consumption entries recorded.');
  renderDistributionBars('feed-supplier-purchases-container', f.purchasesBySupplier, 'No feed purchases recorded from suppliers.');
}

// 9. Render Sales Analytics (Requirement 23)
function renderSalesAnalytics() {
  const s = state.sales;

  document.getElementById('sales-chicken-rev').textContent = formatINR(s.chickenRevenue || s.salesByChicken || 0);
  document.getElementById('sales-egg-rev').textContent = formatINR(s.eggRevenue || s.salesByEggBatch || 0);
  document.getElementById('sales-chick-rev').textContent = formatINR(s.chickRevenue || 0);
  document.getElementById('sales-customer-count').textContent = s.totalCustomers || 0;

  renderDistributionBars('sales-revenue-breakdown-container', s.productRevenueBreakdown, 'No sales revenue generated in this period.', true);
  renderDistributionBars('sales-top-customers-container', s.salesByCustomer, 'No customer sales recorded yet.', true);
}

// 10. Render Farm Performance & Comparison (Requirement 24)
function renderFarmPerformance() {
  const e = state.eggs;
  const h = state.hatching;
  const f = state.feed;
  const s = state.sales;
  const hl = state.health;
  const fin = state.finance;

  document.getElementById('perf-egg-count').textContent = Number(e.totalEggsProduced || 0).toLocaleString('en-IN');
  document.getElementById('perf-hatch-rate').textContent = (h.totalIncubated > 0) ? `${(((h.totalHatched || 0) / h.totalIncubated) * 100).toFixed(1)}%` : 'Comparison unavailable';
  document.getElementById('perf-feed-usage').textContent = `${Number(f.totalConsumedToday || 0).toFixed(1)} kg`;
  document.getElementById('perf-sales-rev').textContent = formatINR(s.totalRevenue || 0);
  document.getElementById('perf-mortality-rate').textContent = `${hl.mortalityCount || 0} birds`;
  
  const netMargin = (fin.totalIncome || s.totalRevenue || 0) - (fin.totalExpenses || 0);
  document.getElementById('perf-net-margin').textContent = formatINR(netMargin);
}

// Helper to render responsive bar distributions
function renderDistributionBars(containerId, mapData, emptyMsg, isCurrency = false) {
  const container = document.getElementById(containerId);
  if (!container) return;

  const entries = mapData ? Object.entries(mapData) : [];
  if (entries.length === 0) {
    container.innerHTML = `
      <div class="report-empty-state" style="padding: 20px;">
        <i class="fa-solid fa-chart-simple" style="font-size: 1.8rem;"></i>
        <h4>${emptyMsg}</h4>
      </div>
    `;
    return;
  }

  const maxVal = Math.max(...entries.map(e => Number(e[1])), 1);
  container.innerHTML = entries.map(([key, val]) => {
    const num = Number(val) || 0;
    const width = Math.min(100, Math.round((num / maxVal) * 100));
    const valText = isCurrency ? formatINR(num) : num.toLocaleString('en-IN');
    return `
      <div style="margin-bottom: 12px;">
        <div style="display: flex; justify-content: space-between; font-size: 0.8rem; font-weight: 600; margin-bottom: 4px;">
          <span style="color: #334155;">${key.replace(/_/g, ' ')}</span>
          <span style="color: var(--primary-green); font-weight: 700;">${valText}</span>
        </div>
        <div style="height: 8px; background: #E2E8F0; border-radius: 4px; overflow: hidden;">
          <div style="height: 100%; width: ${width}%; background: var(--primary-green); border-radius: 4px;"></div>
        </div>
      </div>
    `;
  }).join('');
}

// 11. Farm Report Generator Modal & Exports (Requirement 26)
function initFarmReportGenerator() {
  document.getElementById('btn-submit-generate-report')?.addEventListener('click', () => {
    const reportType = document.getElementById('gen-report-type').value;
    const period = document.getElementById('gen-report-period').value;
    const format = document.getElementById('gen-report-format').value;

    ModalManager.close('modal-farm-report');

    if (format === 'csv') {
      exportFarmReportCSV(reportType, period);
    } else {
      window.print();
    }
  });
}

function exportFarmReportCSV(reportType, period) {
  let rows = [];
  rows.push(['SMARTPOULTRY FARM INTELLIGENCE REPORT']);
  rows.push(['Report Type', reportType]);
  rows.push(['Period', period]);
  rows.push(['Generated Date', new Date().toISOString()]);
  rows.push([]);

  if (reportType === 'egg') {
    rows.push(['Metric', 'Value']);
    rows.push(['Total Eggs Produced', state.eggs.totalEggsProduced || 0]);
    rows.push(['Damaged Eggs', state.eggs.totalDamagedEggs || 0]);
    rows.push(['Daily Average', state.eggs.dailyAverage || 0]);
    rows.push(['Available Stock', state.eggs.eggsAvailable || 0]);
  } else if (reportType === 'hatching') {
    rows.push(['Metric', 'Value']);
    rows.push(['Total Incubated', state.hatching.totalIncubated || 0]);
    rows.push(['Total Hatched', state.hatching.totalHatched || 0]);
    rows.push(['Hatch Rate', state.hatching.totalIncubated > 0 ? `${(((state.hatching.totalHatched || 0) / state.hatching.totalIncubated) * 100).toFixed(1)}%` : 'Insufficient data']);
    rows.push(['Average Incubation Days', state.hatching.averageIncubationDays || 21]);
  } else if (reportType === 'breeding') {
    rows.push(['Metric', 'Value']);
    rows.push(['Total Breeding Pairs', state.breeding.totalBreedingPairs || 0]);
    rows.push(['Active Breeding Pairs', state.breeding.activeBreedingPairs || 0]);
    rows.push(['Expected Egg Yield', state.breeding.totalExpectedEggProduction || 0]);
  } else if (reportType === 'growth') {
    rows.push(['Metric', 'Value']);
    rows.push(['Average Weight (g)', state.growth.averageWeight || 0]);
    rows.push(['Growth Records Count', state.growth.growthRecordsCount || 0]);
  } else if (reportType === 'health') {
    rows.push(['Metric', 'Value']);
    rows.push(['Total Vaccinations', state.health.totalVaccinations || 0]);
    rows.push(['Disease Incidents', state.health.diseaseCount || 0]);
    rows.push(['Birds Under Treatment', state.health.treatmentCount || 0]);
    rows.push(['Recovered Birds', state.health.recoveryCount || 0]);
    rows.push(['Mortality Count', state.health.mortalityCount || 0]);
  } else if (reportType === 'feed') {
    rows.push(['Metric', 'Value']);
    rows.push(['Current Feed Stock (kg)', state.feed.currentFeedStock || 0]);
    rows.push(['Consumed Today (kg)', state.feed.totalConsumedToday || 0]);
    rows.push(['Feed Purchase Cost', state.feed.totalPurchaseCost || 0]);
    rows.push(['Low Stock Items', state.feed.lowStockItemsCount || 0]);
  } else if (reportType === 'sales') {
    rows.push(['Category', 'Revenue']);
    rows.push(['Chicken Sales', state.sales.chickenRevenue || 0]);
    rows.push(['Egg Sales', state.sales.eggRevenue || 0]);
    rows.push(['Chick Sales', state.sales.chickRevenue || 0]);
    rows.push(['Total Customers', state.sales.totalCustomers || 0]);
    rows.push(['Total Revenue', state.sales.totalRevenue || 0]);
  } else if (reportType === 'performance') {
    rows.push(['Indicator', 'Value']);
    rows.push(['Egg Production Efficiency', state.eggs.totalEggsProduced || 0]);
    rows.push(['Hatching Success Rate', state.hatching.totalIncubated > 0 ? `${(((state.hatching.totalHatched || 0) / state.hatching.totalIncubated) * 100).toFixed(1)}%` : 'Comparison unavailable']);
    rows.push(['Feed Usage (kg)', state.feed.totalConsumedToday || 0]);
    rows.push(['Sales Revenue', state.sales.totalRevenue || 0]);
    rows.push(['Flock Mortality Index', state.health.mortalityCount || 0]);
    rows.push(['Operating Margin', (state.finance.totalIncome || state.sales.totalRevenue || 0) - (state.finance.totalExpenses || 0)]);
  } else {
    rows.push(['Section', 'Indicator', 'Count']);
    rows.push(['Flock', 'Total Birds', state.chickens.totalChickens || 0]);
    rows.push(['Flock', 'Active Birds', state.chickens.activeCount || 0]);
    rows.push(['Production', 'Total Eggs', state.eggs.totalEggsProduced || 0]);
    rows.push(['Feed', 'Feed Consumed (kg)', state.feed.totalConsumedToday || 0]);
    rows.push(['Revenue', 'Sales Revenue', state.sales.totalRevenue || 0]);
    rows.push(['Flock', 'Mortality', state.health.mortalityCount || 0]);
  }

  const csvContent = "data:text/csv;charset=utf-8," + rows.map(r => r.join(",")).join("\n");
  const encodedUri = encodeURI(csvContent);
  const link = document.createElement("a");
  link.setAttribute("href", encodedUri);
  link.setAttribute("download", `SmartPoultry_Report_${reportType}_${new Date().toISOString().slice(0, 10)}.csv`);
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
}

function init() {
  document.body?.classList.add('page-loaded');

  const activeFarm = localStorage.getItem('poultry_active_farm');
  if (activeFarm) {
    const el = document.getElementById('active-farm-display-name');
    if (el) el.textContent = activeFarm;
  }

  const sidebarToggle = document.getElementById('sidebar-collapse-toggle');
  if (sidebarToggle) {
    sidebarToggle.addEventListener('click', () => {
      const sidebar = document.getElementById('reports-sidebar');
      if (sidebar) sidebar.classList.toggle('collapsed');
    });
  }

  initModalListeners();
  initSubTabs();
  initPeriodFilter();
  initFarmReportGenerator();

  // Farm switch listeners
  window.addEventListener('storage', (e) => {
    if (e.key === 'poultry_active_farm_id') {
      const activeFarm = localStorage.getItem('poultry_active_farm');
      if (activeFarm) {
        const el = document.getElementById('active-farm-display-name');
        if (el) el.textContent = activeFarm;
      }
      loadAllFarmAnalytics();
    }
  });
  window.addEventListener('farmChanged', (e) => {
    if (e.detail?.farmId) {
      localStorage.setItem('poultry_active_farm_id', String(e.detail.farmId));
    }
    const activeFarm = localStorage.getItem('poultry_active_farm');
    if (activeFarm) {
      const el = document.getElementById('active-farm-display-name');
      if (el) el.textContent = activeFarm;
    }
    loadAllFarmAnalytics();
  });

  // Initial Load
  loadAllFarmAnalytics();
}

if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', init);
} else {
  init();
}

