/* === Legacy privacy toggle DOM sync in onNativeSettingsChanged === */
        const pTog = $('#privacyScreenToggle');
        if (pTog) { pTog.classList.toggle('on', cfg.privacyScreenEnabled); pTog.setAttribute('aria-checked', cfg.privacyScreenEnabled ? 'true' : 'false'); }
        const pWrap = $('#privacyPhraseWrap');
        if (pWrap) pWrap.hidden = !cfg.privacyScreenEnabled;


/* === Legacy privacy phrase input sync in onNativeSettingsChanged === */
        const pInp = $('#privacyPhraseInput');
        if (pInp && document.activeElement !== pInp) pInp.value = cfg.privacyPhrase;


/* === Legacy toggle DOM sync in onNativeSettingsChanged === */
      const snd = $('#soundToggle'); if (snd) snd.classList.toggle('on', !!state.settings.sound);
      const ent = $('#enterToggle'); if (ent) ent.classList.toggle('on', !!state.settings.sendOnEnter);
      const swp = $('#swipeBackToggle'); if (swp) swp.classList.toggle('on', !!state.settings.swipeBack);


/* === renderWallpaperGrid call in onWallpaperSelected === */
    renderWallpaperGrid();


/* === knit_reopen_settings_modal cleanup in closeAllModals === */
  try { localStorage.removeItem('knit_reopen_settings_modal'); } catch (_) {} 

/* === renderWallpaperGrid() === */
function renderWallpaperGrid() {
  const grid = $('#wallpaperGrid');
  if (!grid) return;
  const mode = getActiveThemeMode();
  const mp = getModePref(mode);
  const titleEl = $('#wallpaperModeTitle');
  if (titleEl) titleEl.textContent = mode === 'dark' ? (window._t ? window._t('خلفية الوضع الليلي', 'Dark Mode Wallpaper') : 'خلفية الوضع الليلي') : (window._t ? window._t('خلفية الوضع العادي', 'Light Mode Wallpaper') : 'خلفية الوضع العادي');
  const plainColor = mode === 'dark' ? '#000000' : '#ffffff';
  const plainLabel = mode === 'dark' ? (window._t ? window._t('أسود بسيط', 'Simple Black') : 'أسود بسيط') : (window._t ? window._t('أبيض بسيط', 'Simple White') : 'أبيض بسيط');
  const customStyle = mp.customWallpaper
    ? `background-image:url('${mp.customWallpaper}');`
    : 'background:var(--surface-2);color:var(--text-2);';
  const customInner = mp.customWallpaper
    ? ''
    : '<svg style="width:22px;height:22px;"><use href="#i-image"/></svg>';
  grid.innerHTML =
    `<button type="button" class="wallpaper-card ${mp.wallpaper !== 'custom' ? 'active' : ''}" data-wallpaper="plain">` +
      `<div class="wallpaper-swatch" style="background:${plainColor};"></div>` +
      `<span class="wallpaper-card-label">${plainLabel}</span>` +
    `</button>` +
    `<button type="button" class="wallpaper-card ${mp.wallpaper === 'custom' ? 'active' : ''}" data-wallpaper="custom">` +
      `<div class="wallpaper-swatch" style="${customStyle}">${customInner}</div>` +
      `<span class="wallpaper-card-label">${mp.customWallpaper ? (window._t ? window._t('تغيير من المعرض', 'Change from Gallery') : 'تغيير من المعرض') : (window._t ? window._t('صورة من المعرض', 'Photo from Gallery') : 'صورة من المعرض')}</span>` +
    `</button>`;
}


/* === Legacy theme button & wallpaper grid calls in applyTheme === */
  $('#lightModeBtn')?.classList.toggle('active', mode === 'light');
  $('#darkModeBtn')?.classList.toggle('active', mode === 'dark');
  if (typeof window._syncAmoledModeUI === 'function') window._syncAmoledModeUI(mode);
  applyWallpaper();
  renderWallpaperGrid();


/* === Legacy settings DOM init in init() === */
  renderWallpaperGrid();
  if (typeof state.settings.swipeBack !== 'boolean') state.settings.swipeBack = true;
  $('#soundToggle').classList.toggle('on', state.settings.sound);
  $('#enterToggle').classList.toggle('on', state.settings.sendOnEnter);
  $('#swipeBackToggle')?.classList.toggle('on', state.settings.swipeBack);
  applyTinyOpacity();
  syncTinyCustomizeUI();


