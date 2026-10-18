/**
 * SmartPoultry Global Phone Validation Utility
 * Standardizes 10-digit Indian phone number validation and placeholder across the entire application.
 *
 * Rules:
 * - Exactly 10 digits (^[0-9]{10}$)
 * - Digits only: 0-9
 * - Standard placeholder: xxxxxxxxxx
 * - Professional validation message: "Enter a valid 10-digit Indian mobile number."
 * - No letters, spaces, hyphens, brackets, country codes (+91, +1, etc.)
 * - Never silently truncate invalid numbers
 * - Prevent pasting more than 10 digits
 */

let PhoneUtilsObj = {};

(function () {
  'use strict';

  const INDIAN_PHONE_REGEX = /^[0-9]{10}$/;
  const VALIDATION_MESSAGE = 'Enter a valid 10-digit Indian mobile number.';
  const EMPTY_PLACEHOLDER = 'xxxxxxxxxx';

  /**
   * Validates an Indian phone number string.
   * @param {string|null|undefined} phone - Raw input string
   * @param {object} options - { required: boolean }
   * @returns {{ valid: boolean, error: string|null, message: string|null }}
   */
  function validateIndianPhone(phone, options = {}) {
    const required = options.required !== false;
    const raw = phone === null || phone === undefined ? '' : String(phone).trim();

    if (!raw) {
      if (required) {
        return { valid: false, error: 'Phone number is required.', message: 'Phone number is required.' };
      }
      return { valid: true, error: null, message: null };
    }

    // Must be exactly 10 numeric digits
    if (!INDIAN_PHONE_REGEX.test(raw)) {
      return { valid: false, error: VALIDATION_MESSAGE, message: VALIDATION_MESSAGE };
    }

    return { valid: true, error: null, message: null };
  }

  /**
   * Helper returning boolean validity.
   */
  function isValidIndianPhone(phone, required = true) {
    return validateIndianPhone(phone, { required }).valid;
  }

  /**
   * Safely normalizes an existing phone string to a 10-digit Indian number if possible.
   * Strips '+91', spaces, hyphens, brackets, dots ONLY when resulting in exactly 10 digits.
   * Does NOT blindly truncate numbers exceeding 10 digits or foreign country codes.
   */
  function normalizeIndianPhone(phone) {
    if (phone === null || phone === undefined) return '';
    const clean = String(phone).trim();
    if (!clean) return '';
    if (INDIAN_PHONE_REGEX.test(clean)) return clean;

    let stripped = clean.replace(/[\s\-\(\)\.]/g, '');
    if (stripped.startsWith('+91')) {
      stripped = stripped.substring(3);
    } else if (stripped.startsWith('+')) {
      return clean; // Foreign country code, preserve for manual correction
    } else if (stripped.startsWith('91') && stripped.length === 12) {
      stripped = stripped.substring(2);
    } else if (stripped.startsWith('0') && stripped.length === 11) {
      stripped = stripped.substring(1);
    }

    if (INDIAN_PHONE_REGEX.test(stripped)) {
      return stripped;
    }
    return clean;
  }

  /**
   * Standardizes display format to 10-digit normalized value.
   * If not safely normalizable, returns clean string without corrupting.
   */
  function formatDisplay(phone) {
    if (!phone) return '-';
    const norm = normalizeIndianPhone(phone);
    return norm || phone;
  }

  /**
   * Attaches strict input handling and inline validation display to a phone input element.
   *
   * @param {HTMLInputElement|string} inputOrId
   * @param {object} options
   *   - errorElement / errorElementId: HTMLElement|string (target for error message)
   *   - helperElement / helperElementId: HTMLElement|string (target for helper text)
   *   - warningBadgeElement / warningBadgeId: HTMLElement|string (target for DB warning badge)
   *   - required: boolean (default true)
   *   - onValidationChange: function({ valid, error, value })
   */
  function attachIndianPhoneInput(inputOrId, options = {}) {
    const input = typeof inputOrId === 'string' ? document.getElementById(inputOrId) : inputOrId;
    if (!input) return null;

    if (input.dataset.phoneAttached === 'true' && input._phoneController && !options.errorElement && !options.errorElementId) {
      return input._phoneController;
    }

    const required = options.required !== false;

    // Resolve error element
    let errEl = null;
    const errTarget = options.errorElement || options.errorElementId;
    if (errTarget) {
      errEl = typeof errTarget === 'string' ? document.getElementById(errTarget) : errTarget;
    }

    // Resolve helper element
    let helperEl = null;
    const helperTarget = options.helperElement || options.helperElementId;
    if (helperTarget) {
      helperEl = typeof helperTarget === 'string' ? document.getElementById(helperTarget) : helperTarget;
    }

    // Resolve warning badge element
    let warningEl = null;
    const warningTarget = options.warningBadgeElement || options.warningBadgeId;
    if (warningTarget) {
      warningEl = typeof warningTarget === 'string' ? document.getElementById(warningTarget) : warningTarget;
    }

    // Enforce standard constraints on the input element
    input.type = 'tel';
    input.setAttribute('inputmode', 'numeric');
    input.setAttribute('autocomplete', 'tel');
    input.setAttribute('maxlength', '10');
    input.setAttribute('pattern', '[0-9]{10}');
    input.setAttribute('title', VALIDATION_MESSAGE);
    input.placeholder = EMPTY_PLACEHOLDER;
    input.setAttribute('placeholder', EMPTY_PLACEHOLDER);

    // Prevent visual expansion on long inputs
    input.style.boxSizing = 'border-box';
    input.style.maxWidth = '100%';

    // Create inline container for helper / error if not already configured
    if (!errEl && !helperEl && input.parentNode) {
      const container = document.createElement('div');
      container.className = 'phone-feedback-container';
      container.style.marginTop = '4px';

      warningEl = document.createElement('div');
      warningEl.className = 'phone-warning-badge';
      warningEl.style.display = 'none';
      warningEl.style.color = '#B45309';
      warningEl.style.backgroundColor = '#FEF3C7';
      warningEl.style.border = '1px solid #FCD34D';
      warningEl.style.borderRadius = '6px';
      warningEl.style.padding = '4px 8px';
      warningEl.style.fontSize = '0.75rem';
      warningEl.style.fontWeight = '600';
      warningEl.style.marginBottom = '4px';
      warningEl.innerHTML = '<i class="fa-solid fa-triangle-exclamation" style="margin-right: 4px;"></i> Invalid phone number format stored in system. Please update to a valid 10-digit Indian number.';
      container.appendChild(warningEl);

      errEl = document.createElement('div');
      errEl.className = 'phone-inline-error';
      errEl.style.display = 'none';
      errEl.style.color = '#DC2626';
      errEl.style.fontSize = '0.78rem';
      errEl.style.fontWeight = '500';
      errEl.style.marginTop = '2px';
      container.appendChild(errEl);

      helperEl = document.createElement('div');
      helperEl.className = 'phone-inline-helper';
      helperEl.style.color = '#64748B';
      helperEl.style.fontSize = '0.75rem';
      helperEl.style.marginTop = '2px';
      helperEl.textContent = VALIDATION_MESSAGE;
      container.appendChild(helperEl);

      if (input.nextSibling) {
        input.parentNode.insertBefore(container, input.nextSibling);
      } else {
        input.parentNode.appendChild(container);
      }
    }

    function showError(msg) {
      input.classList.add('input-invalid');
      input.style.borderColor = '#DC2626';
      if (errEl) {
        errEl.textContent = msg;
        errEl.style.display = 'block';
      }
      if (helperEl) {
        helperEl.style.display = 'none';
      }
    }

    function clearError() {
      input.classList.remove('input-invalid');
      input.style.borderColor = '';
      if (errEl) {
        errEl.textContent = '';
        errEl.style.display = 'none';
      }
      if (helperEl) {
        helperEl.style.display = 'block';
      }
    }

    function updateUI(showErrorOnlyIfDirty = false) {
      const val = input.value;
      const res = validateIndianPhone(val, { required });

      if (input.dataset.originalDbValue && input.dataset.originalDbValue !== val) {
        if (warningEl) warningEl.style.display = 'none';
      }

      if (!res.valid) {
        if (!showErrorOnlyIfDirty || input.dataset.touched === 'true') {
          showError(res.error);
        }
      } else {
        clearError();
        if (warningEl) {
          warningEl.style.display = 'none';
        }
      }

      if (typeof options.onValidationChange === 'function') {
        options.onValidationChange({ valid: res.valid, error: res.error, message: res.error, value: val });
      }

      return res;
    }

    function checkLoadedDbValue(val) {
      if (!val) return;
      input.dataset.originalDbValue = val;
      const normalized = normalizeIndianPhone(val);
      if (normalized && normalized !== val && INDIAN_PHONE_REGEX.test(normalized)) {
        input.value = normalized;
        clearError();
        if (warningEl) warningEl.style.display = 'none';
        return;
      }
      const res = validateIndianPhone(val, { required: false });
      if (!res.valid) {
        input.classList.add('input-invalid');
        input.style.borderColor = '#F59E0B';
        if (warningEl) {
          warningEl.style.display = 'block';
        }
        if (errEl) {
          errEl.textContent = VALIDATION_MESSAGE;
          errEl.style.display = 'block';
        }
        if (helperEl) {
          helperEl.style.display = 'none';
        }
      }
    }

    // Keydown: allow navigation, block letters/symbols, prevent 11th digit
    input.addEventListener('keydown', function (e) {
      const allowedSpecialKeys = [
        'Backspace', 'Delete', 'ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown',
        'Tab', 'Home', 'End', 'Enter', 'Escape'
      ];
      if (allowedSpecialKeys.includes(e.key)) {
        return;
      }
      if (e.ctrlKey || e.metaKey) {
        return;
      }

      // Block any non-digit keys
      if (!/^[0-9]$/.test(e.key)) {
        e.preventDefault();
        input.dataset.touched = 'true';
        showError(VALIDATION_MESSAGE);
        return;
      }

      // Prevent 11th digit
      const selStart = input.selectionStart || 0;
      const selEnd = input.selectionEnd || 0;
      const currentDigits = input.value.replace(/\D/g, '');

      if (currentDigits.length >= 10 && selStart === selEnd) {
        e.preventDefault();
        input.dataset.touched = 'true';
        showError(VALIDATION_MESSAGE);
      }
    });

    // Paste: prevent non-digits, prevent >10 digits without silent truncation
    input.addEventListener('paste', function (e) {
      e.preventDefault();
      input.dataset.touched = 'true';
      const pastedText = (e.clipboardData || window.clipboardData).getData('text') || '';

      // Check if text is digits only
      const isDigitsOnly = /^[0-9]+$/.test(pastedText);

      // If user pastes non-digits or > 10 digits (e.g. 987654321000000 or +919876543210):
      // Do NOT allow field to contain > 10 digits and do NOT silently create invalid value.
      if (!isDigitsOnly || pastedText.length > 10) {
        showError(VALIDATION_MESSAGE);
        return;
      }

      // Check if current value + paste exceeds 10 digits
      const selStart = input.selectionStart || 0;
      const selEnd = input.selectionEnd || 0;
      const currentVal = input.value;
      const nextVal = currentVal.slice(0, selStart) + pastedText + currentVal.slice(selEnd);

      if (nextVal.length > 10 || !/^[0-9]+$/.test(nextVal)) {
        showError(VALIDATION_MESSAGE);
        return;
      }

      input.value = nextVal;
      updateUI();
    });

    // Input: enforce digits only and max length 10
    input.addEventListener('input', function () {
      input.dataset.touched = 'true';
      let val = input.value;
      if (/\D/.test(val)) {
        val = val.replace(/\D/g, '');
      }
      if (val.length > 10) {
        val = val.slice(0, 10);
      }
      input.value = val;
      updateUI(true);
    });

    // Blur: final validation
    input.addEventListener('blur', function () {
      input.dataset.touched = 'true';
      updateUI(false);
    });

    if (input.value) {
      checkLoadedDbValue(input.value);
    }

    const controller = {
      validate: () => updateUI(false),
      checkLoadedDbValue: (val) => checkLoadedDbValue(val),
      reset: () => {
        input.classList.remove('input-invalid');
        input.style.borderColor = '';
        delete input.dataset.touched;
        delete input.dataset.originalDbValue;
        if (errEl) {
          errEl.textContent = '';
          errEl.style.display = 'none';
        }
        if (warningEl) warningEl.style.display = 'none';
        if (helperEl) helperEl.style.display = 'block';
      }
    };
    input.dataset.phoneAttached = 'true';
    input._phoneController = controller;
    return controller;
  }

  function checkStoredPhoneWarning(inputOrId, warningBadgeOrId) {
    const input = typeof inputOrId === 'string' ? document.getElementById(inputOrId) : inputOrId;
    const badge = typeof warningBadgeOrId === 'string' ? document.getElementById(warningBadgeOrId) : warningBadgeOrId;
    if (!input || !badge) return;
    const val = input.value;
    if (!val) {
      badge.style.display = 'none';
      return;
    }
    const res = validateIndianPhone(val, { required: false });
    if (!res.valid) {
      badge.style.display = 'inline-block';
      input.classList.add('input-invalid');
      input.style.borderColor = '#F59E0B';
    } else {
      badge.style.display = 'none';
      input.classList.remove('input-invalid');
      input.style.borderColor = '';
    }
  }

  function clearErrors(inputOrId, errorOrId, warningBadgeOrId) {
    const input = typeof inputOrId === 'string' ? document.getElementById(inputOrId) : inputOrId;
    const err = typeof errorOrId === 'string' ? document.getElementById(errorOrId) : errorOrId;
    const badge = typeof warningBadgeOrId === 'string' ? document.getElementById(warningBadgeOrId) : warningBadgeOrId;
    if (input) {
      input.classList.remove('input-invalid');
      input.style.borderColor = '';
    }
    if (err) {
      err.textContent = '';
      err.style.display = 'none';
    }
    if (badge) badge.style.display = 'none';
  }

  PhoneUtilsObj = {
    INDIAN_PHONE_REGEX,
    VALIDATION_MESSAGE,
    EMPTY_PLACEHOLDER,
    validateIndianPhone,
    validate: validateIndianPhone,
    isValidIndianPhone,
    isValid: isValidIndianPhone,
    normalizeIndianPhone,
    normalize: normalizeIndianPhone,
    formatDisplay,
    attachIndianPhoneInput,
    attachPhoneInput: attachIndianPhoneInput,
    checkStoredPhoneWarning,
    clearErrors
  };

  if (typeof window !== 'undefined') {
    window.PhoneUtils = PhoneUtilsObj;
  }

  // Auto-init for all input[type="tel"] and data-indian-phone
  if (typeof document !== 'undefined') {
    const initInputs = function () {
      document.querySelectorAll('input[type="tel"], input[data-indian-phone]').forEach(function (input) {
        input.placeholder = EMPTY_PLACEHOLDER;
        input.setAttribute('placeholder', EMPTY_PLACEHOLDER);
        input.setAttribute('maxlength', '10');
        input.setAttribute('inputmode', 'numeric');
        input.setAttribute('autocomplete', 'tel');
        input.setAttribute('pattern', '[0-9]{10}');
        input.setAttribute('title', VALIDATION_MESSAGE);
        if (!input.dataset.phoneAttached) {
          attachIndianPhoneInput(input);
        }
      });
    };
    if (document.readyState === 'loading') {
      document.addEventListener('DOMContentLoaded', initInputs);
    } else {
      initInputs();
    }
    if (typeof MutationObserver !== 'undefined' && document.body) {
      const observer = new MutationObserver(function (mutations) {
        let shouldInit = false;
        for (let i = 0; i < mutations.length; i++) {
          if (mutations[i].addedNodes && mutations[i].addedNodes.length > 0) {
            shouldInit = true;
            break;
          }
        }
        if (shouldInit) {
          initInputs();
        }
      });
      observer.observe(document.body, { childList: true, subtree: true });
    }
  }
})();

export default PhoneUtilsObj;
export const PhoneUtils = PhoneUtilsObj;
