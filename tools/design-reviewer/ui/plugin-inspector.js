const UTILITY_CLASSES = new Set([
  'btn', 'btn-sm', 'btn-lg', 'btn-ghost', 'btn-icon', 'btn-block',
  'btn-toggle', 'btn-commit', 'btn-xp', 'btn-legendary', 'btn-resume',
  'btn-destructive', 'btn-plugin-restart',
  'hidden', 'active', 'muted', 'mono', 'tabular', 'tiny', 'uppercase',
  'select-input', 'select-sm', 'select-compact', 'text-input',
]);

const STYLE_KEYS = [
  'display', 'position', 'width', 'height', 'padding',
  'gap', 'fontSize', 'color', 'backgroundColor', 'borderColor',
];

function classifyPanel(node) {
  if (!node?.closest) return 'Plugin · Shell';
  if (node.closest('#timeMachineStrip')) return 'Plugin · Time-Machine';
  if (node.closest('#leftShelf')) return 'Plugin · Left Shelf';
  if (node.closest('#feedbackDrawer')) return 'Plugin · Feedback Drawer';
  if (node.closest('#rightDock')) return 'Plugin · Right Dock';
  if (node.closest('#compactTabs')) return 'Plugin · Compact Tabs';
  if (node.closest('#statusBanner')) return 'Plugin · Status Banner';
  if (node.closest('#stage')) return 'Plugin · Stage';
  return 'Plugin · Shell';
}

function specificClasses(node) {
  if (!node?.classList) return [];
  return [...node.classList].filter((c) => c && !UTILITY_CLASSES.has(c)).slice(0, 3);
}

function nthOfTypeSuffix(node, tag) {
  const parent = node.parentElement;
  if (!parent) return '';
  let total = 0;
  let index = 0;
  for (const child of parent.children) {
    if (child.tagName === node.tagName) {
      total += 1;
      if (child === node) index = total;
    }
  }
  return total > 1 && index > 0 ? `${tag}:nth-of-type(${index})` : tag;
}

function buildSelector(node, rootEl) {
  if (!node || node.nodeType !== 1) return '';
  if (node.id) return `#${CSS.escape(node.id)}`.slice(0, 240);

  const parts = [];
  let cur = node;
  while (cur && cur.nodeType === 1) {
    if (cur.id) {
      parts.unshift(`#${CSS.escape(cur.id)}`);
      break;
    }
    const tag = cur.tagName.toLowerCase();
    const classes = specificClasses(cur);
    let seg = classes.length > 0
      ? `${tag}.${classes.map((c) => CSS.escape(c)).join('.')}`
      : nthOfTypeSuffix(cur, tag);
    if (classes.length > 0 && cur.parentElement) {
      const sameClassCount = [...cur.parentElement.children].filter(
        (sib) => sib.tagName === cur.tagName && classes.every((c) => sib.classList.contains(c)),
      ).length;
      if (sameClassCount > 1) {
        seg = nthOfTypeSuffix(cur, seg);
      }
    }
    parts.unshift(seg);
    if (cur === rootEl || parts.length >= 5) break;
    cur = cur.parentElement;
  }

  let selector = parts.join(' > ');
  if (selector.length > 240) {
    selector = parts.slice(-3).join(' > ').slice(0, 240);
  }
  return selector;
}

function buildDesignId(node, selector) {
  if (node.id) return `plugin:#${node.id}`;
  const tag = node.tagName.toLowerCase();
  const classes = specificClasses(node);
  if (classes.length > 0) return `plugin:${tag}.${classes.slice(0, 2).join('.')}`;
  const leaf = selector.split(' > ').pop() || tag;
  return `plugin:${leaf}`.slice(0, 140);
}

function buildLabel(node) {
  const aria = node.getAttribute?.('aria-label')?.trim();
  if (aria) return aria.slice(0, 80);
  const tag = node.tagName.toLowerCase();
  const text = (node.textContent || '').replace(/\s+/g, ' ').trim();
  if (text && text.length <= 42 && !['select', 'section', 'main', 'aside', 'header'].includes(tag)) {
    return `${tag} "${text}"`;
  }
  if (node.id) return `${tag}#${node.id}`;
  const classes = specificClasses(node);
  if (classes.length > 0) return `${tag}.${classes[0]}`;
  const title = node.getAttribute?.('title')?.trim();
  if (title) return `${tag} (${title.slice(0, 48)})`;
  return tag;
}