/* === syncTinyCustomizeUI() & updateTinySizePreview() === */
function syncTinyCustomizeUI() {
  $('#tinySizeSlider').value = state.settings.tinyScale;
  $('#tinyOpacitySlider').value = state.settings.tinyOpacity;
  updateTinySizePreview();
}
function updateTinySizePreview() {
  const sc = clampTinyScale($('#tinySizeSlider').value);
  const op = Math.min(100, Math.max(0, Number($('#tinyOpacitySlider').value)));
  $('#tinySizeValue').textContent = sc;
  $('#tinyOpacityValue').textContent = op;
  // scale with transform (Android enforces a minimum font-size, so font-size can't show small values)
  const smp = $('#tinyPreviewSample'), box = $('#tinyPreviewBox');
  const k = Math.max(0.0005, tinyScaleToPx(sc) / TINY_REF_PX);
  smp.style.transformOrigin = getComputedStyle(smp).direction === 'rtl' ? 'top right' : 'top left';
  smp.style.transform = 'scale(' + k + ')';
  box.style.width = (smp.offsetWidth * k) + 'px';
  box.style.height = (smp.offsetHeight * k) + 'px';
  $('#tinyPreviewBubble').style.opacity = tinyOpacityValue(op);
}


/* === #settingsBtn legacy modal fallback + feature flag check === */
  $('#settingsBtn').addEventListener('click', () => {
    if (window.KnitNative && typeof window.KnitNative.isNativeSettingsEnabled === 'function' && window.KnitNative.isNativeSettingsEnabled() && typeof window.KnitNative.openAppSettings === 'function') {
      window.KnitNative.openAppSettings();
      return;
    }
    renderWallpaperGrid();
    if (typeof window.syncDevSettingsEntryVisibility === 'function') window.syncDevSettingsEntryVisibility();
    const lgToggle = $('#liquidGlassToggle');
    if (lgToggle) {
      const on = document.body.classList.contains('liquid-glass');
      lgToggle.classList.toggle('on', on);
      lgToggle.setAttribute('aria-checked', on ? 'true' : 'false');
    }
    openModal('settingsModal');
  });

/* === Legacy #liquidGlassToggle DOM sync === */
    const lgToggle = document.getElementById('liquidGlassToggle');
    if (lgToggle) {
      lgToggle.classList.toggle('on', on);
      lgToggle.setAttribute('aria-checked', on ? 'true' : 'false');
    }


/* === Legacy #liquidGlassToggle click listener === */
    $('#liquidGlassToggle')?.addEventListener('click', () => {
      const next = !document.body.classList.contains('liquid-glass');
      window.applyLiquidGlassAppearance(next);
      if (window.KnitNative && typeof window.KnitNative.setLiquidGlassEnabled === 'function') {
        window.KnitNative.setLiquidGlassEnabled(next);
      }
    });


/* === Legacy fromSettings reopen logic in data-native-route === */
      const fromSettings = !!row.closest('#settingsModal');
      if (fromSettings) {
        try { localStorage.setItem('knit_reopen_settings_modal', '1'); } catch (_) {}
      } else {
        closeAllModals();
      }


