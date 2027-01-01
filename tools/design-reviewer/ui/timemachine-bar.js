import { formatLocalIsoDate, shiftIsoDate } from './date-utils.js';

export function initTimeMachineBar(ctx) {
  const { state, el, showToast, showBanner, runSerialized, callTool, openConfirmModal } = ctx;
  let lastAppliedPinnedDate = '';
  let clockInputDirty = false;
  const clockStepButtons = [
    el.tmClockMinusMonthBtn,
    el.tmClockMinusWeekBtn,
    el.tmClockMinusDayBtn,
    el.tmClockPlusDayBtn,
    el.tmClockPlusWeekBtn,
    el.tmClockPlusMonthBtn,
  ].filter(Boolean);

  function renderOverlayToggle() {
    if (!el.toggleDebugOverlayBtn) return;
    const enabled = state.debugOverlayEnabled !== false;
    el.toggleDebugOverlayBtn.classList.toggle('active', enabled);
    el.toggleDebugOverlayBtn.textContent = enabled ? 'Debug Overlay: On' : 'Debug Overlay: Off';
    el.toggleDebugOverlayBtn.disabled = state.timeMachineBusy;
  }

  function getImportWorkoutCount() {
    const raw = Number.parseInt(String(el.tmImportCountInput?.value || '14'), 10);
    if (!Number.isFinite(raw)) return 14;
    return Math.max(1, Math.min(365, raw));
  }

  function renderImportButtonLabel() {
    if (!el.tmImportWorkoutsBtn) return;
    const count = getImportWorkoutCount();
    el.tmImportWorkoutsBtn.textContent = `Import ${count} Workout${count === 1 ? '' : 's'}`;
  }

  function setProgress(active, text = '') {
    state.timeMachineBusy = active;
    el.tmProgressBar.classList.toggle('hidden', !active);
    el.tmProgressText.textContent = text;
    const noDay = !state.selectedBackup || !state.selectedDate;
    const noBackupDates = !state.selectedBackup || !state.dates.length;
    el.tmLoadDayBtn.disabled = active || noDay;
    el.tmStageTodayBtn.disabled = active || noDay;
    el.tmFinishTodayBtn.disabled = active || noDay;
    if (el.tmImportCountInput) el.tmImportCountInput.disabled = active;
    if (el.tmImportWorkoutsBtn) el.tmImportWorkoutsBtn.disabled = active || noBackupDates;
    el.tmSetClockBtn.disabled = active || !el.tmClockInput.value;
    el.tmResetClockBtn.disabled = active;
    el.tmClockInput.disabled = active;
    for (const btn of clockStepButtons) btn.disabled = active;
    if (el.toggleDebugOverlayBtn) el.toggleDebugOverlayBtn.disabled = active;
    el.jumpRouteBtn.disabled = active || !el.routeSelect.value;
    el.seedScenarioBtn.disabled = active || !el.scenarioSelect.value;
    el.clearSimBtn.disabled = active;
    if (el.wipeDbBtn) el.wipeDbBtn.disabled = active;
  }

  function renderClockStatus() {
    const pinned = state.lastTimeMachine?.pinnedClockDate || '';
    if (pinned) {
      el.tmClockStatus.textContent = `Pinned: ${pinned}`;
      el.tmClockStatus.classList.add('pinned');
      el.tmClockStatus.classList.remove('muted');
      if (pinned !== lastAppliedPinnedDate || !el.tmClockInput.value) {
        el.tmClockInput.value = pinned;
        lastAppliedPinnedDate = pinned;
        clockInputDirty = false;
      }
    } else {
      el.tmClockStatus.textContent = 'Real Time';
      el.tmClockStatus.classList.remove('pinned');
      el.tmClockStatus.classList.add('muted');
      if (lastAppliedPinnedDate !== '') {
        lastAppliedPinnedDate = '';
        if (!clockInputDirty) {
          el.tmClockInput.value = formatLocalIsoDate();
        }
      }
      if (!el.tmClockInput.value) {
        el.tmClockInput.value = formatLocalIsoDate();
      }
    }
    el.tmSetClockBtn.disabled = state.timeMachineBusy || !el.tmClockInput.value;
  }

  function renderBackups() {
    el.tmBackupSelect.innerHTML = '';
    if (!state.backups.length) {
      const opt = document.createElement('option');
      opt.value = '';
      opt.textContent = 'No .fitnotes in training_data/';
      el.tmBackupSelect.appendChild(opt);
      return;
    }
    for (const b of state.backups) {
      const opt = document.createElement('option');
      opt.value = b.fileName;
      opt.textContent = b.fileName;
      if (b.fileName === state.selectedBackup) opt.selected = true;
      el.tmBackupSelect.appendChild(opt);
    }
  }

  function renderDates() {
    el.tmDateSelect.innerHTML = '';
    if (!state.dates.length) {
      const opt = document.createElement('option');
      opt.value = '';
      opt.textContent = state.selectedBackup ? 'No workout dates' : 'Select backup…';
      el.tmDateSelect.appendChild(opt);
      el.tmPrevDayBtn.disabled = true;
      el.tmNextDayBtn.disabled = true;
      el.tmLoadDayBtn.disabled = true;
      el.tmStageTodayBtn.disabled = true;
      el.tmFinishTodayBtn.disabled = true;
      if (el.tmImportWorkoutsBtn) el.tmImportWorkoutsBtn.disabled = true;
      return;
    }
    for (const d of state.dates) {
      const opt = document.createElement('option');
      opt.value = d.date;
      opt.textContent = `${d.date} (${d.exerciseCount} ex · ${d.setCount} sets)`;
      if (d.date === state.selectedDate) opt.selected = true;
      el.tmDateSelect.appendChild(opt);
    }
    const idx = state.dates.findIndex((d) => d.date === state.selectedDate);
    el.tmPrevDayBtn.disabled = idx === -1 || idx >= state.dates.length - 1;
    el.tmNextDayBtn.disabled = idx <= 0;
    const disableDayActions = !state.selectedDate || state.timeMachineBusy;
    el.tmLoadDayBtn.disabled = disableDayActions;
    el.tmStageTodayBtn.disabled = disableDayActions;
    el.tmFinishTodayBtn.disabled = disableDayActions;
    if (el.tmImportWorkoutsBtn) {
      el.tmImportWorkoutsBtn.disabled = state.timeMachineBusy || !state.selectedBackup || !state.dates.length;
    }
  }

  function renderRoutesAndScenarios() {
    const prevRoute = state.selectedRoute || el.routeSelect.value;
    el.routeSelect.innerHTML = '';
    const groups = new Map();
    for (const r of state.routes || []) {
      const g = r.group || 'Routes';
      if (!groups.has(g)) groups.set(g, []);
      groups.get(g).push(r);
    }
    for (const [groupLabel, items] of groups) {
      const og = document.createElement('optgroup');
      og.label = groupLabel;
      for (const r of items) {
        const opt = document.createElement('option');
        opt.value = r.id;
        opt.textContent = r.label || r.id;
        og.appendChild(opt);
      }
      el.routeSelect.appendChild(og);
    }
    if (prevRoute && el.routeSelect.querySelector(`option[value="${CSS.escape(prevRoute)}"]`)) {
      el.routeSelect.value = prevRoute;
    } else if (el.routeSelect.querySelector('option[value="TodayHub"]')) {
      el.routeSelect.value = 'TodayHub';
    }
    if (el.routeSelect.value) state.selectedRoute = el.routeSelect.value;

    const prevScenario = el.scenarioSelect.value;
    el.scenarioSelect.innerHTML = '';
    for (const s of state.scenarios || []) {
      const opt = document.createElement('option');
      opt.value = s.id;
      opt.textContent = s.label || s.id;
      opt.title = s.description || '';
      el.scenarioSelect.appendChild(opt);
    }
    if (prevScenario && el.scenarioSelect.querySelector(`option[value="${CSS.escape(prevScenario)}"]`)) {
      el.scenarioSelect.value = prevScenario;
    }
  }

  async function selectBackup(backupName, preferredDate = null) {
    state.selectedBackup = backupName || '';
    state.dates = [];
    state.selectedDate = '';
    renderBackups();
    renderDates();
    if (!backupName) return;

    setProgress(true, 'Reading workout dates…');
    try {
      const res = await callTool('list_fitnotes_dates', { backupName });
      state.dates = res.dates || [];
      const match = preferredDate && state.dates.find((d) => d.date === preferredDate);
      state.selectedDate = match ? match.date : (state.dates[0]?.date || '');
      renderDates();
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setProgress(false);
    }
  }

  el.tmBackupSelect.addEventListener('change', (e) => selectBackup(e.target.value));
  el.routeSelect.addEventListener('change', (e) => {
    state.selectedRoute = e.target.value;
  });
  el.tmDateSelect.addEventListener('change', (e) => {
    state.selectedDate = e.target.value;
    renderDates();
  });

  el.tmPrevDayBtn.addEventListener('click', () => {
    const idx = state.dates.findIndex((d) => d.date === state.selectedDate);
    if (idx >= 0 && idx < state.dates.length - 1) {
      state.selectedDate = state.dates[idx + 1].date;
      renderDates();
    }
  });

  el.tmNextDayBtn.addEventListener('click', () => {
    const idx = state.dates.findIndex((d) => d.date === state.selectedDate);
    if (idx > 0) {
      state.selectedDate = state.dates[idx - 1].date;
      renderDates();
    }
  });

  el.tmClockInput.addEventListener('input', () => {
    clockInputDirty = true;
    renderClockStatus();
  });

  for (const btn of clockStepButtons) {
    btn.addEventListener('click', () => {
      const baseDate = el.tmClockInput.value || state.lastTimeMachine?.pinnedClockDate || formatLocalIsoDate();
      const months = Number(btn.dataset.deltaMonths || 0);
      const days = Number(btn.dataset.deltaDays || 0);
      el.tmClockInput.value = shiftIsoDate(baseDate, { months, days });
      clockInputDirty = true;
      renderClockStatus();
    });
  }

  el.tmSetClockBtn.addEventListener('click', async () => {
    const clockDate = el.tmClockInput.value;
    if (!clockDate) return showToast('Select a mock clock date first', 'error');
    if (!state.selectedDevice) return showToast('Connect an ADB device first', 'error');
    setProgress(true, `Pinning App Clock to ${clockDate}…`);
    try {
      await runSerialized(() => callTool('set_app_clock', {
        device: state.selectedDevice,
        clockDate,
        autoSnap: false,
      }));
      state.lastTimeMachine = { ...(state.lastTimeMachine || {}), mode: 'app_clock', pinnedClockDate: clockDate };
      lastAppliedPinnedDate = clockDate;
      clockInputDirty = false;
      renderClockStatus();
      ctx.enterLiveMode?.();
      showToast(`App Clock pinned to ${clockDate}`, 'ok');
    } catch (err) {
      showBanner(`Set clock failed: ${err.message}`, 'error', { action: 'Set clock', triggerEl: el.tmSetClockBtn });
    } finally {
      setProgress(false);
    }
  });

  el.tmResetClockBtn.addEventListener('click', async () => {
    if (!state.selectedDevice) return showToast('Connect an ADB device first', 'error');
    setProgress(true, 'Resetting App Clock to real time…');
    try {
      await runSerialized(() => callTool('set_app_clock', {
        device: state.selectedDevice,
        clear: true,
        autoSnap: false,
      }));
      state.lastTimeMachine = null;
      lastAppliedPinnedDate = '';
      clockInputDirty = false;
      el.tmClockInput.value = formatLocalIsoDate();
      renderClockStatus();
      ctx.enterLiveMode?.();
      showToast('App Clock reset to real time', 'ok');
    } catch (err) {
      showBanner(`Reset clock failed: ${err.message}`, 'error', { action: 'Reset clock', triggerEl: el.tmResetClockBtn });
    } finally {
      setProgress(false);
    }
  });

  el.toggleDebugOverlayBtn?.addEventListener('click', async () => {
    if (!state.selectedDevice) return showToast('Connect an ADB device first', 'error');
    const nextEnabled = !(state.debugOverlayEnabled !== false);
    setProgress(true, `${nextEnabled ? 'Showing' : 'Hiding'} on-device Debug Overlay…`);
    try {
      await runSerialized(() => callTool('set_debug_overlay', {
        device: state.selectedDevice,
        enabled: nextEnabled,
      }));
      state.debugOverlayEnabled = nextEnabled;
      renderOverlayToggle();
      ctx.enterLiveMode?.();
      showToast(`On-device Debug Overlay ${nextEnabled ? 'enabled' : 'hidden'}`, 'ok');
    } catch (err) {
      showBanner(`Debug Overlay toggle failed: ${err.message}`, 'error', {
        action: 'Debug Overlay toggle',
        triggerEl: el.toggleDebugOverlayBtn,
      });
    } finally {
      setProgress(false);
    }
  });

  el.tmImportCountInput?.addEventListener('input', () => renderImportButtonLabel());
  el.tmImportCountInput?.addEventListener('change', () => {
    if (el.tmImportCountInput) el.tmImportCountInput.value = String(getImportWorkoutCount());
    renderImportButtonLabel();
  });

  async function applyFitnotesToToday(mode) {
    if (!state.selectedBackup || !state.selectedDate) return;
    if (!state.selectedDevice) return showToast('Connect an ADB device first', 'error');
    const verb = mode === 'finish' ? 'Simulating workout' : 'Staging workout';
    const sourceAction = mode === 'finish' ? 'Simulate Workout' : 'Stage to Today';
    setProgress(true, `${verb} from ${state.selectedDate}…`);
    try {
      const res = await runSerialized(() => callTool('apply_fitnotes_workout', {
        backupName: state.selectedBackup,
        date: state.selectedDate,
        mode,
        device: state.selectedDevice,
        autoSnap: false,
      }, { timeout: 300_000 }));
      ctx.enterLiveMode?.();
      const targetNote = res.appliedClockDate ? `on mocked ${res.appliedClockDate}` : 'on today';
      const droppedItems = Array.isArray(res.droppedItems) ? res.droppedItems : [];
      const dropped = Array.isArray(res.droppedExercises) ? res.droppedExercises : [];
      const baseMsg = mode === 'finish'
        ? `Simulated & finalized ${res.setCount} sets ${targetNote}`
        : `Staged ${res.setCount} sets ${targetNote}`;
      if (droppedItems.length > 0 || dropped.length > 0) {
        await ctx.queueFitnotesImportNotes?.({
          sourceAction,
          backupName: state.selectedBackup,
          dateLabel: state.selectedDate,
          droppedItems,
          droppedExercises: dropped,
          droppedSetCount: Number(res.droppedSetCount || 0),
          importedSummary: baseMsg,
        });
        const droppedCount = droppedItems.length || dropped.length;
        const summary = `${baseMsg} — dropped ${droppedCount} unmatched (queued App Note in Feedback drawer)`;
        showBanner(summary, 'ok');
        showToast(summary, 'ok');
      } else {
        showToast(baseMsg, 'ok');
      }
    } catch (err) {
      const triggerEl = mode === 'finish' ? el.tmFinishTodayBtn : el.tmStageTodayBtn;
      if (err?.details?.droppedItems?.length || err?.details?.droppedExercises?.length) {
        await ctx.queueFitnotesImportNotes?.({
          sourceAction,
          backupName: state.selectedBackup,
          dateLabel: state.selectedDate,
          windowStartDate: err.details.windowStartDate,
          windowEndDate: err.details.windowEndDate,
          droppedItems: err.details.droppedItems || [],
          droppedExercises: err.details.droppedExercises || [],
          droppedSetCount: Number(err.details.droppedSetCount || 0),
          importedSummary: err.message,
        });
        showBanner(`${err.message} — queued App Note in Feedback drawer`, 'error', { action: sourceAction, triggerEl });
      } else {
        showBanner(`${sourceAction} failed: ${err.message}`, 'error', { action: sourceAction, triggerEl });
      }
    } finally {
      setProgress(false);
    }
  }

  el.tmStageTodayBtn.addEventListener('click', () => applyFitnotesToToday('stage'));
  el.tmFinishTodayBtn.addEventListener('click', () => applyFitnotesToToday('finish'));

  el.tmImportWorkoutsBtn?.addEventListener('click', async () => {
    if (!state.selectedBackup || !state.dates.length) return;
    if (!state.selectedDevice) return showToast('Connect an ADB device first', 'error');
    const workoutCount = getImportWorkoutCount();
    if (el.tmImportCountInput) el.tmImportCountInput.value = String(workoutCount);
    renderImportButtonLabel();
    setProgress(true, `Importing latest ${workoutCount} FitNotes workout${workoutCount === 1 ? '' : 's'}…`);
    try {
      const res = await runSerialized(() => callTool('import_fitnotes_workouts', {
        backupName: state.selectedBackup,
        workoutCount,
        overwriteDates: true,
        device: state.selectedDevice,
        route: 'TodayHub',
        autoSnap: false,
      }, { timeout: 300_000 }));
      ctx.enterLiveMode?.();
      const overwritten = Array.isArray(res.overwrittenDates) ? res.overwrittenDates : [];
      const droppedItems = Array.isArray(res.droppedItems) ? res.droppedItems : [];
      const dropped = Array.isArray(res.droppedExercises) ? res.droppedExercises : [];
      const overwriteNote = overwritten.length > 0
        ? ` · overwritten ${overwritten.length} date${overwritten.length === 1 ? '' : 's'}`
        : '';
      const baseMsg = `Imported ${res.importedWorkoutCount} workout${res.importedWorkoutCount === 1 ? '' : 's'} (${res.importedSetCount} sets)${overwriteNote}`;
      if (droppedItems.length > 0 || dropped.length > 0) {
        await ctx.queueFitnotesImportNotes?.({
          sourceAction: 'FitNotes Import',
          backupName: state.selectedBackup,
          windowStartDate: res.windowStartDate,
          windowEndDate: res.windowEndDate,
          requestedWorkoutCount: workoutCount,
          importedWorkoutCount: res.importedWorkoutCount,
          droppedItems,
          droppedExercises: dropped,
          droppedSetCount: Number(res.droppedSetCount || 0),
          importedSummary: baseMsg,
        });
        const droppedCount = droppedItems.length || dropped.length;
        const summary = `${baseMsg} · dropped ${droppedCount} unmatched (queued App Note in Feedback drawer)`;
        showBanner(summary, 'ok');
        showToast(summary, 'ok');
      } else {
        showToast(baseMsg, 'ok');
      }
    } catch (err) {
      if (err?.details?.droppedItems?.length || err?.details?.droppedExercises?.length) {
        await ctx.queueFitnotesImportNotes?.({
          sourceAction: 'FitNotes Import',
          backupName: state.selectedBackup,
          windowStartDate: err.details.windowStartDate,
          windowEndDate: err.details.windowEndDate,
          requestedWorkoutCount: err.details.requestedWorkoutCount || workoutCount,
          droppedItems: err.details.droppedItems || [],
          droppedExercises: err.details.droppedExercises || [],
          droppedSetCount: Number(err.details.droppedSetCount || 0),
          importedSummary: err.message,
        });
        showBanner(`${err.message} — queued App Note in Feedback drawer`, 'error', {
          action: 'Import FitNotes',
          triggerEl: el.tmImportWorkoutsBtn,
        });
      } else {
        showBanner(`Import FitNotes failed: ${err.message}`, 'error', {
          action: 'Import FitNotes',
          triggerEl: el.tmImportWorkoutsBtn,
        });
      }
    } finally {
      setProgress(false);
    }
  });

  el.tmLoadDayBtn.addEventListener('click', async () => {
    if (!state.selectedBackup || !state.selectedDate) return;
    if (!state.selectedDevice) return showToast('Connect an ADB device first', 'error');
    setProgress(true, `Exporting Day T-1 & launching ${state.selectedDate}…`);
    try {
      const route = el.routeSelect.value || 'TodayHub';
      await runSerialized(() => callTool('load_fitnotes_day', {
        backupName: state.selectedBackup,
        date: state.selectedDate,
        device: state.selectedDevice,
        route,
        autoSnap: false,
      }, { timeout: 300_000 }));
      state.lastTimeMachine = { backupName: state.selectedBackup, pinnedClockDate: state.selectedDate, route };
      ctx.enterLiveMode?.();
      showToast(`Loaded Day T ${state.selectedDate} (${route})`, 'ok');
    } catch (err) {
      showBanner(`Time-Machine failed: ${err.message}`, 'error', { action: 'Load Day T', triggerEl: el.tmLoadDayBtn });
    } finally {
      setProgress(false);
    }
  });

  el.jumpRouteBtn.addEventListener('click', async () => {
    const route = el.routeSelect.value;
    if (!route) return;
    if (!state.selectedDevice) return showToast('Connect an ADB device first', 'error');
    setProgress(true, `Jumping to ${route}…`);
    try {
      await runSerialized(() => callTool('jump_route_or_scenario', {
        device: state.selectedDevice,
        route,
        autoSnap: false,
      }));
      ctx.enterLiveMode?.();
      showToast(`Jumped to ${route}`, 'ok');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setProgress(false);
    }
  });

  el.seedScenarioBtn.addEventListener('click', () => {
    const scenarioId = el.scenarioSelect.value;
    if (!scenarioId) return;
    if (!state.selectedDevice) return showToast('Connect an ADB device first', 'error');
    const meta = (state.scenarios || []).find((s) => s.id === scenarioId);
    openConfirmModal({
      title: `Wipe Room DB & Seed "${scenarioId}"?`,
      body: `Seeding "${scenarioId}" WIPES the debug app's Room database and reseeds synthetic fixture data (${meta?.description || 'synthetic state'}). Continue?`,
      confirmLabel: 'Wipe DB & Seed',
      destructive: true,
      onConfirm: async () => {
        setProgress(true, `Seeding scenario ${scenarioId}…`);
        try {
          await runSerialized(() => callTool('jump_route_or_scenario', {
            device: state.selectedDevice,
            scenario: scenarioId,
            route: meta?.recommendedRoute,
            confirmWipe: true,
            autoSnap: false,
          }));
          ctx.enterLiveMode?.();
          showToast(`Seeded scenario ${scenarioId}`, 'ok');
        } catch (err) {
          showToast(err.message, 'error');
        } finally {
          setProgress(false);
        }
      },
    });
  });

  el.clearSimBtn.addEventListener('click', async () => {
    if (!state.selectedDevice) return showToast('Connect an ADB device first', 'error');
    setProgress(true, 'Clearing device sim data…');
    try {
      await runSerialized(() => callTool('clear_device_sim_data', {
        device: state.selectedDevice,
        resetApp: true,
        clearLocalExport: false,
      }));
      state.lastTimeMachine = null;
      lastAppliedPinnedDate = '';
      clockInputDirty = false;
      el.tmClockInput.value = formatLocalIsoDate();
      renderClockStatus();
      showToast('Cleared device sim data & reset MainActivity', 'ok');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setProgress(false);
    }
  });

  el.wipeDbBtn?.addEventListener('click', async () => {
    if (!state.selectedDevice) return showToast('Connect an ADB device first', 'error');
    setProgress(true, 'Wiping Git Good DB & reseeding starter plans…');
    try {
      await runSerialized(() => callTool('wipe_device_db', {
        device: state.selectedDevice,
        route: 'TodayHub',
        autoSnap: false,
      }, { timeout: 60_000 }));
      ctx.enterLiveMode?.();
      showToast('Wiped Git Good DB & reseeded starter plans', 'ok');
    } catch (err) {
      showBanner(`Wipe Git Good DB failed: ${err.message}`, 'error', { action: 'Wipe Git Good DB', triggerEl: el.wipeDbBtn });
    } finally {
      setProgress(false);
    }
  });

  el.deployBtn.addEventListener('click', async () => {
    if (state.deploying) return;
    if (!state.selectedDevice) return showToast('Connect an ADB device first', 'error');
    state.deploying = true;
    el.deployBtn.disabled = true;
    setProgress(true, 'Building & running :app:installDebug…');
    try {
      await runSerialized(() => callTool('deploy_debug', {
        device: state.selectedDevice,
        autoSnap: false,
      }, { timeout: 300_000 }));
      ctx.enterLiveMode?.();
      showToast('Installed & launched debug build!', 'ok');
    } catch (err) {
      showBanner(`Deploy failed: ${err.message}`, 'error', { action: 'Rebuild & Install', triggerEl: el.deployBtn });
    } finally {
      state.deploying = false;
      el.deployBtn.disabled = false;
      setProgress(false);
    }
  });

  ctx.renderTimeMachine = () => {
    renderOverlayToggle();
    renderClockStatus();
    renderBackups();
    renderDates();
    renderImportButtonLabel();
    renderRoutesAndScenarios();
  };
  ctx.selectBackup = selectBackup;
}
