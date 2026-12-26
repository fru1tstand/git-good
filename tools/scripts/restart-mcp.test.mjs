import test from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import {
  discoverWorkspaceMcpServers,
  parseArgs,
  resolveTargets,
  runRestartMcp,
  validateLoopbackAddress,
} from './restart-mcp.mjs';

function makeStream() {
  let buf = '';
  return {
    write(chunk) {
      buf += String(chunk);
    },
    get text() {
      return buf;
    },
  };
}

test('discoverWorkspaceMcpServers finds gitgood-lab and skill-retro plugins', () => {
  const servers = discoverWorkspaceMcpServers();
  const names = servers.map((s) => s.canonicalName);
  assert.ok(names.includes('gitgood-lab_gitgood-lab'), `expected gitgood-lab_gitgood-lab in ${names}`);
  assert.ok(names.includes('skill-retro_skill-retro'), `expected skill-retro_skill-retro in ${names}`);
});

test('validateLoopbackAddress accepts loopback hosts and rejects remote hosts', () => {
  assert.equal(validateLoopbackAddress('127.0.0.1:5387'), 'http://127.0.0.1:5387');
  assert.equal(validateLoopbackAddress('localhost:5387'), 'http://localhost:5387');
  assert.equal(validateLoopbackAddress('http://127.0.0.1:5387'), 'http://127.0.0.1:5387');
  assert.equal(validateLoopbackAddress('[::1]:5387'), 'http://[::1]:5387');

  assert.throws(() => validateLoopbackAddress(''), /ANTIGRAVITY_LS_ADDRESS is not set/);
  assert.throws(() => validateLoopbackAddress('example.com:5387'), /non-loopback/);
  assert.throws(() => validateLoopbackAddress('192.168.1.5:5387'), /non-loopback/);
  assert.throws(() => validateLoopbackAddress('https://127.0.0.1:5387'), /Unsupported/);
  assert.throws(() => validateLoopbackAddress('127.0.0.1'), /valid port/);
});

test('resolveTargets expands short aliases, deduplicates, and validates server names', () => {
  const discovered = discoverWorkspaceMcpServers();

  const all = resolveTargets([], discovered);
  assert.deepEqual(
    all.map((t) => t.canonicalName),
    ['gitgood-lab_gitgood-lab', 'skill-retro_skill-retro'],
  );

  const aliased = resolveTargets(['gitgood-lab', 'gitgood-lab_gitgood-lab', 'skill-retro'], discovered);
  assert.deepEqual(
    aliased.map((t) => t.canonicalName),
    ['gitgood-lab_gitgood-lab', 'skill-retro_skill-retro'],
  );

  const custom = resolveTargets(['custom-plugin_server'], discovered);
  assert.deepEqual(custom, [{ canonicalName: 'custom-plugin_server', workspacePlugin: false }]);

  assert.throws(() => resolveTargets(['bad;rm -rf /'], discovered), /Invalid MCP server name/);
});

test('parseArgs handles flags and positional server targets', () => {
  assert.deepEqual(parseArgs([]), { help: false, status: false, all: false, verify: true, targets: [] });
  assert.deepEqual(parseArgs(['gitgood-lab', '--no-verify']), {
    help: false,
    status: false,
    all: false,
    verify: false,
    targets: ['gitgood-lab'],
  });
  assert.throws(() => parseArgs(['--bogus']), /Unknown option/);
});

test('runRestartMcp sends RefreshMcpServers + GetMcpServerStates and never leaks CSRF token', async () => {
  const received = [];
  const server = http.createServer(async (req, res) => {
    const chunks = [];
    for await (const chunk of req) chunks.push(chunk);
    const body = JSON.parse(Buffer.concat(chunks).toString('utf8'));
    received.push({
      url: req.url,
      csrf: req.headers['x-codeium-csrf-token'],
      contentType: req.headers['content-type'],
      body,
    });

    if (req.url === '/exa.language_server_pb.LanguageServerService/RefreshMcpServers') {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end('{}');
      return;
    }
    if (req.url === '/exa.language_server_pb.LanguageServerService/GetMcpServerStates') {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({
        states: [
          { spec: { serverName: 'gitgood-lab_gitgood-lab' }, status: 'MCP_SERVER_STATUS_READY', tools: [{}, {}] },
          { spec: { serverName: 'skill-retro_skill-retro' }, status: 'MCP_SERVER_STATUS_READY', tools: [{}] },
        ],
      }));
      return;
    }
    res.writeHead(404);
    res.end();
  });

  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  const secretToken = 'super-secret-csrf-token-12345';

  try {
    const stdout = makeStream();
    const stderr = makeStream();
    const code = await runRestartMcp({
      argv: [],
      env: {
        ANTIGRAVITY_LS_ADDRESS: `127.0.0.1:${port}`,
        ANTIGRAVITY_CSRF_TOKEN: secretToken,
      },
      stdout,
      stderr,
    });

    assert.equal(code, 0, stderr.text);
    assert.equal(stderr.text, '');
    assert.ok(!stdout.text.includes(secretToken));
    assert.ok(stdout.text.includes('OK gitgood-lab_gitgood-lab (status=READY, 2 tools)'));
    assert.ok(stdout.text.includes('OK skill-retro_skill-retro (status=READY, 1 tools)'));

    const refreshCalls = received.filter((r) => r.url.endsWith('/RefreshMcpServers'));
    assert.deepEqual(
      refreshCalls.map((c) => c.body.serverName),
      ['gitgood-lab_gitgood-lab', 'skill-retro_skill-retro'],
    );
    assert.ok(received.every((r) => r.csrf === secretToken));
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test('runRestartMcp prints helpful sandbox hint on loopback failure', async () => {
  const stdout = makeStream();
  const stderr = makeStream();
  const code = await runRestartMcp({
    argv: ['gitgood-lab'],
    env: {
      ANTIGRAVITY_LS_ADDRESS: '127.0.0.1:5387',
      ANTIGRAVITY_CSRF_TOKEN: 'secret-token',
    },
    fetchImpl: async () => {
      const err = new Error('fetch failed');
      err.cause = { code: 'UND_ERR_CONNECT_TIMEOUT' };
      throw err;
    },
    stdout,
    stderr,
  });

  assert.equal(code, 1);
  assert.ok(stderr.text.includes('BypassSandbox: true'));
  assert.ok(!stderr.text.includes('secret-token'));
});

test('runRestartMcp fails when post-restart GetMcpServerStates reports an error state', async () => {
  const stdout = makeStream();
  const stderr = makeStream();
  const code = await runRestartMcp({
    argv: ['skill-retro'],
    env: {
      ANTIGRAVITY_LS_ADDRESS: '127.0.0.1:5387',
      ANTIGRAVITY_CSRF_TOKEN: 'secret-token',
    },
    fetchImpl: async (url) => {
      if (String(url).endsWith('/RefreshMcpServers')) {
        return new Response('{}', { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      return new Response(
        JSON.stringify({
          states: [
            {
              spec: { serverName: 'skill-retro_skill-retro' },
              status: 'MCP_SERVER_STATUS_ERROR',
              error: 'SyntaxError in mcp-server.mjs',
            },
          ],
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } },
      );
    },
    stdout,
    stderr,
  });

  assert.equal(code, 1);
  assert.ok(stderr.text.includes('FAIL skill-retro_skill-retro'));
  assert.ok(stderr.text.includes('SyntaxError in mcp-server.mjs'));
});
