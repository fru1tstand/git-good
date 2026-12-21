#!/usr/bin/env node
/**
 * Git Good — Zero-Dependency Stdio MCP Server for Android Design Reviewer
 *
 * Exposes `.design-review/session.json` directly to Antigravity so agents can
 * list open comments, inspect snapshot paths, and mark items resolved without
 * manual copy-paste.
 */

import fs from 'node:fs';
import path from 'node:path';
import readline from 'node:readline';
import { fileURLToPath } from 'node:url';
import { buildFeedbackJson, buildFeedbackMarkdown } from './layout-parser.mjs';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const DEFAULT_REPO_ROOT = path.resolve(__dirname, '../..');

function resolvePaths(reviewDirOverride) {
  const reviewDir = reviewDirOverride || path.join(DEFAULT_REPO_ROOT, '.design-review');
  return {
    reviewDir,
    sessionFile: path.join(reviewDir, 'session.json'),
    feedbackMdFile: path.join(reviewDir, 'feedback.md'),
    feedbackJsonFile: path.join(reviewDir, 'feedback.json'),
  };
}

function loadSession(paths) {
  if (!fs.existsSync(paths.sessionFile)) {
    return { snapshots: [], comments: [] };
  }
  const parsed = JSON.parse(fs.readFileSync(paths.sessionFile, 'utf8'));
  return {
    snapshots: Array.isArray(parsed.snapshots) ? parsed.snapshots : [],
    comments: Array.isArray(parsed.comments) ? parsed.comments : [],
  };
}

function persistSession(paths, session) {
  fs.mkdirSync(paths.reviewDir, { recursive: true });
  fs.writeFileSync(paths.sessionFile, JSON.stringify(session, null, 2), 'utf8');
  fs.writeFileSync(paths.feedbackMdFile, buildFeedbackMarkdown(session), 'utf8');
  fs.writeFileSync(paths.feedbackJsonFile, JSON.stringify(buildFeedbackJson(session), null, 2), 'utf8');
}

const TOOLS = [
  {
    name: 'list_open_comments',
    description: 'Return open (unresolved) gitgood-feedback/v1 comments from .design-review/session.json.',
    inputSchema: {
      type: 'object',
      properties: {
        includeResolved: { type: 'boolean', description: 'Include resolved comments as well (default false).' },
      },
    },
  },
  {
    name: 'get_snapshot_info',
    description: 'Return device, route, resolution, and PNG paths for a captured design-review snapshot.',
    inputSchema: {
      type: 'object',
      properties: {
        snapshotId: { type: 'string', description: 'Snapshot ID (e.g. snap_...). Omit to list all snapshots.' },
      },
    },
  },
  {
    name: 'mark_comment_resolved',
    description: 'Mark a design-review comment resolved and re-sync .design-review/feedback.md and feedback.json.',
    inputSchema: {
      type: 'object',
      required: ['uid'],
      properties: {
        uid: { type: 'string', description: 'Comment uid to resolve.' },
        resolutionNote: { type: 'string', description: 'Short summary of the fix applied.' },
      },
    },
  },
];

export function handleRpcRequest(msg, { reviewDir } = {}) {
  const paths = resolvePaths(reviewDir);
  if (!msg || typeof msg !== 'object') return null;

  if (msg.method === 'initialize') {
    return {
      jsonrpc: '2.0',
      id: msg.id,
      result: {
        protocolVersion: '2024-11-05',
        capabilities: { tools: {} },
        serverInfo: { name: 'gitgood-design-reviewer', version: '1.0.0' },
      },
    };
  }

  if (msg.method === 'notifications/initialized') {
    return null;
  }

  if (msg.method === 'tools/list') {
    return { jsonrpc: '2.0', id: msg.id, result: { tools: TOOLS } };
  }

  if (msg.method === 'tools/call') {
    const toolName = msg.params?.name;
    const args = msg.params?.arguments || {};
    const session = loadSession(paths);

    if (toolName === 'list_open_comments') {
      const bundle = buildFeedbackJson(session, { includeResolved: Boolean(args.includeResolved) });
      return {
        jsonrpc: '2.0',
        id: msg.id,
        result: { content: [{ type: 'text', text: JSON.stringify(bundle, null, 2) }] },
      };
    }

    if (toolName === 'get_snapshot_info') {
      const snaps = args.snapshotId
        ? session.snapshots.filter((s) => s.id === args.snapshotId)
        : session.snapshots;
      const summary = snaps.map((s) => ({
        id: s.id,
        activeRoute: s.activeRoute,
        deviceModel: s.deviceModel || s.deviceSerial || '',
        screenSize: s.screenSize,
        imageRelPath: s.imageRelPath || '',
        annotatedImageRelPath: s.annotatedImageRelPath || '',
        nodeCount: Array.isArray(s.nodes) ? s.nodes.length : 0,
      }));
      return {
        jsonrpc: '2.0',
        id: msg.id,
        result: { content: [{ type: 'text', text: JSON.stringify({ snapshots: summary }, null, 2) }] },
      };
    }

    if (toolName === 'mark_comment_resolved') {
      const target = session.comments.find((c) => c.uid === args.uid);
      if (!target) {
        return {
          jsonrpc: '2.0',
          id: msg.id,
          result: { isError: true, content: [{ type: 'text', text: `Comment uid '${args.uid}' not found.` }] },
        };
      }
      target.resolved = true;
      target.resolvedAt = new Date().toISOString();
      if (args.resolutionNote) target.resolutionNote = String(args.resolutionNote);
      persistSession(paths, session);
      return {
        jsonrpc: '2.0',
        id: msg.id,
        result: {
          content: [{ type: 'text', text: JSON.stringify({ ok: true, uid: target.uid, resolved: true }) }],
        },
      };
    }

    return {
      jsonrpc: '2.0',
      id: msg.id,
      error: { code: -32601, message: `Unknown tool: ${toolName}` },
    };
  }

  return {
    jsonrpc: '2.0',
    id: msg.id ?? null,
    error: { code: -32601, message: `Unknown method: ${msg.method}` },
  };
}

const isMain = process.argv[1] && import.meta.url.endsWith(process.argv[1].replace(/\\/g, '/'));
if (isMain) {
  const rl = readline.createInterface({ input: process.stdin, crlfDelay: Infinity });
  rl.on('line', (line) => {
    const trimmed = line.trim();
    if (!trimmed) return;
    try {
      const msg = JSON.parse(trimmed);
      const reply = handleRpcRequest(msg);
      if (reply) process.stdout.write(JSON.stringify(reply) + '\n');
    } catch (err) {
      process.stdout.write(
        JSON.stringify({ jsonrpc: '2.0', id: null, error: { code: -32700, message: String(err.message || err) } }) +
          '\n',
      );
    }
  });
}
