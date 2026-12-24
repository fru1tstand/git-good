export function initTimeMachineBar(ctx) {
  const { state, el, showToast, showBanner, runSerialized, callTool, openConfirmModal } = ctx;

  function setProgress(active, text = '') {
    state.timeMachineBusy = active;
    el.tmProgressBar.classList.toggle('hidden', !active);
    el.tmProgressText.textContent = text;
    el.tmLoadDayBtn.disabled = active || !state.selectedBackup || !state.selectedDate;
    el.jumpRouteBtn.disabled = active || !el.routeSelect.value;
    el.seedScenarioBtn.disabled = active || !el.scenarioSelect.value;
    el.clearSimBtn.disabled = active;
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
    el.tmLoadDayBtn.disabled = !state.selectedDate || state.timeMachineBusy;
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
      showBanner(`Time-Machine failed: ${err.message}`, 'error');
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
      showToast('Cleared device sim data & reset MainActivity', 'ok');
    } catch (err) {
      showToast(err.message, 'error');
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
      showBanner(`Deploy failed: ${err.message}`, 'error');
    } finally {
      state.deploying = false;
      el.deployBtn.disabled = false;
      setProgress(false);
    }
  });

  ctx.renderTimeMachine = () => {
    renderBackups();
    renderDates();
    renderRoutesAndScenarios();
  };
  ctx.selectBackup = selectBackup;
}
