export function initDispatchControls(ctx) {
  const { state, el, showToast, showBanner, callTool } = ctx;

  function applyDispatchCatalog(catalog) {
    if (!catalog || typeof catalog !== 'object') return;
    if (catalog.sidecar) state.dispatch.sidecar = catalog.sidecar;
    if (Array.isArray(catalog.projects)) state.dispatch.projects = catalog.projects;
    if (catalog.models && typeof catalog.models === 'object') state.dispatch.models = catalog.models;
    if (catalog.modelsUpdatedAt !== undefined) state.dispatch.modelsUpdatedAt = catalog.modelsUpdatedAt;
    if (catalog.modelsSource !== undefined) state.dispatch.modelsSource = catalog.modelsSource;
    if (catalog.prefs && typeof catalog.prefs === 'object') state.dispatch.prefs = catalog.prefs;
    if (catalog.selectedProjectMissing !== undefined) {
      state.dispatch.selectedProjectMissing = Boolean(catalog.selectedProjectMissing);
    }
    if (catalog.selectedModelAvailable !== undefined) {
      state.dispatch.selectedModelAvailable = Boolean(catalog.selectedModelAvailable);
    }
    if (catalog.sidecar) {
      state.spawnCapabilities = {
        ...state.spawnCapabilities,
        sidecarAlive: Boolean(catalog.sidecar.alive),
      };
    }
  }

  function renderDispatchControls() {
    const d = state.dispatch;
    const alive = Boolean(d.sidecar?.alive);

    if (el.sidecarStatusDot) {
      el.sidecarStatusDot.className = `sidecar-pill ${alive ? 'online' : 'offline'}`;
      el.sidecarStatusDot.textContent = alive ? 'Sidecar On' : 'Sidecar Off';
      el.sidecarStatusDot.title = alive
        ? 'Git Good Lab Dispatcher sidecar is running'
        : "Sidecar offline — enable 'Git Good Lab Dispatcher' under Plugins → Git Good Lab";
    }

    if (el.refreshCatalogBtn) {
      el.refreshCatalogBtn.disabled = Boolean(d.refreshingCatalog);
      el.refreshCatalogBtn.textContent = d.refreshingCatalog ? '…' : '↻';
    }

    if (el.projectSelect) {
      const selectedProjectId = d.prefs?.selectedProjectId || '';
      const defaultId = d.sidecar?.defaultProjectId || '';
      const defaultProj = (d.projects || []).find((p) => p.id === defaultId);
      el.projectSelect.innerHTML = '';

      const autoOpt = document.createElement('option');
      autoOpt.value = '';
      autoOpt.textContent = defaultProj
        ? `Auto (${defaultProj.label})`
        : 'Workspace Default (Auto)';
      el.projectSelect.appendChild(autoOpt);

      for (const proj of d.projects || []) {
        const opt = document.createElement('option');
        opt.value = proj.id;
        opt.textContent = proj.label;
        opt.title = proj.id;
        el.projectSelect.appendChild(opt);
      }

      if (d.selectedProjectMissing && selectedProjectId) {
        const missingOpt = document.createElement('option');
        missingOpt.value = selectedProjectId;
        missingOpt.textContent = `[Missing] ${selectedProjectId}`;
        el.projectSelect.appendChild(missingOpt);
      }

      el.projectSelect.classList.toggle('invalid', Boolean(d.selectedProjectMissing));
      el.projectSelect.value = selectedProjectId;
    }

    if (el.modelSelect) {
      const selectedModelId = d.prefs?.selectedModelId || 'gemini-4-hydrogen-high';
      const models = d.models || {};
      el.modelSelect.innerHTML = '';

      for (const [id, label] of Object.entries(models)) {
        const opt = document.createElement('option');
        opt.value = id;
        const base = String(label || id);
        opt.textContent = id === 'gemini-4-hydrogen-high' ? `${base} · Coordinator default` : base;
        el.modelSelect.appendChild(opt);
      }

      const available = Object.prototype.hasOwnProperty.call(models, selectedModelId);
      d.selectedModelAvailable = available;
      if (!available && selectedModelId) {
        const unavailOpt = document.createElement('option');
        unavailOpt.value = selectedModelId;
        unavailOpt.textContent = `[Unavailable] ${selectedModelId}`;
        el.modelSelect.appendChild(unavailOpt);
      }

      el.modelSelect.classList.toggle('invalid', !available);
      el.modelSelect.value = selectedModelId;

      if (el.modelCoordinatorHint) {
        const showHint = selectedModelId !== 'gemini-4-hydrogen-high' && Object.prototype.hasOwnProperty.call(models, 'gemini-4-hydrogen-high');
        el.modelCoordinatorHint.classList.toggle('hidden', !showHint);
      }
    }

    if (el.autoInstallSnapToggle) {
      el.autoInstallSnapToggle.checked = d.prefs?.autoInstallAndSnap !== false;
    }

    if (el.lastDispatchPill && el.lastDispatchText) {
      const dispatches = Array.isArray(d.lastDispatch?.dispatches)
        ? d.lastDispatch.dispatches
        : d.lastDispatch
          ? [d.lastDispatch]
          : [];
      if (dispatches.length > 1) {
        const parts = dispatches.map((item) => {
          const shortId = item.conversationId ? item.conversationId.slice(0, 8) : 'chat';
          const lbl = item.label || (item.scope === 'plugin' ? 'Plugin' : 'App');
          return `${lbl}: ${shortId}`;
        });
        el.lastDispatchText.textContent = `✓ Started ${dispatches.length} chats (${parts.join(' · ')})`;
        el.lastDispatchPill.classList.remove('hidden');
      } else if (dispatches.length === 1) {
        const item = dispatches[0];
        const shortId = item.conversationId ? item.conversationId.slice(0, 8) : 'chat';
        const cnt = Number(item.commentCount || 0);
        const scopeLabel = item.scope === 'plugin'
          ? 'plugin'
          : item.scope === 'app'
            ? 'app'
            : `comment${cnt === 1 ? '' : 's'}`;
        el.lastDispatchText.textContent = `✓ Started ${shortId} (${cnt} ${scopeLabel})`;
        el.lastDispatchPill.classList.remove('hidden');
      } else {
        el.lastDispatchPill.classList.add('hidden');
      }
    }
  }

  function setLastDispatch(info) {
    state.dispatch.lastDispatch = info || null;
    renderDispatchControls();
  }

  el.projectSelect?.addEventListener('change', async () => {
    const selectedProjectId = el.projectSelect.value;
    state.dispatch.prefs.selectedProjectId = selectedProjectId;
    const known = !selectedProjectId || state.dispatch.projects.some((p) => p.id === selectedProjectId);
    state.dispatch.selectedProjectMissing = !known;
    renderDispatchControls();
    await callTool('save_dispatch_prefs', { selectedProjectId }, { silentErrorBanner: true }).catch(() => {});
  });

  async function selectModel(selectedModelId) {
    state.dispatch.prefs.selectedModelId = selectedModelId;
    state.dispatch.selectedModelAvailable = Object.prototype.hasOwnProperty.call(
      state.dispatch.models || {},
      selectedModelId,
    );
    renderDispatchControls();
    await callTool('save_dispatch_prefs', { selectedModelId }, { silentErrorBanner: true }).catch(() => {});
  }

  el.modelSelect?.addEventListener('change', () => void selectModel(el.modelSelect.value));
  el.useHydrogenModelBtn?.addEventListener('click', () => void selectModel('gemini-4-hydrogen-high'));

  el.autoInstallSnapToggle?.addEventListener('change', async () => {
    const autoInstallAndSnap = Boolean(el.autoInstallSnapToggle.checked);
    state.dispatch.prefs.autoInstallAndSnap = autoInstallAndSnap;
    await callTool('save_dispatch_prefs', { autoInstallAndSnap }, { silentErrorBanner: true }).catch(() => {});
  });

  el.addProjectBtn?.addEventListener('click', () => {
    if (!el.projectEditForm) return;
    const isHidden = el.projectEditForm.classList.contains('hidden');
    if (isHidden) {
      const currentId = state.dispatch.prefs?.selectedProjectId || '';
      const currentProj = state.dispatch.projects.find((p) => p.id === currentId);
      el.projectIdInput.value = currentId;
      el.projectAliasInput.value = state.dispatch.prefs?.projectAliases?.[currentId] || currentProj?.label || '';
      el.projectEditForm.classList.remove('hidden');
      el.projectIdInput.focus();
    } else {
      el.projectEditForm.classList.add('hidden');
    }
  });

  el.projectCancelBtn?.addEventListener('click', () => {
    el.projectEditForm?.classList.add('hidden');
  });

  el.projectEditForm?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const id = String(el.projectIdInput?.value || '').trim();
    const label = String(el.projectAliasInput?.value || '').trim();
    if (!id) {
      showBanner('Enter a Project UUID to save or rename.', 'error', {
        action: 'Save Project',
        triggerEl: el.projectSaveBtn,
      });
      return;
    }
    try {
      await callTool('save_dispatch_prefs', {
        customProject: { id, label: label || id },
        selectedProjectId: id,
      });
      const catalog = await callTool('get_dispatch_catalog', {}, { silentErrorBanner: true });
      applyDispatchCatalog(catalog);
      el.projectEditForm.classList.add('hidden');
      renderDispatchControls();
      showToast(`Saved project "${label || id}"`, 'ok');
    } catch (err) {
      showBanner(`Save project failed: ${err.message}`, 'error', {
        action: 'Save Project',
        triggerEl: el.projectSaveBtn,
      });
    }
  });

  el.lastDispatchClose?.addEventListener('click', () => {
    setLastDispatch(null);
  });

  el.refreshCatalogBtn?.addEventListener('click', async () => {
    if (state.dispatch.refreshingCatalog) return;
    state.dispatch.refreshingCatalog = true;
    renderDispatchControls();
    const prevUpdatedAt = state.dispatch.modelsUpdatedAt;

    try {
      const res = await callTool(
        'refresh_dispatch_catalog',
        { includeModels: true, projectId: state.dispatch.prefs?.selectedProjectId || '' },
        { silentErrorBanner: true },
      );
      if (res?.catalog) applyDispatchCatalog(res.catalog);
      renderDispatchControls();

      const mr = res?.modelRefresh;
      if (mr?.started) {
        const baseline = mr.beforeUpdatedAt || prevUpdatedAt;
        showToast('Refreshing models…', 'ok');
        const deadline = Date.now() + 35_000;
        let updated = false;
        while (Date.now() < deadline) {
          await new Promise((r) => setTimeout(r, 1_500));
          const polled = await callTool('get_dispatch_catalog', {}, { silentErrorBanner: true }).catch(() => null);
          if (polled) {
            applyDispatchCatalog(polled);
            if (polled.modelsUpdatedAt && polled.modelsUpdatedAt !== baseline) {
              updated = true;
              break;
            }
          }
        }
        renderDispatchControls();
        if (updated) {
          const modelCount = Object.keys(state.dispatch.models || {}).length;
          const projCount = (state.dispatch.projects || []).length;
          showToast(`Refreshed ${modelCount} models & ${projCount} projects`, 'ok');
        } else {
          const projCount = (state.dispatch.projects || []).length;
          showBanner(
            `Projects refreshed (${projCount}), but model catalog refresh timed out waiting for helper agent — cached models kept.`,
            'error',
            { action: 'Refresh Catalog', triggerEl: el.refreshCatalogBtn },
          );
        }
      } else if (mr?.error) {
        showBanner(`Projects refreshed, but model refresh failed: ${mr.error}`, 'error', {
          action: 'Refresh Catalog',
          triggerEl: el.refreshCatalogBtn,
        });
      } else {
        showToast(`Refreshed ${(state.dispatch.projects || []).length} project(s)`, 'ok');
      }
    } catch (err) {
      const latest = await callTool('get_dispatch_catalog', {}, { silentErrorBanner: true }).catch(() => null);
      if (latest) applyDispatchCatalog(latest);
      if (err?.code === 'SIDECAR_OFFLINE') {
        showBanner(
          "Git Good Lab Dispatcher sidecar is offline. Enable 'Git Good Lab Dispatcher' under Plugins → Git Good Lab (customization://gitgood-lab), then click ↻.",
          'error',
          { action: 'Refresh Catalog', triggerEl: el.refreshCatalogBtn },
        );
      } else {
        showBanner(`Refresh catalog failed: ${err.message}`, 'error', {
          action: 'Refresh Catalog',
          triggerEl: el.refreshCatalogBtn,
        });
      }
    } finally {
      state.dispatch.refreshingCatalog = false;
      renderDispatchControls();
    }
  });

  ctx.applyDispatchCatalog = applyDispatchCatalog;
  ctx.renderDispatchControls = renderDispatchControls;
  ctx.setLastDispatch = setLastDispatch;
}
