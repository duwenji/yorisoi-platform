#!/usr/bin/env node
// sign.mjs で署名した ZIP を、管理システムに申請し、機械審査の結果まで待つ。
// 管理システムの API の関数を AWS から直接呼ぶ（提供者としての呼び出し。画面のログインと MFA は通らない）。
// 承認はしない。審査と承認は運営が画面で行う。
//
//   node tools/submit/submit.mjs <署名した ZIP> --env dev|prod --provider <提供者ID> [--form <入力の JSON>] [--profile sanpo-dev] [--register] [--yes]
//
// --register: まだ登録していない ID なら、申請の前に提供者として登録する（POST /api/channels・/api/collections）。
//
// 入力の JSON（チャンネルは description・tags・regions・icon、素材集は note だけ使う。icon は JSON からの相対パス）:
//   { "description": "…", "tags": ["history"], "regions": ["xn77j"], "note": "…", "icon": "icon.png" }
import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { createInterface } from 'node:readline/promises';
import { verifyZip } from './package.mjs';

const REGION = 'ap-northeast-1';
const STACKS = { dev: 'YorisoiConsole-dev', prod: 'YorisoiConsole-prod' };

function args() {
  const a = process.argv.slice(2);
  const flag = (name) => {
    const i = a.indexOf(name);
    if (i < 0) return false;
    a.splice(i, 1);
    return true;
  };
  const opt = (name) => {
    const i = a.indexOf(name);
    if (i < 0 || !a[i + 1]) return undefined;
    const v = a[i + 1];
    a.splice(i, 2);
    return v;
  };
  const r = { env: opt('--env'), provider: opt('--provider'), form: opt('--form'), profile: opt('--profile') ?? 'sanpo-dev', yes: flag('--yes'), register: flag('--register'), zip: a[0] };
  if (!r.zip || !STACKS[r.env] || !r.provider) {
    console.error('使い方: node tools/submit/submit.mjs <署名した ZIP> --env dev|prod --provider <提供者ID> [--form <入力の JSON>] [--profile sanpo-dev] [--register] [--yes]');
    process.exit(2);
  }
  return r;
}

const opts = args();
const work = mkdtempSync(join(tmpdir(), 'yorisoi-submit-'));
const aws = (...a) => JSON.parse(execFileSync('aws', [...a, '--region', REGION, '--profile', opts.profile, '--output', 'json'], { encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 }) || 'null');