function buildHtmlSnippet(node) {
  const tag = node.tagName.toLowerCase();
  const attrs = [];
  for (const attr of node.attributes || []) {
    if (attr.name === 'style' || attr.name === 'data-ui-build') continue;
    const val = String(attr.value || '').replace(/\s+/g, ' ').trim();
    const shortVal = val.length > 60 ? `${val.slice(0, 57)}...` : val;
    attrs.push(shortVal ? `${attr.name}="${shortVal}"` : attr.name);
    if (attrs.length >= 6) break;
  }
  const openTag = attrs.length > 0 ? `<${tag} ${attrs.join(' ')}>` : `<${tag}>`;
  let inner = '';
  if (tag !== 'select') {
    const rawText = (node.textContent || '').replace(/\s+/g, ' ').trim();
    if (rawText) inner = rawText.length > 90 ? `${rawText.slice(0, 87)}...` : rawText;
  }
  const snippet = `${openTag}${inner}</${tag}>`;
  return snippet.length > 350 ? `${snippet.slice(0, 347)}...` : snippet;
}

function extractComputedStyles(node) {
  const cs = window.getComputedStyle(node);
  const out = {};
  for (const key of STYLE_KEYS) {
    out[key] = String(cs[key] ?? '').slice(0, 80);
  }
  return out;
}

function roundRect(rect) {
  const left = Math.round(rect.left);
  const top = Math.round(rect.top);
  const width = Math.max(1, Math.round(rect.width));
  const height = Math.max(1, Math.round(rect.height));
  return { left, top, right: left + width, bottom: top + height, width, height };
}

