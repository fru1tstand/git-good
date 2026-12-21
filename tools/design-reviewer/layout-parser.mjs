/**
 * Pure layout-tree parser, hit-tester, and agent Markdown prompt generator
 * for `android layout --full` JSON dumps.
 */

const BOUNDS_RE = /^\[\s*(-?\d+)\s*,\s*(-?\d+)\s*\]\[\s*(-?\d+)\s*,\s*(-?\d+)\s*\]$/;
const ROUTE_TAG_PREFIX = 'gg_route:';
const FRAMEWORK_ID_PREFIXES = ['android:id/', 'com.android.systemui:id/'];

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

export function parseLayoutDump(rawInput, { preferredPackage = 'me.fru1t.gitgood' } = {}) {
  const payload = typeof rawInput === 'string' ? extractJsonPayload(rawInput) : rawInput;
  const nodes = [];
  let activeRoute = null;
  let activePackage = '';
  let maxRight = 0;
  let maxBottom = 0;
  let nextId = 1;

  const walkNode = (rawNode, { depth, layer, windowPackage, ancestorTags }) => {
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
      walkNode(child, { depth: depth + 1, layer, windowPackage, ancestorTags: nextAncestors });
    }
  };

  if (Array.isArray(payload) && payload.length > 0 && Array.isArray(payload[0]?.content)) {
    const selectedWindows = selectRelevantWindows(payload, preferredPackage);
    for (const win of selectedWindows) {
      const winBounds = parseBounds(win.bounds);
      if (winBounds) {
        if (winBounds.right > maxRight) maxRight = winBounds.right;
        if (winBounds.bottom > maxBottom) maxBottom = winBounds.bottom;
      }
      if (win.package) activePackage = win.package;
      const layer = Number(win.layer ?? 0);
      for (const root of win.content) {
        walkNode(root, { depth: 0, layer, windowPackage: win.package || '', ancestorTags: [] });
      }
    }
  } else if (Array.isArray(payload)) {
    for (const rawNode of payload) {
      walkNode(rawNode, { depth: 0, layer: 0, windowPackage: '', ancestorTags: [] });
    }
  } else if (payload && typeof payload === 'object') {
    walkNode(payload, { depth: 0, layer: 0, windowPackage: '', ancestorTags: [] });
  }

  return {
    activeRoute: activeRoute || activePackage || 'UnknownScreen',
    activePackage,
    screenSize: { width: maxRight, height: maxBottom },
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

  return deduped;
}

export function buildFeedbackMarkdown(session) {
  const comments = (session?.comments || []).filter((c) => !c.resolved);
  const snapshotsById = new Map((session?.snapshots || []).map((s) => [s.id, s]));

  if (comments.length === 0) {
    return 'No Android design comments yet. Snap a screen and right-click any UI element to add anchored feedback.';
  }

  const lines = [
    '### Git Good — Android UI Design Critique',
    'Please iterate on the Android Compose UI based on these anchored device comments.',
    'Each item includes the Compose `testTag` (greppable across `:feature:*` and `:core:ui-common`), active `NavRoute`, pixel bounds, and snapshot PNG.',
    '',
  ];

  comments.forEach((c, idx) => {
    const snap = snapshotsById.get(c.snapshotId);
    const route = c.routeName || snap?.activeRoute || 'UnknownScreen';
    const deviceLabel = snap?.deviceModel || snap?.deviceSerial || 'Android Device';
    const resolution = snap?.screenSize?.width
      ? `${snap.screenSize.width}×${snap.screenSize.height}`
      : 'unknown';
    const imageRelPath = snap?.annotatedImageRelPath || snap?.imageRelPath || '';

    lines.push(`${idx + 1}. **[ID: \`${c.designId}\`]** (${route} · ${c.component} — ${c.label})`);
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
      lines.push(
        `   - **Screen / Bounds:** \`${deviceLabel}\` (\`${resolution}\`) · \`[${b.left},${b.top}][${b.right},${b.bottom}]\` (${b.width}×${b.height}px)`,
      );
    }
    if (imageRelPath) {
      lines.push(`   - **Snapshot:** \`${imageRelPath}\``);
    }
    lines.push(`   - **Comment:** ${c.text}`);
    lines.push('');
  });

  return lines.join('\n').trim() + '\n';
}

function inferFoldPosture(widthPx, heightPx) {
  if (!widthPx || !heightPx) return 'phone';
  const ratio = widthPx / heightPx;
  if (ratio >= 0.72) return 'unfolded';
  if (ratio <= 0.45) return 'folded';
  return 'phone';
}

export function buildFeedbackJson(session, { includeResolved = false } = {}) {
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
      const widthPx = snap?.screenSize?.width || 0;
      const heightPx = snap?.screenSize?.height || 0;
      const density = snap?.density || 2.75;
      const widthDp = widthPx ? Math.round(widthPx / density) : 0;
      const heightDp = heightPx ? Math.round(heightPx / density) : 0;

      return {
        uid: c.uid,
        route,
        testTag: c.testTag || c.designId || '',
        ancestorTags: c.ancestorTags || [],
        component: c.component || '',
        label: c.label || '',
        textSnippet: c.textSnippet || '',
        bounds: c.bounds || null,
        viewport: {
          widthPx,
          heightPx,
          widthDp,
          heightDp,
          density,
          foldPosture: inferFoldPosture(widthPx, heightPx),
        },
        stateSnapshot: {
          uiStateHint: snap?.activeRoute ? `Captured on ${snap.activeRoute}` : 'Captured from live device',
        },
        comment: c.text || '',
        screenshotPath: snap?.annotatedImageRelPath || snap?.imageRelPath || '',
        timestamp: c.createdAt || snap?.createdAt || '',
        resolved: Boolean(c.resolved),
      };
    }),
  };
}