/* === Legacy settings listeners in bindEvents() === */
  function setThemeMode(mode) {
    const next = mode === 'dark' ? 'dark' : 'light';
    if (state.settings.theme === next) {
      applyTheme();
      return;
    }
    state.settings.theme = next;
    applyTheme();
    save();
    if (window.KnitNative && window.KnitNative.setNativeSetting) {
      window.KnitNative.setNativeSetting('theme', next);
    }
  }
  $('#lightModeBtn')?.addEventListener('click', () => setThemeMode('light'));
  $('#darkModeBtn')?.addEventListener('click', () => setThemeMode('dark'));
  $('#soundToggle').addEventListener('click', () => {
    state.settings.sound = !state.settings.sound;
    $('#soundToggle').classList.toggle('on', state.settings.sound);
    save();
  });
  $('#enterToggle').addEventListener('click', () => {
    state.settings.sendOnEnter = !state.settings.sendOnEnter;
    $('#enterToggle').classList.toggle('on', state.settings.sendOnEnter);
    save();
  });
  $('#swipeBackToggle')?.addEventListener('click', () => {
    state.settings.swipeBack = state.settings.swipeBack === false ? true : false;
    $('#swipeBackToggle').classList.toggle('on', state.settings.swipeBack);
    save();
  });

  $('#customizeTinyBtn').addEventListener('click', () => {
    openModal('tinyCustomModal');
    syncTinyCustomizeUI(); // after opening, so the preview can be measured
  });
  $('#tinySizeSlider').addEventListener('input', () => {
    state.settings.tinyScale = clampTinyScale($('#tinySizeSlider').value);
    updateTinySizePreview();
    if (uiState.tinyMode) updateTinyModeUI(); const k = Math.max(0.0005, tinyScaleToPx(state.settings.tinyScale) / TINY_REF_PX); document.querySelectorAll('.tiny-text[data-tiny-k]').forEach(el => { el.dataset.tinyK = String(k); }); layoutTinyTexts();
    saveDebounced();
  });
  $('#tinyOpacitySlider').addEventListener('input', () => {
    state.settings.tinyOpacity = Math.min(100, Math.max(0, Number($('#tinyOpacitySlider').value)));
    applyTinyOpacity();
    updateTinySizePreview();
    saveDebounced();
  });

  $('#wallpaperGrid').addEventListener('click', (e) => {
    const opt = e.target.closest('.wallpaper-card');
    if (!opt) return;
    const key = opt.dataset.wallpaper;
    const mode = getActiveThemeMode();
    const mp = getModePref(mode);
    if (key === 'custom') {
      if (window.KnitNative && window.KnitNative.openFilePicker) {
        window.KnitNative.openFilePicker('wallpaper');
      } else {
        $('#wallpaperInput').click();
      }
      return;
    }
    mp.wallpaper = 'plain';
    save();
    applyWallpaper();
    renderWallpaperGrid();
  });
  $('#wallpaperInput').addEventListener('change', async (e) => {
    const file = e.target.files[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onloadend = async () => {
      const compressed = await compressImage(reader.result, 1000, 0.72);
      const mode = getActiveThemeMode();
      const mp = getModePref(mode);
      mp.customWallpaper = compressed;
      mp.wallpaper = 'custom';
      save();
      applyWallpaper();
      renderWallpaperGrid();
      showToast(mode === 'dark' ? 'تم تحديث خلفية الوضع الليلي' : 'تم تحديث خلفية الوضع العادي', 'success');
    };
    reader.readAsDataURL(file);
    e.target.value = '';
  });

  $('#openDeveloperInfoBtn')?.addEventListener('click', () => {
    if (window.KnitNative && typeof window.KnitNative.navigateToNativeScreen === 'function') {
      window.KnitNative.navigateToNativeScreen('developerInfo', null);
    }
  });

  $('#clearDataBtn').addEventListener('click', () => {
    confirmDialog(document.documentElement.lang === 'en' ? 'Sign Out & Erase Data' : 'تسجيل الخروج ومسح البيانات', document.documentElement.lang === 'en' ? 'Your current identity, all chats, and keys will be erased from this device. Are you sure?' : 'سيتم مسح هويتك الحالية وجميع المحادثات والمفاتيح من هذا الجهاز والبدء من جديد. هل أنت متأكد؟', () => {
      localStorage.clear();
      if (window.KnitNative && window.KnitNative.signOutAndWipe) {
        window.KnitNative.signOutAndWipe();
      } else {
        location.reload();
      }
    }, 'تسجيل الخروج ومسح');
  });


/* === Legacy Cmd+, shortcut for #settingsModal === */
    if (mod && e.key === ',') { e.preventDefault(); renderWallpaperGrid(); openModal('settingsModal'); }


/* === Legacy knit_reopen_settings_modal boot check === */
  try {
    if (localStorage.getItem('knit_reopen_settings_modal') === '1') {
      localStorage.removeItem('knit_reopen_settings_modal');
      setTimeout(() => {
        if (typeof renderWallpaperGrid === 'function') renderWallpaperGrid();
        openModal('settingsModal');
      }, 0);
    }
  } catch (_) {}


/* === #settingsModal selector in applyWebLanguage === */
    document.querySelectorAll('#settingsModal h2, #settingsModal .setting-label, #settingsModal .setting-desc, #settingsModal .setting-title, #settingsModal .modal-title, #settingsModal .theme-mode-tab, #settingsModal button, #settingsModal div[style*="font-weight:700"], #imageViewerSave span, #imageViewerReply span').forEach(el => {

/* === syncLanguagePageUi() === */
  function syncLanguagePageUi(lang) {
    const active = (lang === 'en') ? 'en' : 'ar';
    document.querySelectorAll('[data-lang-option]').forEach(btn => {
      const isMatch = btn.dataset.langOption === active;
      btn.classList.toggle('active', isMatch);
      const chk = btn.querySelector('.lang-option-check');
      if (chk) chk.textContent = isMatch ? '✓' : '';
    });
    const cur = document.getElementById('appLangCurrentLabel');
    if (cur) cur.textContent = active === 'en' ? 'English' : 'العربية';
  }

  window._applyWebLanguage = applyWebLanguage;
  applyWebLanguage(currentLang);
  syncLanguagePageUi(currentLang);


/* === Legacy #shareAppRow, #p2pUpdateStatusModal, #languagePageModal handlers === */
  // Thin native-driven UI bindings for Share App & P2P Updates (all logic lives in native Kotlin)
  document.getElementById('shareAppRow')?.addEventListener('click', () => {
    if (window.KnitNative && typeof window.KnitNative.shareApp === 'function') {
      window.KnitNative.shareApp();
    }
  });
  (function initP2pUpdateSettingsUi() {
    const toggle = document.getElementById('autoDownloadUpdatesToggle');
    const row = document.getElementById('p2pUpdateProgressRow');
    const textEl = document.getElementById('p2pUpdateProgressText');
    const pctEl = document.getElementById('p2pUpdateProgressPct');
    const barWrap = document.getElementById('p2pUpdateProgressBarWrap');
    const barFill = document.getElementById('p2pUpdateProgressBarFill');
    let latestState = null;

    function renderNativeUpdateState(st) {
      if (!st || !row) return;
      latestState = st;
      if (st.phase === 'IDLE' || st.phase === 'FAILED') {
        row.style.display = 'none';
        return;
      }
      const isEn = document.documentElement.lang === 'en';
      const ver = st.targetVersionName || '';
      const pct = Math.max(0, Math.min(100, Number(st.progressPercent) || 0));
      const transportMap = {
        SOFTAP_LAN: isEn ? 'Wi-Fi / Hotspot' : 'واي فاي / نقطة اتصال',
        WIFI_DIRECT: 'Wi-Fi Direct',
        MESH_BLUETOOTH: isEn ? 'Bluetooth Mesh' : 'بلوتوث Mesh',
      };
      const tLabel = transportMap[st.activeTransport] ? ' (' + transportMap[st.activeTransport] + ')' : '';
      let label = '';
      if (st.phase === 'READY_TO_INSTALL') {
        label = isEn ? 'Update ready — tap to install (' + ver + ')' : 'التحديث جاهز — اضغط للتثبيت (' + ver + ')';
        const notifPayload = {
          id: 'p2p_update_ready_' + (ver || 'latest'),
          dedupKey: 'p2p_update_ready',
          category: 'update',
          persistent: true,
          dismissible: false,
          action: 'install_p2p_update',
          titleAr: 'تحديث Wavon جاهز للتثبيت' + (ver ? ' (' + ver + ')' : ''),
          titleEn: 'Wavon update ready to install' + (ver ? ' (' + ver + ')' : ''),
          bodyAr: 'اكتمل استقبال التحديث عبر الشبكة القريبة والتحقق من توقيعه بنجاح. يمكنك تثبيته الآن في أي وقت.',
          bodyEn: 'Nearby mesh update downloaded and signature-verified. You can install it anytime.',
          timestampMs: Date.now(),
        };
        if (window.SystemNotifications && typeof window.SystemNotifications.add === 'function') {
          window.SystemNotifications.add(notifPayload);
        } else {
          window._pendingP2pReadyNotif = notifPayload;
        }
      } else if (st.phase === 'VERIFYING') {
        label = isEn ? 'Verifying update signature…' : 'جارٍ التحقق من توقيع التحديث…';
      } else if (st.phase === 'PAUSED_AUTO_OFF') {
        label = isEn ? 'Update ' + ver + ' paused (auto-download off)' : 'تحديث ' + ver + ' متوقف (التنزيل التلقائي متوقف)';
      } else if (st.phase === 'WAITING_FOR_PEER') {
        label = isEn ? 'Update ' + ver + ' — waiting for nearby source' : 'تحديث ' + ver + ' — بانتظار جهاز مصدر قريب';
      } else {
        label = (isEn ? 'Downloading update ' + ver : 'جارٍ تنزيل التحديث ' + ver) + tLabel;
      }
      if (textEl) textEl.textContent = label;
      if (pctEl) pctEl.textContent = pct + '%';
      if (barFill) barFill.style.width = pct + '%';
      if (barWrap) barWrap.style.display = st.phase === 'READY_TO_INSTALL' ? 'none' : 'block';
      row.style.display = 'flex';
    }

    if (toggle) {
      try {
        if (window.KnitNative && typeof window.KnitNative.getAutoDownloadUpdates === 'function') {
          toggle.classList.toggle('on', !!window.KnitNative.getAutoDownloadUpdates());
        }
      } catch (_) {}
      toggle.addEventListener('click', () => {
        const next = !toggle.classList.contains('on');
        toggle.classList.toggle('on', next);
        if (window.KnitNative && typeof window.KnitNative.setAutoDownloadUpdates === 'function') {
          window.KnitNative.setAutoDownloadUpdates(next);
        }
      });
    }
    row?.addEventListener('click', () => {
      if (latestState && latestState.phase === 'READY_TO_INSTALL' && window.KnitNative && window.KnitNative.installReadyUpdate) {
        window.KnitNative.installReadyUpdate();
      }
    });
    if (window.KnitBridge) {
      window.KnitBridge.onAutoDownloadUpdatesChanged = (enabled) => {
        if (toggle) toggle.classList.toggle('on', !!enabled);
      };
      window._refreshP2pUpdateStatusModal = function() {
        const modal = document.getElementById('p2pUpdateStatusModal');
        if (!modal) return;
        let det = null;
        try {
          if (window.KnitNative && typeof window.KnitNative.getP2pUpdateDetailedStatus === 'function') {
            det = JSON.parse(window.KnitNative.getP2pUpdateDetailedStatus() || '{}');
          }
        } catch (_) {}
        if (!det) return;
        const _t = (ar, en) => (window._t ? window._t(ar, en) : ar);
        const phaseLabels = {
          IDLE: _t('خامل (محدّث)', 'Idle (Up to date)'),
          ANNOUNCED: _t('تم اكتشاف تحديث', 'Update Discovered'),
          TRANSFERRING: _t('جاري التنزيل', 'Transferring'),
          PAUSED: _t('متوقف مؤقتاً', 'Paused'),
          VERIFYING: _t('جاري التحقق من التوقيع', 'Verifying Signature'),
          READY_TO_INSTALL: _t('جاهز للتثبيت', 'Ready to Install'),
          FAILED: _t('فشل النقل', 'Transfer Failed')
        };
        const installedEl = document.getElementById('p2pStatusInstalledVer');
        if (installedEl) installedEl.textContent = `${det.installedVersionName || '—'} (${det.installedVersionCode || 0})`;
        const phaseEl = document.getElementById('p2pStatusPhase');
        if (phaseEl) phaseEl.textContent = phaseLabels[det.phase] || det.phase || 'IDLE';
        const autoEl = document.getElementById('p2pStatusAutoDlLabel');
        if (autoEl) autoEl.textContent = det.autoDownloadEnabled ? _t('مفعّل', 'Enabled') : _t('متوقف', 'Disabled');
        const idleBox = document.getElementById('p2pStatusIdleBox');
        const activeBox = document.getElementById('p2pStatusActiveBox');
        const isIdle = !det.phase || det.phase === 'IDLE';
        if (idleBox) idleBox.style.display = isIdle ? 'block' : 'none';
        if (activeBox) activeBox.style.display = isIdle ? 'none' : 'block';
        if (!isIdle) {
          const availEl = document.getElementById('p2pStatusAvailVer');
          if (availEl) availEl.textContent = det.availableVersionName ? `${det.availableVersionName} (${det.availableVersionCode || 0})` : '—';
          const trEl = document.getElementById('p2pStatusTransport');
          if (trEl) trEl.textContent = det.activeTransport || 'NONE';
          const verEl = document.getElementById('p2pStatusVerifiedChunks');
          if (verEl) verEl.textContent = `${det.verifiedChunks || 0} / ${det.totalChunks || 0}`;
          const missEl = document.getElementById('p2pStatusMissingChunks');
          if (missEl) missEl.textContent = String(det.missingChunks || 0);
          const pct = Math.max(0, Math.min(100, Number(det.progressPercent) || 0));
          const pctEl = document.getElementById('p2pStatusPct');
          if (pctEl) pctEl.textContent = pct + '%';
          const fillEl = document.getElementById('p2pStatusBarFill');
          if (fillEl) fillEl.style.width = pct + '%';
          const errEl = document.getElementById('p2pStatusErrorBox');
          if (errEl) {
            if (det.lastError) { errEl.textContent = det.lastError; errEl.style.display = 'block'; }
            else { errEl.style.display = 'none'; }
          }
          const instBtn = document.getElementById('p2pStatusInstallBtn');
          if (instBtn) instBtn.style.display = det.readyToInstall ? 'block' : 'none';
        }
      };
      document.getElementById('p2pUpdateStatusNavRow')?.addEventListener('click', () => {
        if (typeof window._refreshP2pUpdateStatusModal === 'function') window._refreshP2pUpdateStatusModal();
        document.getElementById('p2pUpdateStatusModal')?.classList.add('active');
      });
      document.getElementById('p2pStatusInstallBtn')?.addEventListener('click', () => {
        if (window.KnitNative && typeof window.KnitNative.installReadyUpdate === 'function') {
          window.KnitNative.installReadyUpdate();
        }
      });
      window.KnitBridge.onP2pUpdateState = (rawJson) => {
        try { renderNativeUpdateState(typeof rawJson === 'string' ? JSON.parse(rawJson) : rawJson); } catch (_) {}
        const statusModal = document.getElementById('p2pUpdateStatusModal');
        if (statusModal && statusModal.classList.contains('active') && typeof window._refreshP2pUpdateStatusModal === 'function') {
          window._refreshP2pUpdateStatusModal();
        }
      };
    }
    try {
      if (window.KnitNative && typeof window.KnitNative.getP2pUpdateState === 'function') {
        const raw = window.KnitNative.getP2pUpdateState();
        if (raw) renderNativeUpdateState(JSON.parse(raw));
      }
    } catch (_) {}
  })();
  document.getElementById('appLangRow')?.addEventListener('click', () => {
    syncLanguagePageUi(document.documentElement.lang === 'en' ? 'en' : 'ar');
    document.getElementById('languagePageModal')?.classList.add('active');
  });
  document.getElementById('languagePageBack')?.addEventListener('click', () => {
    document.getElementById('languagePageModal')?.classList.remove('active');
  });
  document.querySelectorAll('[data-lang-option]').forEach(btn => {
    btn.addEventListener('click', () => {
      const next = btn.dataset.langOption === 'en' ? 'en' : 'ar';
      try { localStorage.setItem('knit_app_lang', next); } catch (_) {}
      applyWebLanguage(next);
      syncLanguagePageUi(next);
      if (window.KnitNative && window.KnitNative.setAppLanguage) {
        window.KnitNative.setAppLanguage(next);
      }
      if (typeof showToast === 'function') {
        showToast(next === 'en' ? 'Language switched to English' : 'تم تحويل اللغة إلى العربية', 'success', 1800);
      }
    });
  });


/* === Legacy 5-tap #darkModeBtn & #devCodeModal logic === */
  // 5 rapid taps on #darkModeBtn
  let tapCount = 0; let tapTimer = null;
  document.getElementById('darkModeBtn')?.addEventListener('click', () => {
    tapCount += 1;
    clearTimeout(tapTimer);
    if (tapCount >= 5) {
      tapCount = 0;
      if (isUnlocked()) { syncDevMenuUI(); document.getElementById('devMenuModal')?.classList.add('active'); }
      else {
        const modal = document.getElementById('devCodeModal');
        const input = document.getElementById('devCodeInput');
        const err = document.getElementById('devCodeError');
        if (input) input.value = '';
        if (err) err.textContent = '';
        modal?.classList.add('active');
        setTimeout(() => input?.focus(), 60);
      }
      return;
    }
    tapTimer = setTimeout(() => { tapCount = 0; }, 2200);
  });

  function submitDevCode() {
    const input = document.getElementById('devCodeInput');
    const err = document.getElementById('devCodeError');
    const normalized = String(input?.value || '').replace(/\s+/g, '');
    let verified = false;
    try {
      if (window.KnitNative && typeof window.KnitNative.unlockDeveloperWithSecret === 'function') {
        verified = !!window.KnitNative.unlockDeveloperWithSecret(normalized);
      }
    } catch (_) { verified = false; }
    if (verified) {
      localStorage.setItem(K_UNLOCKED, '1');
      if (typeof window.syncDevSettingsEntryVisibility === 'function') window.syncDevSettingsEntryVisibility();
      document.getElementById('devCodeModal')?.classList.remove('active');
      syncDevMenuUI();
      if (typeof window._renderDevConsoleLists === 'function') window._renderDevConsoleLists();
      document.getElementById('devMenuModal')?.classList.add('active');
      if (typeof showToast === 'function') showToast(window._t('تم فتح وحدة تحكم المطور', 'Developer Console unlocked'), 'success', 2200);
    } else if (err) {
      err.textContent = window._t('الرمز السري غير صحيح', 'Invalid secret code');
    }
  }
  document.getElementById('devCodeSubmitBtn')?.addEventListener('click', submitDevCode);
  document.getElementById('devCodeInput')?.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); submitDevCode(); } });