export function initPluginInspector(ctx) {
  const { state, el } = ctx;
  let flashTimer = null;

  function applyHighlightRect(rect) {
    if (!el.pluginSelectedBox) return;
    if (!rect || rect.width <= 0 || rect.height <= 0) {
      el.pluginSelectedBox.classList.add('hidden');
      return;
    }
    el.pluginSelectedBox.style.left = `${Math.round(rect.left)}px`;
    el.pluginSelectedBox.style.top = `${Math.round(rect.top)}px`;
    el.pluginSelectedBox.style.width = `${Math.max(4, Math.round(rect.width))}px`;
    el.pluginSelectedBox.style.height = `${Math.max(4, Math.round(rect.height))}px`;
    el.pluginSelectedBox.classList.remove('hidden');
  }

  function clearPluginHighlight() {
    clearTimeout(flashTimer);
    flashTimer = null;
    el.pluginSelectedBox?.classList.add('hidden');
  }

  function resolveDomElement(targetOrSelector) {
    if (!targetOrSelector) return null;
    if (typeof targetOrSelector === 'object' && targetOrSelector.nodeType === 1) {
      return targetOrSelector.isConnected ? targetOrSelector : null;
    }
    if (typeof targetOrSelector === 'string') {
      try {
        return document.querySelector(targetOrSelector);
      } catch {
        return null;
      }
    }
    return null;
  }

  function autoRevealForTarget(targetOrSelector, resolvedEl) {
    const sel = typeof targetOrSelector === 'string' ? targetOrSelector : '';
    const inLeftShelf =
      Boolean(resolvedEl?.closest?.('#leftShelf, #timeMachineStrip')) ||
      sel.includes('#tm') ||
      sel.includes('leftShelf') ||
      sel.includes('timeMachineStrip');
    const inRightDock =
      Boolean(resolvedEl?.closest?.('#rightDock, #feedbackDrawer')) ||
      sel.includes('rightDock') ||
      sel.includes('feedbackDrawer') ||
      sel.includes('commentsList') ||
      sel.includes('liveDeviceSlot') ||
      sel.includes('drawerLiveCard') ||
      sel.includes('snapCountBadge') ||
      sel.includes('Dispatch');
    const inStage = Boolean(resolvedEl?.closest?.('#stage')) || sel.includes('#stage');

    if (window.innerWidth < 960) {
      if (inLeftShelf) {
        ctx.setCompactTab?.('timemachine');
      } else if (inRightDock) {
        ctx.setCompactTab?.('feedback');
      } else if (inStage) {
        ctx.setCompactTab?.('phone');
      }
    }
  }

  function highlightPluginElement(targetOrSelector, { autoReveal = false, flash = false } = {}) {
    clearTimeout(flashTimer);
    flashTimer = null;

    let resolved = resolveDomElement(targetOrSelector);
    if (autoReveal) {
      autoRevealForTarget(targetOrSelector, resolved);
    }

    const fallbackRect =
      targetOrSelector && typeof targetOrSelector === 'object' && targetOrSelector.nodeType !== 1
        ? targetOrSelector
        : null;

    const placeBox = () => {
      if (!resolved || !resolved.isConnected) {
        resolved = resolveDomElement(targetOrSelector);
      }
      const rect = resolved?.getBoundingClientRect?.();
      if (rect && rect.width > 0 && rect.height > 0) {
        applyHighlightRect(rect);
      } else if (fallbackRect) {
        applyHighlightRect(fallbackRect);
      } else {
        el.pluginSelectedBox?.classList.add('hidden');
        return;
      }
      if (flash) {
        flashTimer = setTimeout(() => {
          el.pluginSelectedBox?.classList.add('hidden');
        }, 2200);
      }
    };

    if (autoReveal) {
      requestAnimationFrame(placeBox);
    } else {
      placeBox();
    }
  }

  function buildPluginCandidate(node, { ancestors = [] } = {}) {
    if (!node || node.nodeType !== 1) return null;
    const tag = node.tagName.toLowerCase();
    const selector = buildSelector(node, el.appShell);
    const designId = buildDesignId(node, selector);
    const panel = classifyPanel(node);
    const rect = typeof node.getBoundingClientRect === 'function'
      ? node.getBoundingClientRect()
      : { left: 0, top: 0, width: 0, height: 0 };
    const rawText = tag === 'select'
      ? ''
      : (node.textContent || '').replace(/\s+/g, ' ').trim().slice(0, 120);
    const computedStyles = typeof window !== 'undefined' && typeof window.getComputedStyle === 'function'
      ? extractComputedStyles(node)
      : {};
    const winW = typeof window !== 'undefined' ? window.innerWidth : 1280;
    const winH = typeof window !== 'undefined' ? window.innerHeight : 800;

    return {
      targetScope: 'plugin',
      designId,
      testTag: node.id ? `#${node.id}` : null,
      ancestorTags: ancestors,
      component: tag,
      label: buildLabel(node),
      textSnippet: rawText,
      bounds: roundRect(rect),
      routeName: panel,
      pluginMeta: {
        selector,
        domId: node.id || null,
        domTag: tag,
        classes: node.classList ? [...node.classList].slice(0, 8) : [],
        panel,
        htmlSnippet: buildHtmlSnippet(node),
        computedStyles,
        viewport: {
          width: winW,
          height: winH,
          layoutMode: winW < 960 ? 'compact' : winW < 1280 ? 'medium' : 'wide',
          compactTab: state.compactTab,
          viewMode: state.viewMode,
        },
      },
    };
  }

  function buildPluginTargetMeta(node) {
    const targetNode = node && node.nodeType === 1 ? node : el.statusBanner;
    if (!targetNode || targetNode.nodeType !== 1) return null;
    const ancestors = [];
    let cur = targetNode.parentElement;
    while (cur && cur.nodeType === 1 && ancestors.length < 6) {
      ancestors.push(cur.id ? `#${cur.id}` : cur.tagName.toLowerCase());
      if (cur === el.appShell) break;
      cur = cur.parentElement;
    }
    return buildPluginCandidate(targetNode, { ancestors });
  }

  function collectPluginCandidates(leafEl) {
    const chain = [];
    let cur = leafEl;
    while (cur && cur.nodeType === 1) {
      chain.push(cur);
      if (cur === el.appShell) break;
      cur = cur.parentElement;
    }

    const seenDesignIds = new Set();
    const candidates = [];

    for (let i = 0; i < chain.length && candidates.length < 8; i += 1) {
      const node = chain[i];
      const tag = node.tagName.toLowerCase();
      if (i > 0 && (tag === 'span' || tag === 'svg' || tag === 'path') && !node.id && specificClasses(node).length === 0) {
        continue;
      }
      const ancestors = chain
        .slice(i + 1)
        .map((anc) => (anc.id ? `#${anc.id}` : anc.tagName.toLowerCase()))
        .slice(0, 6);
      const candidate = buildPluginCandidate(node, { ancestors });
      if (!candidate || seenDesignIds.has(candidate.designId)) continue;
      seenDesignIds.add(candidate.designId);
      candidates.push(candidate);
    }

    return candidates;
  }

  el.appShell?.addEventListener('contextmenu', (e) => {
    if (e.shiftKey) return;
    const targetEl = e.target?.nodeType === 1 ? e.target : e.target?.parentElement;
    if (!targetEl) return;

    if (targetEl.closest('#screenFrame, #commentPopover, #popoverBackdrop, #confirmModalBackdrop, #toast')) {
      return;
    }

    const isTextInput = targetEl.matches(
      'input:not([type="checkbox"]):not([type="radio"]):not([type="button"]):not([type="submit"]), textarea',
    );
    if (isTextInput) {
      const hasSelection =
        typeof targetEl.selectionStart === 'number' &&
        typeof targetEl.selectionEnd === 'number' &&
        targetEl.selectionStart !== targetEl.selectionEnd;
      if (document.activeElement === targetEl || hasSelection) return;
    }

    const sel = window.getSelection?.();
    if (sel && !sel.isCollapsed && targetEl.closest('.comments-list, .modal-body')) {
      return;
    }

    e.preventDefault();
    const candidates = collectPluginCandidates(targetEl);
    if (candidates.length === 0) return;
    highlightPluginElement(targetEl);
    ctx.openPopover?.(candidates, e.clientX, e.clientY);
  });

  ctx.highlightPluginElement = highlightPluginElement;
  ctx.clearPluginHighlight = clearPluginHighlight;
  ctx.buildPluginTargetMeta = buildPluginTargetMeta;
}
