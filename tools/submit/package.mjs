// 提供者の鍵とパッケージの署名。管理システムの申請の画面（console web/src/publisher-crypto.ts）と同じ形。
import { createHash, webcrypto } from 'node:crypto';
import { readFileSync, readdirSync, statSync } from 'node:fs';
import { join, relative, sep } from 'node:path';
import { readZip, writeZip } from './zip.mjs';

const subtle = webcrypto.subtle;
const ED25519 = { name: 'Ed25519' };
export const b64url = {
  encode: (b) => Buffer.from(b).toString('base64url'),
  decode: (t) => new Uint8Array(Buffer.from(t, 'base64url')),
};
const BASE32 = 'abcdefghijklmnopqrstuvwxyz234567';
function base32(bytes) {
  let out = '';
  let value = 0;
  let bits = 0;
  for (const byte of bytes) {
    value = (value << 8) | byte;
    bits += 8;
    while (bits >= 5) {
      out += BASE32[(value >>> (bits - 5)) & 31];
      bits -= 5;
    }
  }
  if (bits > 0) out += BASE32[(value << (5 - bits)) & 31];
  return out;
}
const sha256 = (data) => createHash('sha256').update(data).digest();
export const accountIdOf = (publicKey) => 'sg1' + base32(sha256(publicKey)).slice(0, 32);
/** 署名した ZIP の上限: チャンネルは 2MB、素材集は 20MB（API-CHANNEL-LIST、REQ-LARGE-COLLECTIONS D-2）。 */
export const MAX_CHANNEL_PACKAGE = 2 * 1024 * 1024;
export const MAX_COLLECTION_PACKAGE = 20 * 1024 * 1024;

/** 鍵のファイルを合言葉で開く。合言葉が違えば例外。 */
export async function openKeyFile(text, passphrase) {
  const file = JSON.parse(text);
  if (file.type !== 'sanpo-publisher-key' || file.version !== 1) throw new Error('鍵のファイルではありません');
  let pkcs8;
  try {
    const material = await subtle.importKey('raw', new TextEncoder().encode(passphrase), 'PBKDF2', false, ['deriveKey']);
    const wrapping = await subtle.deriveKey(
      { name: 'PBKDF2', hash: 'SHA-256', salt: b64url.decode(file.kdf.salt), iterations: file.kdf.iterations },
      material, { name: 'AES-GCM', length: 256 }, false, ['decrypt'],
    );
    pkcs8 = await subtle.decrypt({ name: 'AES-GCM', iv: b64url.decode(file.cipher.iv) }, wrapping, b64url.decode(file.encryptedPrivateKey));
  } catch {
    throw new Error('合言葉が違うか、鍵のファイルが壊れています');
  }
  const privateKey = await subtle.importKey('pkcs8', pkcs8, ED25519, false, ['sign']);
  const publicKey = b64url.decode(file.publicKey);
  const probe = new TextEncoder().encode('sanpo-key-check');
  const verifier = await subtle.importKey('raw', publicKey, ED25519, false, ['verify']);
  if (!(await subtle.verify(ED25519, verifier, await subtle.sign(ED25519, privateKey, probe), probe))) {
    throw new Error('鍵のファイルの中身が合っていません');
  }
  return { accountId: accountIdOf(publicKey), publicKey, privateKey };
}

/** フォルダか ZIP を、パス → 中身にする（前の signature.json は除く）。 */
export function readPackage(input) {
  let files;
  if (statSync(input).isFile()) files = readZip(readFileSync(input));
  else {
    files = {};
    const walk = (d) => {
      for (const name of readdirSync(d).sort()) {
        const p = join(d, name);
        if (statSync(p).isDirectory()) walk(p);
        else files[relative(input, p).split(sep).join('/')] = readFileSync(p);
      }
    };
    walk(input);
  }
  delete files['signature.json'];
  return files;
}

const KINDS = [
  { manifest: 'channel.json', type: 'channel-package', subjectKey: 'channel', ownerKey: 'publisher', what: 'チャンネル', maxBytes: MAX_CHANNEL_PACKAGE },
  { manifest: 'collection.json', type: 'collection-package', subjectKey: 'collection', ownerKey: 'producer', what: '素材集', maxBytes: MAX_COLLECTION_PACKAGE },
];