/* === Legacy #devSettingsEntryRow visibility & click handler === */
  window.syncDevSettingsEntryVisibility = function() {
    const row = document.getElementById('devSettingsEntryRow');
    if (row) row.hidden = !isUnlocked();
    syncAdminBubbleTileVisibility();
  };
  document.getElementById('devSettingsEntryRow')?.addEventListener('click', () => {
    if (!isUnlocked()) return;
    syncDevMenuUI();
    document.getElementById('devMenuModal')?.classList.add('active');
  });
  window.syncDevSettingsEntryVisibility();


/* === syncDevSettingsEntryVisibility call in onDevStateChanged === */
    if (typeof window.syncDevSettingsEntryVisibility === 'function') window.syncDevSettingsEntryVisibility();


/* === Legacy #devSettingsEntryRow preview listener === */
    document.getElementById('devSettingsEntryRow')?.addEventListener('click', () => setTimeout(refreshDevLivePreview, 30));


/* === Legacy renderWallpaperGrid call in theme listener === */
        if (typeof renderWallpaperGrid === 'function') renderWallpaperGrid();


/* === Legacy #privacyScreenToggle & #privacyPhraseInput listeners === */
  function syncPrivacySettingsUI() {
    const enabled = isPrivacyFeatureEnabled();
    const tog = document.getElementById('privacyScreenToggle');
    const wrap = document.getElementById('privacyPhraseWrap');
    const inp = document.getElementById('privacyPhraseInput');
    if (tog) {
      tog.classList.toggle('on', enabled);
      tog.setAttribute('aria-checked', enabled ? 'true' : 'false');
    }
    if (wrap) wrap.hidden = !enabled;
    if (inp && document.activeElement !== inp) {
      inp.value = getCustomPrivacyPhrase();
    }
    window._syncPrivacyPhraseDisplay();
  }

  const privToggle = document.getElementById('privacyScreenToggle');
  if (privToggle) {
    privToggle.addEventListener('click', (e) => {
      e.stopPropagation();
      setPrivacyFeatureEnabled(!isPrivacyFeatureEnabled());
    });
  }
  const privInput = document.getElementById('privacyPhraseInput');
  if (privInput) {
    privInput.addEventListener('input', (e) => setCustomPrivacyPhrase(e.target.value));
  }
  syncPrivacySettingsUI();


/* === syncPrivacySettingsUI call in setPrivacyFeatureEnabled === */
    syncPrivacySettingsUI();


/* === Legacy #amoledModeRow/#amoledModeToggle DOM sync === */
    const row = document.getElementById('amoledModeRow');
    const tog = document.getElementById('amoledModeToggle');
    if (row) row.hidden = !isDark;
    if (tog) {
      tog.classList.toggle('on', on);
      tog.setAttribute('aria-checked', on ? 'true' : 'false');
    }


/* === Legacy #amoledModeToggle click listener === */
  const tog = document.getElementById('amoledModeToggle');
  if (tog) {
    tog.addEventListener('click', (e) => {
      e.stopPropagation();
      setAmoledOn(!isAmoledOn());
    });
  }

