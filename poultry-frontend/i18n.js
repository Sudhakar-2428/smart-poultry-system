/**
 * SmartPoultry - Centralized Localization Engine (i18n)
 * Full support for English ('en') and Tamil ('ta').
 * Prepared architecture for Hindi ('hi') without incomplete bundles.
 */
(function(window) {
  'use strict';

  const STORAGE_KEY = 'smartpoultry_lang';
  let currentLang = localStorage.getItem(STORAGE_KEY) || 'en';

  const translations = {
    en: {
      nav: {
        dashboard: "Dashboard",
        flock: "Flock & Chickens",
        chickens: "Chickens",
        eggTracking: "Egg Tracking",
        eggCollection: "Egg Collection",
        eggLaying: "Egg Laying Stage",
        hatching: "Hatching & Incubation",
        brooder: "Brooder Care",
        chickGrowth: "Chick Growth",
        health: "Health & Vaccines",
        feed: "Feed Management",
        sales: "Sales & Orders",
        finance: "Finance & Accounts",
        reports: "Reports & Analytics",
        settings: "Farm Settings",
        notifications: "Notifications",
        history: "Audit History",
        logout: "Logout",
        alerts: "Alerts & Presets"
      },
      common: {
        save: "Save Changes",
        saving: "Saving...",
        cancel: "Cancel",
        delete: "Delete",
        edit: "Edit",
        add: "Add New",
        filter: "Filter",
        search: "Search...",
        export: "Export",
        back: "Back",
        actions: "Actions",
        status: "Status",
        active: "Active",
        pending: "Pending",
        completed: "Completed",
        escalated: "Escalated",
        resolved: "Resolved",
        loading: "Loading...",
        unsavedChanges: "You have unsaved changes",
        discardChanges: "Discard Changes",
        success: "Success",
        error: "Error",
        warning: "Warning",
        info: "Information",
        viewOnly: "View Only - Managed by Primary Owner"
      },
      settings: {
        title: "Farm Settings",
        subtitle: "Centralized configuration, operational thresholds, workers, and preferences.",
        farmProfile: {
          title: "Farm Profile & Master Data",
          desc: "Manage farm name, location, unique identifiers, and contact information."
        },
        workers: {
          title: "Worker Management & Access Control",
          desc: "Invite farm managers, operators, and assign role-based permissions.",
          addWorker: "Invite Worker",
          pendingNotice: "Worker remains PENDING until they complete secure registration via invitation link."
        },
        lifecycle: {
          title: "Biological Lifecycle & Feed Thresholds",
          desc: "Single source of truth for incubation, separation, breeding wait times, and gram requirements."
        },
        alerts: {
          title: "Alerts & UI Presets",
          desc: "Configure automated notification schedules, recipients, quiet hours, and personal presets."
        },
        dangerZone: {
          title: "Farm Governance & Danger Zone",
          desc: "Administrative actions, farm resets, and data maintenance tools."
        },
        saveSuccess: "Settings saved successfully to server.",
        saveFailed: "Failed to update settings. Please verify inputs."
      },
      alerts: {
        operationalTab: "Operational Alerts",
        healthFeedTab: "Health & Feed",
        governanceTab: "Governance & Sales",
        timingTab: "Channels & Timing",
        recipientsTab: "Recipients & Escalation",
        uiPresetTab: "Theme & Localization",

        eggCollection: {
          title: "Egg Collection Alerts",
          desc: "Automated daily collection reminders and missed collection cutoff escalations.",
          enabledLabel: "Enable Egg Collection Reminders",
          firstReminder: "First Daily Reminder Time",
          secondReminder: "Second Follow-up Reminder",
          missedEscalation: "Missed Collection Escalation Cutoff",
          eodEscalation: "End of Day Manager/Owner Cutoff"
        },
        hatching: {
          title: "Hatching & Incubation Alerts",
          desc: "21-day incubation cycle, Day-18 transfer alerts, overdue hatching warnings.",
          enabledLabel: "Enable Hatching Lifecycle Notifications"
        },
        chickGrowth: {
          title: "Chick Growth & Milestones",
          desc: "Chick separation eligibility (Day 35), gender identification, and adult transition.",
          enabledLabel: "Enable Chick Milestones & Separation Alerts"
        },
        breeding: {
          title: "Pairing & Breeding Alerts",
          desc: "Pairing start, egg laying eligibility, and minimum breeding age safeguards.",
          enabledLabel: "Enable Breeding & Laying Transition Alerts"
        },
        health: {
          title: "Health & Vaccination Alerts",
          desc: "Vaccination schedule due dates, medical treatments, and quarantine follow-ups.",
          enabledLabel: "Enable Health & Vaccination Alerts"
        },
        feed: {
          title: "Feed Inventory & Nutrition Alerts",
          desc: "Low stock notifications, critical minimum thresholds, and abnormal consumption alarms.",
          enabledLabel: "Enable Feed Stock Notifications",
          lowThreshold: "Low Feed Threshold (kg)",
          criticalThreshold: "Critical Minimum Feed (kg)"
        },
        workers: {
          title: "Worker & Permission Alerts",
          desc: "New invitations, completed registrations, role promotions, and security access changes.",
          enabledLabel: "Enable Worker Governance Notifications"
        },
        sales: {
          title: "Sales & Financial Invoices",
          desc: "Order confirmations, overdue receivables, and permissioned sale approval alerts.",
          enabledLabel: "Enable Sales & Revenue Alerts"
        },
        channels: {
          title: "Notification Delivery Channels",
          desc: "Configure delivery mediums across all system alerts.",
          inApp: "In-App Notification Center",
          email: "Automated Email Delivery",
          sms: "SMS / Mobile Text Alerts (Provider Dependent)"
        },
        quietHours: {
          title: "Quiet Hours & Do Not Disturb",
          desc: "Delay non-critical notifications during rest hours. Critical safety alerts bypass quiet hours.",
          enabledLabel: "Enable Quiet Hours",
          startTime: "Quiet Hours Start Time",
          endTime: "Quiet Hours End Time",
          timezone: "Farm Operational Timezone"
        },
        recipients: {
          title: "Notification Recipient Matrix",
          desc: "Select eligible farm member roles who receive automated dispatch.",
          workers: "Operational Workers",
          managers: "Farm Operations Managers",
          owner: "Primary Owner"
        },
        automation: {
          title: "Smart Escalation Matrix",
          desc: "Configure rules for unread notification escalation.",
          autoEscalateHours: "Auto-escalate unread notices after (hours)",
          escalationLevel: "Escalation Hierarchy Pattern"
        },
        theme: {
          title: "Theme Mode",
          desc: "Select visual appearance mode across all components.",
          light: "Standard Light Mode",
          dark: "High Contrast Dark Mode",
          system: "Follow Operating System (System Default)"
        },
        language: {
          title: "Display Language",
          desc: "Choose interface localization language.",
          en: "English (International)",
          ta: "Tamil (தமிழ்)"
        },
        formats: {
          title: "Date & Time Conventions",
          dateFormat: "Calendar Date Format",
          timeFormat: "Clock Format"
        }
      }
    },
    ta: {
      nav: {
        dashboard: "முகப்புப் பலகை",
        flock: "பண்ணை கோழிகள்",
        chickens: "கோழிகள்",
        eggTracking: "முட்டை கண்காணிப்பு",
        eggCollection: "முட்டை சேகரிப்பு",
        eggLaying: "முட்டையிடும் நிலை",
        hatching: "குஞ்சு பொரிப்பு & அடைகாத்தல்",
        brooder: "புரூடர் பராமரிப்பு",
        chickGrowth: "குஞ்சு வளர்ச்சி",
        health: "சுகாதாரம் & தடுப்பூசி",
        feed: "தீவன மேலாண்மை",
        sales: "விற்பனை & ஆர்டர்கள்",
        finance: "நிதி & கணக்குகள்",
        reports: "அறிக்கைகள் & பகுப்பாய்வு",
        settings: "பண்ணை அமைப்புகள்",
        notifications: "அறிவிப்புகள்",
        history: "தணிக்கை வரலாறு",
        logout: "வெளியேறு",
        alerts: "எச்சரிக்கைகள் & அமைப்புகள்"
      },
      common: {
        save: "மாற்றங்களைச் சேமி",
        saving: "சேமிக்கப்படுகிறது...",
        cancel: "ரத்து செய்",
        delete: "நீக்கு",
        edit: "திருத்து",
        add: "புதியது சேர்",
        filter: "வடிகட்டு",
        search: "தேடு...",
        export: "ஏற்றுமதி செய்",
        back: "பின்னே செல்",
        actions: "நடவடிக்கைகள்",
        status: "நிலை",
        active: "செயலில் உள்ளது",
        pending: "நிலுவையில் உள்ளது",
        completed: "முடிவடைந்தது",
        escalated: "உயர்த்தப்பட்டது",
        resolved: "தீர்க்கப்பட்டது",
        loading: "ஏற்றப்படுகிறது...",
        unsavedChanges: "சேமிக்கப்படாத மாற்றங்கள் உள்ளன",
        discardChanges: "மாற்றங்களை நிராகரி",
        success: "வெற்றி",
        error: "பிழை",
        warning: "எச்சரிக்கை",
        info: "தகவல்",
        viewOnly: "பார்வைக்கு மட்டும் - முதன்மை உரிமையாளர் கட்டுப்பாடு"
      },
      settings: {
        title: "பண்ணை அமைப்புகள்",
        subtitle: "மையப்படுத்தப்பட்ட உள்ளமைவு, செயல்பாட்டு வரம்புகள், பணியாளர்கள் மற்றும் விருப்பத்தேர்வுகள்.",
        farmProfile: {
          title: "பண்ணை விவரம் & முதன்மைத் தரவு",
          desc: "பண்ணை பெயர், இருப்பிடம், தனித்துவ அடையாளங்கள் மற்றும் தொடர்புத் தகவல்களை நிர்வகிக்கவும்."
        },
        workers: {
          title: "பணியாளர் மேலாண்மை & அணுகல் கட்டுப்பாடு",
          desc: "பண்ணை மேலாளர்கள் மற்றும் ஆபரேட்டர்களை அழைத்து அனுமதிகளை வழங்கவும்.",
          addWorker: "பணியாளரை அழை",
          pendingNotice: "அழைப்பு இணைப்பு மூலம் பதிவு செய்யும் வரை பணியாளர் 'நிலுவையில்' இருப்பார்."
        },
        lifecycle: {
          title: "உயிரியல் வாழ்க்கை சுழற்சி & தீவன வரம்புகள்",
          desc: "அடைகாத்தல், குஞ்சு பிரித்தல் மற்றும் தீவன கிராம் தேவைகளுக்கான ஒரே உண்மை ஆதாரம்."
        },
        alerts: {
          title: "எச்சரிக்கைகள் & பயனர் இடைமுக அமைப்புகள்",
          desc: "தானியங்கி அறிவிப்பு அட்டவணைகள், பெறுநர்கள், அமைதி நேரங்கள் மற்றும் விருப்பங்களை உள்ளமைக்கவும்."
        },
        dangerZone: {
          title: "பண்ணை நிர்வாகம் & ஆபத்து பகுதி",
          desc: "நிர்வாக நடவடிக்கைகள், பண்ணை மீட்டமைப்பு மற்றும் தரவு பராமரிப்பு கருவிகள்."
        },
        saveSuccess: "அமைப்புகள் வெற்றிகரமாக சேமிக்கப்பட்டன.",
        saveFailed: "அமைப்புகளைப் புதுப்பிக்க முடியவில்லை. உள்ளீடுகளை சரிபார்க்கவும்."
      },
      alerts: {
        operationalTab: "செயல்பாட்டு எச்சரிக்கைகள்",
        healthFeedTab: "சுகாதாரம் & தீவனம்",
        governanceTab: "நிர்வாகம் & விற்பனை",
        timingTab: "சேனல்கள் & நேரம்",
        recipientsTab: "பெறுநர்கள் & உயர்நிலை",
        uiPresetTab: "தீம் & மொழி விருப்பங்கள்",

        eggCollection: {
          title: "முட்டை சேகரிப்பு எச்சரிக்கைகள்",
          desc: "தினசரி சேகரிப்பு நினைவூட்டல்கள் மற்றும் தவறவிட்ட சேகரிப்புக்கான உயர்நிலை எச்சரிக்கைகள்.",
          enabledLabel: "முட்டை சேகரிப்பு நினைவூட்டல்களை இயக்கு",
          firstReminder: "முதல் நினைவூட்டல் நேரம்",
          secondReminder: "இரண்டாவது நினைவூட்டல் நேரம்",
          missedEscalation: "தவறவிட்ட சேகரிப்பு எச்சரிக்கை நேரம்",
          eodEscalation: "நாள் இறுதி மேலாளர் எச்சரிக்கை நேரம்"
        },
        hatching: {
          title: "அடைகாத்தல் & குஞ்சு பொரிப்பு எச்சரிக்கைகள்",
          desc: "21-நாள் அடைகாப்பு சுழற்சி, 18-ஆம் நாள் இடமாற்ற எச்சரிக்கைகள் மற்றும் தாமத எச்சரிக்கைகள்.",
          enabledLabel: "அடைகாப்பு வாழ்க்கைச் சுழற்சி அறிவிப்புகளை இயக்கு"
        },
        chickGrowth: {
          title: "குஞ்சு வளர்ச்சி மைல்கற்கள்",
          desc: "குஞ்சு பிரிக்கும் தகுதி (35-ஆம் நாள்), பாலின அடையாளம் மற்றும் வயது நிலை மாற்றங்கள்.",
          enabledLabel: "குஞ்சு வளர்ச்சி & பிரித்தல் எச்சரிக்கைகளை இயக்கு"
        },
        breeding: {
          title: "இணை சேர்த்தல் & இனப்பெருக்க எச்சரிக்கைகள்",
          desc: "இணை சேர்த்தல் தொடக்கம், முட்டையிடும் தகுதி மற்றும் குறைந்தபட்ச இனப்பெருக்க வயது.",
          enabledLabel: "இனப்பெருக்கம் & முட்டையிடும் எச்சரிக்கைகளை இயக்கு"
        },
        health: {
          title: "சுகாதாரம் & தடுப்பூசி எச்சரிக்கைகள்",
          desc: "தடுப்பூசி அட்டவணை தேதிகள், மருத்துவ சிகிச்சைகள் மற்றும் தனிமைப்படுத்தல் பின்தொடர்தல்.",
          enabledLabel: "சுகாதாரம் & தடுப்பூசி எச்சரிக்கைகளை இயக்கு"
        },
        feed: {
          title: "தீவன இருப்பு & ஊட்டச்சத்து எச்சரிக்கைகள்",
          desc: "குறைந்த இருப்பு அறிவிப்புகள், அவசர குறைந்தபட்ச வரம்புகள் மற்றும் தீவன நுகர்வு எச்சரிக்கைகள்.",
          enabledLabel: "தீவன இருப்பு அறிவிப்புகளை இயக்கு",
          lowThreshold: "குறைந்த தீவன வரம்பு (கிலோ)",
          criticalThreshold: "முக்கிய குறைந்தபட்ச தீவனம் (கிலோ)"
        },
        workers: {
          title: "பணியாளர் & அனுமதி எச்சரிக்கைகள்",
          desc: "புதிய அழைப்புகள், நிறைவுற்ற பதிவுகள், பங்கு மாற்றங்கள் மற்றும் பாதுகாப்பு அணுகல் மாற்றங்கள்.",
          enabledLabel: "பணியாளர் நிர்வாக அறிவிப்புகளை இயக்கு"
        },
        sales: {
          title: "விற்பனை & நிதி ரசீதுகள்",
          desc: "ஆர்டர் உறுதிப்படுத்தல்கள், பெறவேண்டிய நிலுவைத் தொகைகள் மற்றும் விற்பனை ஒப்புதல் எச்சரிக்கைகள்.",
          enabledLabel: "விற்பனை & வருவாய் எச்சரிக்கைகளை இயக்கு"
        },
        channels: {
          title: "அறிவிப்பு அனுப்பும் வழிகள்",
          desc: "அனைத்து கணினி எச்சரிக்கைகளுக்குமான விநியோக ஊடகங்களை உள்ளமைக்கவும்.",
          inApp: "பயன்பாட்டு அறிவிப்பு மையம்",
          email: "தானியங்கி மின்னஞ்சல் விநியோகம்",
          sms: "மொபைல் எஸ்எம்எஸ் உரை எச்சரிக்கைகள்"
        },
        quietHours: {
          title: "அமைதி நேரங்கள் (தொந்தரவு செய்யாதீர்)",
          desc: "ஓய்வு நேரங்களில் முக்கியமில்லாத அறிவிப்புகளை ஒத்திவைக்கவும். அவசர எச்சரிக்கைகள் எப்போதும் வரும்.",
          enabledLabel: "அமைதி நேரங்களை இயக்கு",
          startTime: "அமைதி தொடக்க நேரம்",
          endTime: "அமைதி முடிவு நேரம்",
          timezone: "பண்ணை செயல்பாட்டு நேர மண்டலம்"
        },
        recipients: {
          title: "அறிவிப்பு பெறுநர் பட்டியல்",
          desc: "தானியங்கி அறிவிப்புகளைப் பெறும் தகுதியான பண்ணை உறுப்பினர்களின் பங்குகளைத் தேர்ந்தெடுக்கவும்.",
          workers: "செயல்பாட்டு பணியாளர்கள்",
          managers: "பண்ணை செயல்பாட்டு மேலாளர்கள்",
          owner: "முதன்மை உரிமையாளர்"
        },
        automation: {
          title: "தானியங்கி உயர்நிலை அமைப்புகள்",
          desc: "படிக்கப்படாத அறிவிப்புகளை உயர்நிலைக்கு மாற்றுவதற்கான விதிகள்.",
          autoEscalateHours: "படிக்கப்படாத அறிவிப்புகளை உயர்த்தும் நேரம் (மணிநேரம்)",
          escalationLevel: "உயர்நிலை அதிகாரப் படிநிலை"
        },
        theme: {
          title: "தீம் முறை",
          desc: "பயன்பாட்டின் தோற்ற முறையைத் தேர்ந்தெடுக்கவும்.",
          light: "நிலையான வெளிச்ச முறை",
          dark: "உயர் மாறுபட்ட இருண்ட முறை",
          system: "கணினி அமைப்பைப் பின்பற்று (இயல்புநிலை)"
        },
        language: {
          title: "காட்சி மொழி",
          desc: "இடைமுகத்திற்கான மொழியைத் தேர்ந்தெடுக்கவும்.",
          en: "English (ஆங்கிலம்)",
          ta: "தமிழ் (Tamil)"
        },
        formats: {
          title: "தேதி & நேர அமைப்புகள்",
          dateFormat: "நாட்காட்டி தேதி வடிவம்",
          timeFormat: "கடிகார வடிவம்"
        }
      }
    }
  };

  function getNestedValue(obj, path) {
    if (!obj || !path) return null;
    return path.split('.').reduce((prev, curr) => (prev && prev[curr] !== undefined) ? prev[curr] : null, obj);
  }

  function t(key, fallback = '') {
    const langObj = translations[currentLang] || translations.en;
    let val = getNestedValue(langObj, key);
    if (val === null || val === undefined) {
      val = getNestedValue(translations.en, key);
    }
    return (val !== null && val !== undefined) ? val : (fallback || key);
  }

  function translatePage() {
    document.querySelectorAll('[data-i18n]').forEach(el => {
      const key = el.getAttribute('data-i18n');
      if (key) {
        const text = t(key);
        if (text) {
          el.textContent = text;
        }
      }
    });

    document.querySelectorAll('[data-i18n-placeholder]').forEach(el => {
      const key = el.getAttribute('data-i18n-placeholder');
      if (key) {
        const text = t(key);
        if (text) {
          el.placeholder = text;
        }
      }
    });

    document.querySelectorAll('[data-i18n-title]').forEach(el => {
      const key = el.getAttribute('data-i18n-title');
      if (key) {
        const text = t(key);
        if (text) {
          el.title = text;
        }
      }
    });

    // Sync language selectors on page
    document.querySelectorAll('select#user-lang, select.language-select-input').forEach(select => {
      if (select && select.value !== currentLang) {
        select.value = currentLang;
      }
    });
  }

  function setLanguage(lang, saveBackend = false) {
    if (!['en', 'ta'].includes(lang)) {
      lang = 'en';
    }
    currentLang = lang;
    localStorage.setItem(STORAGE_KEY, lang);
    document.documentElement.lang = lang;

    translatePage();

    window.dispatchEvent(new CustomEvent('languagechange', { detail: { lang } }));

    if (saveBackend && window.Api && window.Storage && window.Storage.getToken()) {
      window.Api.put('settings/notifications', { language: lang })
        .catch(err => console.debug('Language sync to backend skipped:', err.message));
    }
  }

  function getLanguage() {
    return currentLang;
  }

  function initLanguage() {
    document.documentElement.lang = currentLang;
    if (document.readyState === 'loading') {
      document.addEventListener('DOMContentLoaded', translatePage);
    } else {
      translatePage();
    }
  }

  window.i18n = {
    t,
    setLanguage,
    getLanguage,
    translatePage,
    initLanguage
  };

  initLanguage();
})(window);
