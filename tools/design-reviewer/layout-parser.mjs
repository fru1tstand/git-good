/**
 * Pure layout-tree parser, hit-tester, and agent Markdown/JSON prompt generator
 * for `android layout --full` JSON dumps.
 *
 * NOTE: Imported by both Node (`server.mjs`, `mcp-server.mjs`) and the browser
 * (`public/app.js`), so this file MUST stay 100% browser-safe (no `node:*` imports).
 */

const BOUNDS_RE = /^\[\s*(-?\d+)\s*,\s*(-?\d+)\s*\]\[\s*(-?\d+)\s*,\s*(-?\d+)\s*\]$/;
const ROUTE_TAG_PREFIX = 'gg_route:';
const DEBUG_OVERLAY_PREFIX = 'debug_overlay_';
const FRAMEWORK_ID_PREFIXES = ['android:id/', 'com.android.systemui:id/'];
const ISO_DATE_RE = /\b(\d{4}-\d{2}-\d{2})\b/;
const QUEUE_REMAINING_RE = /\b(\d+)\s+(?:left|remaining)\b/i;

export function parseBounds(boundsStr) {
  if (typeof boundsStr !== 'string') return null;
  const match = BOUNDS_RE.exec(boundsStr.trim());
  if (!match) return null;
  const left = Number(match[1]);
  const top = Number(match[2]);
  const right = Number(match[3]);
  const bottom = Number(match[4]);
  const width = Math.max(0, right - left);
  const height = Math.max(0, bottom - top);
  return { left, top, right, bottom, width, height, area: width * height };
}

export function extractJsonPayload(raw) {
  if (typeof raw !== 'string') return raw;
  const trimmed = raw.trim();
  if (!trimmed) return [];
  const firstBracket = trimmed.indexOf('[');
  const firstBrace = trimmed.indexOf('{');
  let start = -1;
  if (firstBracket !== -1 && firstBrace !== -1) {
    start = Math.min(firstBracket, firstBrace);
  } else {
    start = Math.max(firstBracket, firstBrace);
  }
  if (start === -1) {
    throw new Error('No JSON array or object found in layout dump');
  }
  return JSON.parse(trimmed.slice(start));
}

export function shortClassName(fullClass) {
  if (!fullClass || typeof fullClass !== 'string') return 'View';
  const parts = fullClass.split('.');
  return parts[parts.length - 1] || fullClass;
}

