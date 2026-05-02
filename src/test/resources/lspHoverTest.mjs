#!/usr/bin/env node
/**
 * End-to-end test: starts @vue/language-server over stdio and sends
 * a textDocument/hover request for the `result` variable in the test
 * fixture to verify it resolves to `Book`, not `any`.
 *
 * Prerequisites:
 *   npm install -D @vue/language-server typescript
 *
 * Usage:
 *   node src/test/resources/lspHoverTest.mjs
 *
 * Exit code 0 = pass, 1 = fail
 */

import { spawn } from "node:child_process";
import { resolve, dirname } from "node:path";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const __dirname = dirname(fileURLToPath(import.meta.url));

// ── Paths ───────────────────────────────────────────────────────────
const projectRoot = resolve(__dirname, "../../..");
const serverBin = resolve(
  projectRoot,
  "node_modules/@vue/language-server/bin/vue-language-server.js"
);
const tsdkPath = resolve(projectRoot, "node_modules/typescript/lib");
const fixtureDir = resolve(__dirname, "testFixtures");
const fixturePath = resolve(fixtureDir, "jsdocTypes.js");
const fixtureUri = `file://${fixturePath}`;
const fixtureText = readFileSync(fixturePath, "utf-8");

// ── LSP helpers ─────────────────────────────────────────────────────
let msgId = 0;

function lspMessage(obj) {
  const body = JSON.stringify(obj);
  return `Content-Length: ${Buffer.byteLength(body)}\r\n\r\n${body}`;
}

function request(method, params) {
  return lspMessage({
    jsonrpc: "2.0",
    id: ++msgId,
    method,
    params,
  });
}

function notification(method, params) {
  return lspMessage({
    jsonrpc: "2.0",
    method,
    params,
  });
}

// ── Main ────────────────────────────────────────────────────────────
const server = spawn("node", [serverBin, "--stdio"], {
  cwd: fixtureDir,
  env: { ...process.env, NODE_OPTIONS: "--max-old-space-size=3072" },
});

let buffer = "";
const pending = new Map();

server.stdout.on("data", (chunk) => {
  buffer += chunk.toString();

  while (true) {
    const headerEnd = buffer.indexOf("\r\n\r\n");
    if (headerEnd === -1) break;

    const header = buffer.slice(0, headerEnd);
    const match = header.match(/Content-Length:\s*(\d+)/i);
    if (!match) break;

    const len = parseInt(match[1], 10);
    const bodyStart = headerEnd + 4;
    if (buffer.length < bodyStart + len) break;

    const body = buffer.slice(bodyStart, bodyStart + len);
    buffer = buffer.slice(bodyStart + len);

    try {
      const msg = JSON.parse(body);
      if (msg.method) {
        // server-initiated request/notification — log and respond
        if (msg.id != null) {
          console.log(`  ← Server request: ${msg.method} (id=${msg.id})`);
          // Respond to workspace/configuration with empty configs
          if (msg.method === "workspace/configuration") {
            const items = msg.params?.items || [];
            server.stdin.write(
              lspMessage({
                jsonrpc: "2.0",
                id: msg.id,
                result: items.map(() => ({})),
              })
            );
          } else {
            server.stdin.write(
              lspMessage({ jsonrpc: "2.0", id: msg.id, result: null })
            );
          }
        } else {
          // Notification from server (diagnostics, etc.)
          if (msg.method === "textDocument/publishDiagnostics") {
            const diags = msg.params?.diagnostics || [];
            if (diags.length > 0) {
              console.log(`  ← Diagnostics (${diags.length}): ${diags.map(d => d.message).join("; ").slice(0, 200)}`);
            }
          }
        }
        continue;
      }
      if (msg.id != null && pending.has(msg.id)) {
        pending.get(msg.id)(msg);
        pending.delete(msg.id);
      }
    } catch {
      // ignore parse errors
    }
  }
});

server.stderr.on("data", (d) => process.stderr.write(d));

function send(data) {
  server.stdin.write(data);
}

function sendRequest(method, params, timeoutMs = 15000) {
  const id = msgId + 1;
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      pending.delete(id);
      reject(new Error(`Timeout waiting for response to ${method} (id=${id})`));
    }, timeoutMs);
    pending.set(id, (msg) => {
      clearTimeout(timer);
      resolve(msg);
    });
    send(request(method, params));
  });
}

function sendNotification(method, params) {
  send(notification(method, params));
}

