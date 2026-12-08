#!/usr/bin/env node
// チャンネル・素材集のフォルダ（または署名する前の ZIP）に、提供者の鍵で署名して、申請できる ZIP を作る。
// 通信はしない。合言葉は端末で聞き（画面に出さない）、引数や環境変数では受け取らない。
//
//   node tools/submit/sign.mjs <フォルダか ZIP> --key <鍵のファイル> --out <署名した ZIP>
import { readFileSync, writeFileSync } from 'node:fs';
import { describePackage, openKeyFile, readPackage, signFiles } from './package.mjs';

function args() {
  const a = process.argv.slice(2);
  const opt = (name) => {
    const i = a.indexOf(name);
    if (i < 0 || !a[i + 1]) return undefined;
    const v = a[i + 1];
    a.splice(i, 2);
    return v;
  };
  const key = opt('--key');
  const out = opt('--out');
  const input = a[0];
  if (!input || !key || !out) {
    console.error('使い方: node tools/submit/sign.mjs <フォルダか ZIP> --key <鍵のファイル> --out <署名した ZIP>');
    process.exit(2);
  }
  return { input, key, out };
}

/** 画面に出さずに 1 行を読む。 */
function askHidden(prompt) {
  const stdin = process.stdin;
  if (!stdin.isTTY) throw new Error('合言葉を聞くには端末が要ります（PowerShell か VS Code の端末で実行してください）');
  process.stdout.write(prompt);
  return new Promise((resolve, reject) => {
    let text = '';
    const done = (err) => {
      stdin.setRawMode(false);
      stdin.pause();
      stdin.off('data', onData);
      process.stdout.write('\n');
      if (err) reject(err);
      else resolve(text);
    };
    const onData = (chunk) => {
      for (const ch of chunk) {
        if (ch === '\r' || ch === '\n') return done();
        if (ch === '\u0003') return done(new Error('取り消しました'));
        if (ch === '\u0008' || ch === '\u007f') text = text.slice(0, -1);
        else text += ch;
      }
    };
    stdin.setRawMode(true);
    stdin.setEncoding('utf8');
    stdin.on('data', onData);
    stdin.resume();
  });
}

const { input, key: keyPath, out } = args();
const files = readPackage(input);
const { kind, manifest } = describePackage(files);
console.log(`${kind.what} ${manifest.id} 版 ${manifest.version}（ファイル ${Object.keys(files).length}）`);
const key = await openKeyFile(readFileSync(keyPath, 'utf8'), await askHidden('合言葉: '));
const { zip } = await signFiles(files, key);
writeFileSync(out, zip);
console.log(`署名しました: ${out}（${zip.length} バイト）`);