export function slugifyText(str) {
  return (str || '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 32);
}

function normalizeTestTag(rawResourceId) {
  if (!rawResourceId || typeof rawResourceId !== 'string') return '';
  if (FRAMEWORK_ID_PREFIXES.some((prefix) => rawResourceId.startsWith(prefix))) {
    return '';
  }
  const stripped = rawResourceId.includes(':id/')
    ? rawResourceId.slice(rawResourceId.indexOf(':id/') + 4)
    : rawResourceId;
  if (stripped.startsWith(ROUTE_TAG_PREFIX)) return '';
  return stripped;
}

function extractRouteFromResourceId(rawResourceId) {
  if (!rawResourceId || typeof rawResourceId !== 'string') return null;
  const idx = rawResourceId.indexOf(ROUTE_TAG_PREFIX);
  if (idx === -1) return null;
  const route = rawResourceId.slice(idx + ROUTE_TAG_PREFIX.length).trim();
  return route || null;
}

function isDebugOverlayNode(node) {
  if (!node) return false;
  if (node.testTag && node.testTag.startsWith(DEBUG_OVERLAY_PREFIX)) return true;
  if (Array.isArray(node.ancestorTags)) {
    return node.ancestorTags.some((t) => t.startsWith(DEBUG_OVERLAY_PREFIX));
  }
  return false;
}

function selectRelevantWindows(windows, preferredPackage = 'me.fru1t.gitgood') {
  const valid = windows.filter((w) => w && Array.isArray(w.content) && w.content.length > 0);
  if (valid.length === 0) return [];

  const preferred = valid.filter((w) => w.package === preferredPackage);
  if (preferred.length > 0) {
    return preferred.sort((a, b) => (a.layer ?? 0) - (b.layer ?? 0));
  }

  const appWindows = valid.filter((w) => (w.type || '').toUpperCase() === 'APPLICATION');
  if (appWindows.length > 0) {
    return appWindows.sort((a, b) => (a.layer ?? 0) - (b.layer ?? 0));
  }

  return valid.sort((a, b) => (a.layer ?? 0) - (b.layer ?? 0));
}

function extractDebugStateFromNodes(nodes) {
  let pinnedClockDate = null;
  let queueRemaining = null;
  const snippets = [];

  for (const node of nodes) {
    if (!isDebugOverlayNode(node)) continue;
    const text = node.text || node.contentDesc || '';
    if (!text) continue;
    if (!snippets.includes(text)) snippets.push(text);
    if (!pinnedClockDate) {
      const dm = ISO_DATE_RE.exec(text);
      if (dm) pinnedClockDate = dm[1];
    }
    if (queueRemaining === null) {
      const qm = QUEUE_REMAINING_RE.exec(text);
      if (qm) queueRemaining = Number.parseInt(qm[1], 10);
    }
  }

  if (!pinnedClockDate && queueRemaining === null && snippets.length === 0) {
    return null;
  }

  return {
    pinnedClockDate,
    queueRemaining,
    overlayText: snippets.slice(0, 3).join(' | '),
  };
}

export function parseLayoutDump(rawInput, { preferredPackage = 'me.fru1t.gitgood' } = {}) {
  const payload = typeof rawInput === 'string' ? extractJsonPayload(rawInput) : rawInput;
  const nodes = [];
  let activeRoute = null;
  let activePackage = '';
  let maxRight = 0;
  let maxBottom = 0;
  let nextId = 1;
  let systemUiOnly = false;

  const walkNode = (rawNode, { depth, layer, inDialogWindow = false, windowPackage, ancestorTags }) => {
    if (!rawNode || typeof rawNode !== 'object') return;
    const rawResourceId = String(rawNode['resource-id'] ?? rawNode.resourceId ?? '').trim();
    const detectedRoute = extractRouteFromResourceId(rawResourceId);
    if (detectedRoute) activeRoute = detectedRoute;

    const bounds = parseBounds(rawNode.bounds);
    if (bounds) {
      if (bounds.right > maxRight) maxRight = bounds.right;
      if (bounds.bottom > maxBottom) maxBottom = bounds.bottom;
    }

    const testTag = normalizeTestTag(rawResourceId);
    const text = String(rawNode.text ?? '').replace(/\s+/g, ' ').trim();
    const contentDesc = String(rawNode['content-desc'] ?? rawNode.contentDesc ?? '').replace(/\s+/g, ' ').trim();
    const className = shortClassName(rawNode.class ?? rawNode.className ?? '');
    const interactions = Array.isArray(rawNode.interactions) ? rawNode.interactions : [];
    const state = Array.isArray(rawNode.state) ? rawNode.state : [];
    const offScreen = rawNode['off-screen'] === true || rawNode.offScreen === true;
    const isRouteRoot = detectedRoute !== null;

    if (bounds && bounds.width > 0 && bounds.height > 0 && !offScreen && !isRouteRoot) {
      nodes.push({
        id: `n${nextId++}`,
        depth,
        layer,
        inDialogWindow: Boolean(inDialogWindow),
        windowPackage,
        className,
        rawClass: String(rawNode.class ?? rawNode.className ?? ''),
        resourceId: rawResourceId,
        testTag,
        text,
        contentDesc,
        interactions,
        state,
        bounds,
        ancestorTags: [...ancestorTags],
      });
    }

    const nextAncestors = testTag ? [testTag, ...ancestorTags] : ancestorTags;
    const children = Array.isArray(rawNode.children) ? rawNode.children : [];
    for (const child of children) {
      walkNode(child, { depth: depth + 1, layer, inDialogWindow, windowPackage, ancestorTags: nextAncestors });
    }
  };

  if (Array.isArray(payload) && payload.length > 0 && Array.isArray(payload[0]?.content)) {
    const selectedWindows = selectRelevantWindows(payload, preferredPackage);
    systemUiOnly = Boolean(
      selectedWindows.length > 0 &&
        !selectedWindows.some((w) => w.package === preferredPackage || (w.type || '').toUpperCase() === 'APPLICATION') &&
        selectedWindows.every((w) => w.package === 'com.android.systemui'),
    );
    const baseLayer = Number(selectedWindows[0]?.layer ?? 0);
    for (const win of selectedWindows) {
      const winBounds = parseBounds(win.bounds);
      if (winBounds) {
        if (winBounds.right > maxRight) maxRight = winBounds.right;
        if (winBounds.bottom > maxBottom) maxBottom = winBounds.bottom;
      }
      if (win.package) activePackage = win.package;
      const layer = Number(win.layer ?? 0);
      const inDialogWindow = selectedWindows.length > 1 && layer > baseLayer;
      for (const root of win.content) {
        walkNode(root, { depth: 0, layer, inDialogWindow, windowPackage: win.package || '', ancestorTags: [] });
      }
    }
  } else if (Array.isArray(payload)) {
    for (const rawNode of payload) {
      walkNode(rawNode, { depth: 0, layer: 0, inDialogWindow: false, windowPackage: '', ancestorTags: [] });
    }
  } else if (payload && typeof payload === 'object') {
    walkNode(payload, { depth: 0, layer: 0, inDialogWindow: false, windowPackage: '', ancestorTags: [] });
  }

  return {
    activeRoute: activeRoute || 'UnknownScreen',
    activePackage,
    systemUiOnly: Boolean(systemUiOnly),
    screenSize: { width: maxRight, height: maxBottom },
    debugState: extractDebugStateFromNodes(nodes),
    nodes,
  };
}

function isMeaningfulNode(node, screenArea) {
  const hasMetadata = Boolean(
    node.testTag || node.text || node.contentDesc || node.interactions.length > 0,
  );
  if (hasMetadata) return true;
  // Drop giant anonymous wrappers covering >= 90% of the screen
  if (screenArea > 0 && node.bounds.area >= screenArea * 0.9) return false;
  return true;
}

export function buildTargetDescriptor(node, routeName) {
  const snippet = (node.text || node.contentDesc || '').slice(0, 64);
  const nearestAncestor = node.ancestorTags?.[0] || '';
  const hasTag = Boolean(node.testTag);

  let designId;
  if (hasTag) {
    designId = node.testTag;
  } else {
    const prefix = nearestAncestor || routeName || 'screen';
    const slug = slugifyText(snippet) || `${node.bounds.left}x${node.bounds.top}`;
    designId = `${prefix}.${node.className.toLowerCase()}:${slug}`;
  }

  const label = snippet
    ? `${node.className}: "${snippet.length > 42 ? `${snippet.slice(0, 42)}…` : snippet}"`
    : hasTag
      ? node.testTag
      : `${node.className} (${node.bounds.width}×${node.bounds.height})`;

  const component = hasTag
    ? `${node.className} [${node.testTag}]`
    : nearestAncestor
      ? `${node.className} in ${nearestAncestor}`
      : node.className;

  return {
    nodeId: node.id,
    designId,
    testTag: node.testTag || null,
    ancestorTags: node.ancestorTags || [],
    component,
    label,
    className: node.className,
    textSnippet: snippet,
    contentDesc: node.contentDesc || '',
    interactions: node.interactions || [],
    bounds: node.bounds,
    routeName: routeName || 'UnknownScreen',
  };
}

export function hitTestLayout(parsed, x, y) {
  const nodes = parsed?.nodes || [];
  const screenArea = (parsed?.screenSize?.width || 0) * (parsed?.screenSize?.height || 0);

  const hits = nodes.filter(
    (n) =>
      x >= n.bounds.left &&
      x <= n.bounds.right &&
      y >= n.bounds.top &&
      y <= n.bounds.bottom &&
      isMeaningfulNode(n, screenArea),
  );

  hits.sort((a, b) => {
    // Demote floating Time-Machine debug overlay nodes below normal app content
    const dbgA = isDebugOverlayNode(a) ? 1 : 0;
    const dbgB = isDebugOverlayNode(b) ? 1 : 0;
    if (dbgA !== dbgB) return dbgA - dbgB;
    if (b.layer !== a.layer) return b.layer - a.layer;
    if (a.bounds.area !== b.bounds.area) return a.bounds.area - b.bounds.area;
    if (b.depth !== a.depth) return b.depth - a.depth;
    const scoreA = (a.testTag ? 4 : 0) + (a.text || a.contentDesc ? 2 : 0) + (a.interactions.length ? 1 : 0);
    const scoreB = (b.testTag ? 4 : 0) + (b.text || b.contentDesc ? 2 : 0) + (b.interactions.length ? 1 : 0);
    return scoreB - scoreA;
  });

  // Deduplicate exact same bounds+tag+text wrappers while preserving specificity order
  const seen = new Set();
  const deduped = [];
  for (const node of hits) {
    const key = `${node.bounds.left},${node.bounds.top},${node.bounds.right},${node.bounds.bottom}|${node.testTag}|${node.text}|${node.contentDesc}`;
    if (seen.has(key)) continue;
    seen.add(key);
    deduped.push(buildTargetDescriptor(node, parsed.activeRoute));
  }

  // Promote the tightest immediately enclosing tagged control above an untagged inner leaf
  // (e.g. Button [today_start_cta] over its inner untagged TextView), keeping the leaf in chips.
  if (deduped.length > 1 && !deduped[0].testTag) {
    const nearestTag = deduped[0].ancestorTags?.[0];
    if (nearestTag && !nearestTag.startsWith(DEBUG_OVERLAY_PREFIX)) {
      const taggedIdx = deduped.findIndex(
        (cand, idx) =>
          idx > 0 &&
          cand.testTag === nearestTag &&
          (screenArea === 0 || (cand.bounds?.area || 0) <= screenArea * 0.35),
      );
      if (taggedIdx > 0) {
        const [promoted] = deduped.splice(taggedIdx, 1);
        deduped.unshift(promoted);
      }
    }
  }

  return deduped;
}

function inferFoldPosture(widthPx, heightPx) {
  if (!widthPx || !heightPx) return 'phone';
  const ratio = widthPx / heightPx;
  if (ratio >= 0.72) return 'unfolded';
  if (ratio <= 0.45) return 'folded';
  return 'phone';
}

function buildViewport(snap) {
  const widthPx = snap?.screenSize?.width || 0;
  const heightPx = snap?.screenSize?.height || 0;
  const density = Number.isFinite(snap?.density) && snap.density > 0 ? snap.density : 2.75;
  const widthDp = widthPx ? Math.round(widthPx / density) : 0;
  const heightDp = heightPx ? Math.round(heightPx / density) : 0;
  return {
    widthPx,
    heightPx,
    widthDp,
    heightDp,
    density: Number(density.toFixed(3)),
    foldPosture: inferFoldPosture(widthPx, heightPx),
  };
}

function buildStateSnapshot(snap, rawRoute) {
  const ctx = snap?.stateContext && typeof snap.stateContext === 'object' ? snap.stateContext : null;
  const dbg = snap?.debugState && typeof snap.debugState === 'object' ? snap.debugState : null;
  const stateSnapshot = {
    ...(ctx || {}),
    uiStateHint:
      ctx?.uiStateHint ||
      (rawRoute ? `Captured on ${rawRoute}` : 'Captured from live device'),
  };
  if (!stateSnapshot.pinnedClockDate && dbg?.pinnedClockDate) {
    stateSnapshot.pinnedClockDate = dbg.pinnedClockDate;
  }
  if (stateSnapshot.queueRemaining == null && Number.isInteger(dbg?.queueRemaining)) {
    stateSnapshot.queueRemaining = dbg.queueRemaining;
  }
  if (!stateSnapshot.debugOverlay && dbg?.overlayText) {
    stateSnapshot.debugOverlay = dbg.overlayText;
  }
  return stateSnapshot;
}

function resolveCommentMeta(comment, route, resolveTarget) {
  if (typeof resolveTarget === 'function') {
    try {
      const resolved = resolveTarget({
        routeName: route,
        testTag: comment.testTag || null,
        ancestorTags: comment.ancestorTags || [],
        designId: comment.designId || '',
      });
      if (resolved) return resolved;
    } catch {
      // Fall back to cached fields on comment
    }
  }
  return {
    module: comment.module || null,
    screenFiles: Array.isArray(comment.screenFiles) ? comment.screenFiles : [],
    previewsFiles: Array.isArray(comment.previewsFiles) ? comment.previewsFiles : [],
    prototypeRef: comment.prototypeRef || null,
    docRefs: Array.isArray(comment.docRefs) ? comment.docRefs : [],
    sourceLocation: comment.sourceLocation || null,
    sourceMatchKind: comment.sourceMatchKind || null,
    matchedTag: comment.matchedTag || null,
  };
}

export function buildFeedbackMarkdown(session, { resolveTarget } = {}) {
  const comments = (session?.comments || []).filter((c) => !c.resolved);
  const snapshotsById = new Map((session?.snapshots || []).map((s) => [s.id, s]));

  if (comments.length === 0) {
    return 'No Android design comments yet. Snap a screen and right-click any UI element to add anchored feedback.';
  }

  const lines = [
    '### Git Good — Android UI Design Critique',
    'Please iterate on the Android Compose UI based on these anchored device comments.',
    'Comments are grouped by captured screen with resolved Kotlin files, prototype/spec pointers, `testTag`s, bounds, and annotated screenshots.',
    '',
  ];

  // Group comments by snapshotId (preserving insertion order and global 1-based numbering)
  const groups = [];
  const groupByKey = new Map();
  comments.forEach((c, idx) => {
    const snap = snapshotsById.get(c.snapshotId);
    const route = c.routeName || snap?.activeRoute || 'UnknownScreen';
    const key = c.snapshotId || `route:${route}`;
    if (!groupByKey.has(key)) {
      const group = { key, snap, route, entries: [] };
      groupByKey.set(key, group);
      groups.push(group);
    }
    const meta = resolveCommentMeta(c, route, resolveTarget);
    groupByKey.get(key).entries.push({ c, num: idx + 1, meta });
  });

  for (const group of groups) {
    const { snap, route, entries } = group;
    const firstMeta = entries[0]?.meta || {};
    const deviceLabel = snap?.deviceModel || snap?.deviceSerial || 'Android Device';
    const vp = buildViewport(snap);
    const resLabel = vp.widthPx
      ? `${vp.widthPx}×${vp.heightPx}px (${vp.widthDp}×${vp.heightDp}dp · ${vp.foldPosture})`
      : 'unknown';
    const imageRelPath = snap?.annotatedImageRelPath || snap?.imageRelPath || '';

    const headingTitle = firstMeta.title ? `${route} — ${firstMeta.title}` : route;
    lines.push(`#### Screen: \`${headingTitle}\``);
    lines.push(`- **Device / Viewport:** \`${deviceLabel}\` · \`${resLabel}\``);
    const pinnedDate = snap?.stateContext?.pinnedClockDate || snap?.debugState?.pinnedClockDate;
    const queueRem = snap?.stateContext?.queueRemaining ?? snap?.debugState?.queueRemaining;
    if (pinnedDate) {
      const qStr = Number.isInteger(queueRem) ? ` · ${queueRem} sets remaining` : '';
      lines.push(`- **Time-Machine State:** \`${pinnedDate}\`${qStr}`);
    }
    if (firstMeta.module || firstMeta.screenFiles?.length) {
      const modPrefix = firstMeta.module ? `\`${firstMeta.module}\` — ` : '';
      const filesList = (firstMeta.screenFiles || []).map((f) => `\`${f}\``).join(', ');
      lines.push(`- **Screen Files:** ${modPrefix}${filesList || '(resolve via docs/CODEBASE_MAP.md)'}`);
    }
    if (firstMeta.previewsFiles?.length) {
      lines.push(`- **Previews:** ${firstMeta.previewsFiles.map((f) => `\`${f}\``).join(', ')}`);
    }
    const protoRefs = [...new Set(entries.map((e) => e.meta?.prototypeRef).filter(Boolean))];
    if (protoRefs.length > 0) {
      lines.push(`- **Prototype:** ${protoRefs.map((r) => `\`${r}\``).join(' · ')}`);
    }
    if (firstMeta.docRefs?.length) {
      lines.push(`- **Correlated Specs:** ${firstMeta.docRefs.map((r) => `\`${r}\``).join(' · ')}`);
    }
    if (imageRelPath) {
      lines.push(`- **Snapshot:** \`${imageRelPath}\``);
    }
    lines.push('');

    for (const { c, num, meta } of entries) {
      lines.push(`${num}. **[ID: \`${c.designId}\`]** (${c.component} — ${c.label})`);
      if (meta.sourceLocation) {
        const matchNote =
          meta.sourceMatchKind === 'ancestor' && meta.matchedTag
            ? ` *(via ancestor \`${meta.matchedTag}\`)*`
            : meta.sourceMatchKind === 'prefix'
              ? ' *(dynamic tag prefix)*'
              : '';
        lines.push(`   - **Source:** \`${meta.sourceLocation}\`${matchNote}`);
      }
      if (c.testTag) {
        lines.push(`   - **Compose testTag:** \`${c.testTag}\``);
      }
      if (c.ancestorTags && c.ancestorTags.length > 0) {
        lines.push(`   - **Ancestor testTags:** ${c.ancestorTags.map((t) => `\`${t}\``).join(' → ')}`);
      }
      if (c.textSnippet) {
        lines.push(`   - **Visible Text:** \`${c.textSnippet}\``);
      }
      if (c.bounds) {
        const b = c.bounds;
        lines.push(`   - **Bounds:** \`[${b.left},${b.top}][${b.right},${b.bottom}]\` (${b.width}×${b.height}px)`);
      }
      lines.push(`   - **Comment:** ${c.text}`);
      lines.push('');
    }
  }

  return lines.join('\n').trim() + '\n';
}