/** パッケージの種類と channel.json / collection.json を読み、形を確かめる。 */
export function describePackage(files) {
  const kind = KINDS.find((k) => files[k.manifest]);
  if (!kind) throw new Error('channel.json も collection.json もありません（フォルダか ZIP の一番上に置いてください）');
  const manifest = JSON.parse(new TextDecoder('utf-8', { fatal: true }).decode(files[kind.manifest]));
  if (typeof manifest.id !== 'string') throw new Error(`${kind.manifest} に id がありません`);
  if (!Number.isInteger(manifest.version)) throw new Error(`${kind.manifest} の version が整数ではありません`);
  const crlf = Object.entries(files).filter(([n, d]) => /\.(md|json|txt)$/.test(n) && d.includes(13)).map(([n]) => n);
  if (crlf.length) throw new Error(`改行が CRLF のファイルがあります: ${crlf.join(', ')}`);
  return { kind, manifest };
}

/** すべてのファイルの SHA-256 に署名し、signature.json を足した ZIP を返す。 */
export async function signFiles(files, key) {
  const { kind, manifest } = describePackage(files);
  if (manifest[kind.ownerKey] !== key.accountId) throw new Error(`${kind.manifest} の ${kind.ownerKey} が ${manifest[kind.ownerKey]} です（鍵のアカウントIDは ${key.accountId}）`);
  const hashes = {};
  for (const name of Object.keys(files).sort()) hashes[name] = sha256(files[name]).toString('hex');
  const payload = new TextEncoder().encode(
    JSON.stringify({ type: kind.type, [kind.subjectKey]: manifest.id, version: manifest.version, [kind.ownerKey]: key.accountId, files: hashes }),
  );
  const sig = new Uint8Array(await subtle.sign(ED25519, key.privateKey, payload));
  const signature = JSON.stringify({ payload: b64url.encode(payload), publisherKey: b64url.encode(key.publicKey), sig: b64url.encode(sig) });
  const zip = writeZip({ ...files, 'signature.json': Buffer.from(signature, 'utf8') });
  if (zip.length > kind.maxBytes) throw new Error(`署名した ZIP が ${kind.maxBytes / 1024 / 1024}MB を超えています（${zip.length} バイト）`);
  return { zip, kind, manifest };
}

/** 署名した ZIP の signature.json を確かめる（中身のハッシュ・署名・持ち主）。 */
export async function verifyZip(zipBytes) {
  const files = readZip(zipBytes);
  const sigFile = files['signature.json'];
  if (!sigFile) throw new Error('signature.json がありません（sign.mjs で署名してください）');
  delete files['signature.json'];
  const { kind, manifest } = describePackage(files);
  const signature = JSON.parse(sigFile.toString('utf8'));
  const payloadBytes = b64url.decode(signature.payload);
  const payload = JSON.parse(Buffer.from(payloadBytes).toString('utf8'));
  const publicKey = b64url.decode(signature.publisherKey);
  const verifier = await subtle.importKey('raw', publicKey, ED25519, false, ['verify']);
  if (!(await subtle.verify(ED25519, verifier, b64url.decode(signature.sig), payloadBytes))) throw new Error('署名が合いません');
  if (payload.type !== kind.type || payload[kind.subjectKey] !== manifest.id || payload.version !== manifest.version) throw new Error('signature.json が中身と合いません');
  if (payload[kind.ownerKey] !== accountIdOf(publicKey) || manifest[kind.ownerKey] !== payload[kind.ownerKey]) throw new Error('署名した鍵が持ち主と合いません');
  const names = Object.keys(files).sort();
  if (JSON.stringify(names) !== JSON.stringify(Object.keys(payload.files).sort())) throw new Error('署名したファイルの一覧が中身と合いません');
  for (const n of names) if (sha256(files[n]).toString('hex') !== payload.files[n]) throw new Error(`${n} が署名のあとで変わっています`);
  return { kind, manifest, files, accountId: payload[kind.ownerKey] };
}
