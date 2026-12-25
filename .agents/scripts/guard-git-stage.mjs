import fs from 'node:fs';

const ALLOW = JSON.stringify({ decision: 'allow' });

const PROTECTED_RE =
  /(^|[\s"'`;=/\\])(training_data|secrets\.properties|local\.properties|build[\\/]sim-reports|\.design-review|\.retros|[^\s"'`;=/\\]+\.fitnotes)($|[\s"'`;=/\\])/i;

const GIT_STAGE_RE = /\bgit\b[^;\n|&]*\b(add|stage)\b/i;

export function evaluateHookPayload(raw) {
  if (!raw || !raw.trim()) return { decision: 'allow' };
  let payload;
  try {
    payload = JSON.parse(raw);
  } catch {
    return { decision: 'allow' };
  }

  const toolName = String(payload?.toolCall?.name ?? '');
  if (toolName !== 'run_command') return { decision: 'allow' };

  const cmd = String(payload?.toolCall?.args?.CommandLine ?? '');
  if (GIT_STAGE_RE.test(cmd) && PROTECTED_RE.test(cmd)) {
    return {
      decision: 'deny',
      reason:
        'Blocked staging protected path (training_data/, secrets.properties, local.properties, build/sim-reports/, .design-review/, .retros/, or *.fitnotes). Keep personal backups, local review/retro artifacts, and secrets out of git.',
    };
  }
  return { decision: 'allow' };
}

const isMain = process.argv[1] && import.meta.url.endsWith(process.argv[1].replace(/\\/g, '/'));
if (isMain) {
  try {
    const raw = fs.readFileSync(0, 'utf8');
    process.stdout.write(JSON.stringify(evaluateHookPayload(raw)) + '\n');
  } catch {
    process.stdout.write(ALLOW + '\n');
  }
}