export function buildFeedbackJson(session, { includeResolved = false, resolveTarget } = {}) {
  const allComments = session?.comments || [];
  const comments = includeResolved ? allComments : allComments.filter((c) => !c.resolved);
  const snapshotsById = new Map((session?.snapshots || []).map((s) => [s.id, s]));
  const firstSnap = session?.snapshots?.[0] || null;

  return {
    schema: 'gitgood-feedback/v1',
    capturedAt: new Date().toISOString(),
    appVersion: 'debug',
    deviceModel: firstSnap?.deviceModel || firstSnap?.deviceSerial || 'Android Device',
    items: comments.map((c) => {
      const snap = snapshotsById.get(c.snapshotId);
      const rawRoute = c.routeName || snap?.activeRoute || 'UnknownScreen';
      const route = rawRoute.startsWith(ROUTE_TAG_PREFIX) ? rawRoute : `${ROUTE_TAG_PREFIX}${rawRoute}`;
      const meta = resolveCommentMeta(c, rawRoute, resolveTarget);

      return {
        uid: c.uid,
        route,
        module: meta.module || '',
        screenFiles: meta.screenFiles || [],
        previewsFiles: meta.previewsFiles || [],
        prototypeRef: meta.prototypeRef || '',
        docRefs: meta.docRefs || [],
        testTag: c.testTag || c.designId || '',
        sourceLocation: meta.sourceLocation || '',
        sourceMatchKind: meta.sourceMatchKind || '',
        ancestorTags: c.ancestorTags || [],
        component: c.component || '',
        label: c.label || '',
        textSnippet: c.textSnippet || '',
        bounds: c.bounds || null,
        viewport: buildViewport(snap),
        stateSnapshot: buildStateSnapshot(snap, rawRoute),
        comment: c.text || '',
        screenshotPath: snap?.annotatedImageRelPath || snap?.imageRelPath || '',
        timestamp: c.createdAt || snap?.createdAt || '',
        resolved: Boolean(c.resolved),
      };
    }),
  };
}
