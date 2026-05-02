#!/usr/bin/env node
/**
 * Quick test: typescript-language-server hover for JSDoc types.
 * Usage: node src/test/resources/tsserverHoverTest.mjs
 */
import { spawn } from "node:child_process";
import { resolve, dirname } from "node:path";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const __dirname = dirname(fileURLToPath(import.meta.url));
const projectRoot = resolve(__dirname, "../../..");
const serverBin = resolve(projectRoot, "node_modules/.bin/typescript-language-server");
const tsdkPath = resolve(projectRoot, "node_modules/typescript/lib");
const fixtureDir = resolve(__dirname, "testFixtures");
const fixturePath = resolve(fixtureDir, "jsdocTypes.js");
const fixtureUri = `file://${fixturePath}`;
const fixtureText = readFileSync(fixturePath, "utf-8");

let msgId = 0;

function lspMsg(obj) {
  const body = JSON.stringify(obj);
  return `Content-Length: ${Buffer.byteLength(body)}\r\n\r\n${body}`;
}

const server = spawn(serverBin, ["--stdio"], {
  cwd: fixtureDir,
  env: process.env,
});

let buf = Buffer.alloc(0);
const pending = new Map();

function drainBuffer() {
  while (true) {
    const hEnd = buf.indexOf("\r\n\r\n");
    if (hEnd === -1) break;
    const header = buf.slice(0, hEnd).toString();
    const len = parseInt(header.match(/Content-Length:\s*(\d+)/i)?.[1] || "0", 10);
    const bStart = hEnd + 4;
    if (buf.length < bStart + len) break;
    const body = buf.slice(bStart, bStart + len).toString();
    buf = buf.slice(bStart + len);
    try {
      const msg = JSON.parse(body);
      console.log(`  [DBG] msg id=${msg.id} method=${msg.method} hasResult=${'result' in msg} hasError=${'error' in msg}`);
      if (msg.method && msg.id != null) {
        console.log(`  ← Server request: ${msg.method}`);
        if (msg.method === "workspace/configuration") {
          server.stdin.write(lspMsg({ jsonrpc: "2.0", id: msg.id, result: msg.params.items.map(() => ({})) }));
        } else {
          server.stdin.write(lspMsg({ jsonrpc: "2.0", id: msg.id, result: null }));
        }
      } else if (msg.id != null && pending.has(msg.id)) {
        pending.get(msg.id)(msg);
        pending.delete(msg.id);
      }
    } catch {}
  }
}

server.stdout.on("data", (chunk) => {
  buf = Buffer.concat([buf, chunk]);
  drainBuffer();
});
server.stderr.on("data", (d) => process.stderr.write(d));

function sendReq(method, params) {
  const id = ++msgId;
  return new Promise((resolve, reject) => {
    const t = setTimeout(() => { pending.delete(id); drainBuffer(); console.log(`  [DBG] Timeout buf (${buf.length} bytes)`); reject(new Error(`Timeout: ${method}`)); }, 15000);
    // Also poll the buffer periodically in case data arrived without triggering 'data' event
    const poller = setInterval(() => drainBuffer(), 100);
    pending.set(id, (m) => { clearTimeout(t); clearInterval(poller); resolve(m); });
    server.stdin.write(lspMsg({ jsonrpc: "2.0", id, method, params }));
  });
}
function sendNotif(method, params) {
  server.stdin.write(lspMsg({ jsonrpc: "2.0", method, params }));
}

async function run() {
  console.log("=== typescript-language-server Hover Test ===\n");

  await sendReq("initialize", {
    processId: process.pid,
    rootUri: `file://${fixtureDir}`,
    workspaceFolders: [{ uri: `file://${fixtureDir}`, name: "test" }],
    capabilities: {
      textDocument: { hover: { contentFormat: ["markdown", "plaintext"] } },
      workspace: { workspaceFolders: true, configuration: true },
    },
    initializationOptions: {
      preferences: { includePackageJsonAutoImports: "auto" },
      tsserver: { path: tsdkPath + "/tsserver.js" },
    },
  });
  console.log("  Initialized ✓");
  sendNotif("initialized", {});

  sendNotif("textDocument/didOpen", {
    textDocument: { uri: fixtureUri, languageId: "javascript", version: 1, text: fixtureText },
  });

  console.log("→ Waiting 10s...");
  await new Promise((r) => setTimeout(r, 10000));
  console.log(`  [DBG] Pending buf length: ${buf.length}`);
  if (buf.length > 0) console.log(`  [DBG] Buf start: ${buf.slice(0, 200).toString()}`);

  const lines = fixtureText.split("\n");
  for (let i = 0; i < lines.length; i++) {
    const idx = lines[i].indexOf("const result = getItem()");
    if (idx === -1) continue;
    const char = idx + "const ".length;
    console.log(`→ Hover at line ${i}, char ${char}...`);
    try {
      const res = await sendReq("textDocument/hover", {
        textDocument: { uri: fixtureUri },
        position: { line: i, character: char },
      });
      const text = res.result?.contents?.value || res.result?.contents || "null";
      console.log(`\n  Result:\n  ${String(text).replace(/\n/g, "\n  ")}\n`);
      if (String(text).includes("Book")) console.log("PASS ✓");
      else if (/any/.test(String(text))) console.log("FAIL: resolved to any");
      else console.log("WARN: unexpected result");
    } catch (e) {
      console.error("FAIL:", e.message);
    }
    break;
  }

  // Also check directBook
  for (let i = 0; i < lines.length; i++) {
    const idx = lines[i].indexOf("const directBook");
    if (idx === -1) continue;
    try {
      const res = await sendReq("textDocument/hover", {
        textDocument: { uri: fixtureUri },
        position: { line: i, character: idx + "const ".length },
      });
      const text = res.result?.contents?.value || "";
      console.log(`directBook: ${text.includes("Book") ? "PASS ✓" : text.slice(0, 100)}`);
    } catch {}
    break;
  }

  await sendReq("shutdown", {}).catch(() => {});
  sendNotif("exit", {});
  setTimeout(() => { server.kill(); process.exit(0); }, 1000);
}

setTimeout(() => { server.kill(); process.exit(1); }, 30000);
run().catch((e) => { console.error(e); server.kill(); process.exit(1); });