// ── Run test sequence ───────────────────────────────────────────────
async function run() {
  console.log("=== LSP Hover E2E Test ===\n");
  console.log(`  Server: ${serverBin}`);
  console.log(`  TSDK:   ${tsdkPath}`);
  console.log(`  File:   ${fixturePath}\n`);

  // 1. Initialize
  console.log("→ Sending initialize...");
  const initResult = await sendRequest("initialize", {
    processId: process.pid,
    rootUri: `file://${fixtureDir}`,
    workspaceFolders: [
      { uri: `file://${fixtureDir}`, name: "testFixtures" },
    ],
    capabilities: {
      textDocument: {
        hover: { contentFormat: ["markdown", "plaintext"] },
      },
      workspace: {
        workspaceFolders: true,
        configuration: true,
      },
    },
    initializationOptions: {
      typescript: { tsdk: tsdkPath },
      vue: { hybridMode: false },
    },
  });
  console.log(
    "  Server capabilities received:",
    !!initResult.result?.capabilities
  );

  // 2. Initialized notification
  sendNotification("initialized", {});

  // 3. Open the test file
  console.log("→ Opening test file...");
  sendNotification("textDocument/didOpen", {
    textDocument: {
      uri: fixtureUri,
      languageId: "javascript",
      version: 1,
      text: fixtureText,
    },
  });

  // 4. Wait for the server to process the file
  console.log("→ Waiting 8s for server to index...");
  await new Promise((r) => setTimeout(r, 8000));

  // 5. Find the position of `result` in `const result = getItem();`
  const lines = fixtureText.split("\n");
  let hoverLine = -1;
  let hoverChar = -1;
  for (let i = 0; i < lines.length; i++) {
    const idx = lines[i].indexOf("const result = getItem()");
    if (idx !== -1) {
      hoverLine = i;
      hoverChar = idx + "const ".length; // point at `result`
      break;
    }
  }

  if (hoverLine === -1) {
    console.error("FAIL: Could not find 'const result' in fixture");
    process.exit(1);
  }

  console.log(`→ Hovering at line ${hoverLine}, char ${hoverChar}...`);

  // 6. Send hover request
  let hoverResult;
  try {
    hoverResult = await sendRequest("textDocument/hover", {
      textDocument: { uri: fixtureUri },
      position: { line: hoverLine, character: hoverChar },
    });
  } catch (e) {
    console.error(`FAIL: ${e.message}`);
    cleanup(1);
    return;
  }

  // 7. Inspect the result
  const hover = hoverResult.result;
  if (!hover || !hover.contents) {
    console.error("FAIL: No hover result returned (null)");
    console.error("  Raw response:", JSON.stringify(hoverResult, null, 2));
    cleanup(1);
    return;
  }

  const hoverText =
    typeof hover.contents === "string"
      ? hover.contents
      : hover.contents.value || JSON.stringify(hover.contents);

  console.log(`\n  Hover result:\n  ${hoverText.replace(/\n/g, "\n  ")}\n`);

  // 8. Assert: should contain "Book", should NOT be just "any"
  const containsBook = hoverText.includes("Book");
  const isAny = /:\s*any\b/.test(hoverText) && !containsBook;

  if (isAny) {
    console.error(
      "FAIL: Hover resolved to `any` — JSDoc type was not picked up."
    );
    console.error(
      "      Ensure jsconfig.json has checkJs:true and TypeScript >= 4.7"
    );
    cleanup(1);
    return;
  }

  if (!containsBook) {
    console.error(`FAIL: Expected hover to mention 'Book', got:\n${hoverText}`);
    cleanup(1);
    return;
  }

  console.log("PASS: `result` correctly resolved to Book type ✓");

  // ── Additional checks ──────────────────────────────────────────
  await checkHover("directBook", "Book", lines);
  await checkHover("partialBook", "Pick", lines);
  await checkHover("bookList", "Book", lines);

  cleanup(0);
}

async function checkHover(varName, expectedType, lines) {
  let line = -1;
  let char = -1;
  for (let i = 0; i < lines.length; i++) {
    const idx = lines[i].indexOf(`const ${varName}`);
    if (idx !== -1) {
      line = i;
      char = idx + "const ".length;
      break;
    }
  }
  if (line === -1) return;

  try {
    const result = await sendRequest("textDocument/hover", {
      textDocument: { uri: fixtureUri },
      position: { line, character: char },
    });
    const text = result.result?.contents?.value || "";
    console.log(
      text.includes(expectedType)
        ? `PASS: \`${varName}\` resolved to ${expectedType} ✓`
        : `WARN: \`${varName}\` hover: ${text.slice(0, 100)}`
    );
  } catch (e) {
    console.log(`WARN: \`${varName}\` hover timed out`);
  }
}

function cleanup(code) {
  sendRequest("shutdown", {}, 5000)
    .then(() => {
      sendNotification("exit", {});
      setTimeout(() => {
        server.kill();
        process.exit(code);
      }, 1000);
    })
    .catch(() => {
      server.kill();
      process.exit(code);
    });
}

// Global timeout
setTimeout(() => {
  console.error("FAIL: Global timeout (60s) exceeded");
  server.kill();
  process.exit(1);
}, 60000);

run().catch((err) => {
  console.error("Test error:", err);
  server.kill();
  process.exit(1);
});