try {
  // 申請するもの
  const zipBytes = readFileSync(opts.zip);
  const { kind, manifest, accountId } = await verifyZip(zipBytes);
  const isChannel = kind.manifest === 'channel.json';
  const form = opts.form ? JSON.parse(readFileSync(opts.form, 'utf8')) : {};
  const icon = isChannel ? (form.icon ? readFileSync(resolve(dirname(opts.form), form.icon)) : undefined) : undefined;
  if (isChannel && !icon) throw new Error('チャンネルにはアイコンが要ります（入力の JSON の icon）');
  if (icon && icon.length > 100 * 1024) throw new Error('アイコンは 100KB までです');
  const body = isChannel
    ? { ...(form.description ? { description: form.description } : {}), ...(form.tags?.length ? { tags: form.tags } : {}), ...(form.regions?.length ? { regions: form.regions } : {}), ...(form.note ? { note: form.note } : {}) }
    : { ...(form.note ? { note: form.note } : {}) };
  const base = isChannel ? `/api/channels/${manifest.id}` : `/api/collections/${manifest.id}`;

  // 管理システム
  const stack = STACKS[opts.env];
  const resources = aws('cloudformation', 'describe-stack-resources', '--stack-name', stack).StackResources;
  const fn = resources.find((r) => r.ResourceType === 'AWS::Lambda::Function' && r.LogicalResourceId.startsWith('ConsoleConsoleApi')).PhysicalResourceId;
  const table = aws('cloudformation', 'describe-stacks', '--stack-name', stack).Stacks[0].Outputs.find((o) => o.OutputKey === 'TableName').OutputValue;

  // 提供者のログインのユーザー（Cognito の sub）
  const users = [];
  let next;
  do {
    const page = aws('dynamodb', 'scan', '--table-name', table, '--filter-expression', '#t = :u AND publisherId = :p',
      '--expression-attribute-names', '{"#t":"type"}', '--expression-attribute-values', JSON.stringify({ ':u': { S: 'user' }, ':p': { S: opts.provider } }),
      ...(next ? ['--starting-token', next] : []));
    users.push(...page.Items);
    next = page.NextToken;
  } while (next);
  if (users.length !== 1) throw new Error(`提供者 ${opts.provider} のログインのユーザーが ${users.length} 件です（1 件のときだけ申請します）`);
  const sub = users[0].PK.S.replace(/^USER#/, '');

  let call = 0;
  const invoke = (method, path, payload) => {
    const event = {
      rawPath: path,
      headers: {},
      body: payload === undefined ? undefined : JSON.stringify(payload),
      requestContext: { requestId: `tools-submit-${Date.now()}-${call++}`, http: { method }, authorizer: { jwt: { claims: { sub, 'cognito:groups': '[publisher]' } } } },
    };
    const inFile = join(work, `in-${call}.json`);
    const outFile = join(work, `out-${call}.json`);
    writeFileSync(inFile, JSON.stringify(event));
    execFileSync('aws', ['lambda', 'invoke', '--function-name', fn, '--payload', `fileb://${inFile}`, outFile, '--region', REGION, '--profile', opts.profile], { stdio: 'ignore' });
    const res = JSON.parse(readFileSync(outFile, 'utf8'));
    const data = res.body ? JSON.parse(res.body) : undefined;
    if (res.statusCode >= 300) throw Object.assign(new Error(`${method} ${path}: ${res.statusCode} ${res.body ?? ''}`), { status: res.statusCode, code: data?.code });
    return data;
  };

  let current;
  try {
    current = invoke('GET', base);
  } catch (e) {
    if (e.status !== 404) throw e;
    if (!opts.register) throw new Error(`${manifest.id} はまだ登録されていません。登録してから申請するなら --register を付けてください`);
  }
  const listed = current?.latestApproved?.version;
  console.log(`${opts.env}（${stack}）に申請します`);
  if (!current) console.log(`  ${manifest.id} はまだ登録されていないので、先に登録します`);
  console.log(`  ${isChannel ? 'チャンネル' : '素材集'} ${manifest.id} 版 ${manifest.version}（今リストにあるのは版 ${listed ?? 'なし'}）`);
  console.log(`  提供者 ${opts.provider}（鍵 ${accountId}）、ZIP ${zipBytes.length} バイト${icon ? `、アイコン ${icon.length} バイト` : ''}`);
  for (const [k, v] of Object.entries(body)) console.log(`  ${k}: ${Array.isArray(v) ? v.join(', ') : String(v).slice(0, 60).replace(/\n/g, ' ')}${typeof v === 'string' && v.length > 60 ? '…' : ''}`);
  if (listed !== undefined && manifest.version <= listed) throw new Error(`版 ${manifest.version} は、リストにある版 ${listed} より新しくありません`);
  if (opts.env === 'prod' && !opts.yes) {
    const rl = createInterface({ input: process.stdin, output: process.stdout });
    const answer = await rl.question('本番に申請します。よろしいですか（yes と入力）: ');
    rl.close();
    if (answer.trim() !== 'yes') throw new Error('取りやめました');
  }

  if (!current) {
    invoke('POST', isChannel ? '/api/channels' : '/api/collections', isChannel ? { channelId: manifest.id } : { collectionId: manifest.id });
    console.log(`${manifest.id} を登録しました`);
  }
  const created = invoke('POST', `${base}/submissions`, body);
  const sid = created.submission.submissionId;
  console.log(`申請 ${sid} を作りました。送っています…`);
  const upload = async (target, bytes, type) => {
    const formData = new FormData();
    for (const [k, v] of Object.entries(target.fields)) formData.append(k, v);
    formData.append('file', new Blob([bytes], { type }));
    const res = await fetch(target.url, { method: 'POST', body: formData });
    if (!res.ok) throw new Error(`アップロードできませんでした（${res.status} ${await res.text()}）`);
  };
  await upload(created.uploads.package, zipBytes, 'application/zip');
  if (icon) await upload(created.uploads.icon, icon, 'image/png');

  console.log('機械審査を待っています…');
  let s;
  for (const started = Date.now(); Date.now() - started < 10 * 60_000; await new Promise((r) => setTimeout(r, 5000))) {
    s = invoke('GET', `${base}/submissions/${sid}`);
    if (s.state !== 'uploading' && s.state !== 'validating') break;
  }
  console.log(`状態: ${s.state}`);
  if (s.validation) console.log(JSON.stringify(s.validation, null, 2));
  if (s.state !== 'awaiting_review') process.exitCode = 1;
  else console.log('機械審査に通りました。審査と承認は運営の画面で行ってください。');
} finally {
  rmSync(work, { recursive: true, force: true });
}
