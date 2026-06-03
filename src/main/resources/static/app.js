/* OCR Console — talks to the Spring Boot backend on the same origin. */

const API = "/api/ocr/jobs";
const POLL_MS = 1500;

const $ = (id) => document.getElementById(id);

const els = {
  documentType: $("documentType"),
  dropzone: $("dropzone"),
  fileInput: $("fileInput"),
  dzEmpty: document.querySelector(".dz-empty"),
  dzPreview: document.querySelector(".dz-preview"),
  previewImg: $("previewImg"),
  previewFallback: $("previewFallback"),
  previewExt: document.querySelector(".pf-ext"),
  fileName: $("fileName"),
  fileSize: $("fileSize"),
  clearFile: $("clearFile"),
  submitBtn: $("submitBtn"),
  uploadError: $("uploadError"),
  statusBadge: $("statusBadge"),
  idleState: $("idleState"),
  processingState: $("processingState"),
  failedState: $("failedState"),
  resultContent: $("resultContent"),
  jobIdLabel: $("jobIdLabel"),
  stepLabel: $("stepLabel"),
  progressBar: $("progressBar"),
  progressPct: $("progressPct"),
  failMsg: $("failMsg"),
  retryBtn: $("retryBtn"),
  health: $("health"),
};

let selectedFile = null;
let pollTimer = null;

/* ---------- File selection ---------- */

function fmtSize(bytes) {
  if (bytes < 1024) return bytes + " B";
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + " KB";
  return (bytes / 1024 / 1024).toFixed(2) + " MB";
}

const EXTENSIONS = ["jpg", "jpeg", "png", "bmp", "tif", "tiff", "pdf"];

function extOf(name) {
  const m = /\.([a-z0-9]+)$/i.exec(name || "");
  return m ? m[1].toLowerCase() : "";
}

// Inspect the file header. Browsers and the backend's ImageIO cannot decode
// HEIC/HEIF (common for iPhone exports mislabeled .png/.jpg), so detect it up
// front rather than letting the job fail with "Unable to read OCR image input".
async function sniffFormat(file) {
  const buf = new Uint8Array(await file.slice(0, 16).arrayBuffer());
  const ascii = (i, n) => String.fromCharCode(...buf.slice(i, i + n));
  if (ascii(4, 4) === "ftyp") {
    const brand = ascii(8, 4);
    if (/heic|heif|heix|hevc|mif1|msf1/.test(brand)) return "heic";
  }
  return null;
}

let previewUrl = null;
function revokePreview() {
  if (previewUrl) { URL.revokeObjectURL(previewUrl); previewUrl = null; }
}

function showFallbackPreview(ext) {
  els.previewImg.hidden = true;
  els.previewImg.removeAttribute("src");
  els.previewExt.textContent = ext || "file";
  els.previewFallback.hidden = false;
}

async function setFile(file) {
  selectedFile = file;
  els.uploadError.hidden = true;
  clearWarn();
  revokePreview();
  if (!file) {
    els.dzEmpty.hidden = false;
    els.dzPreview.hidden = true;
    els.previewImg.hidden = true;
    els.previewFallback.hidden = true;
    els.submitBtn.disabled = true;
    els.fileInput.value = "";
    return;
  }

  const ext = extOf(file.name);
  els.fileName.textContent = file.name;
  els.fileSize.textContent = fmtSize(file.size);
  els.dzEmpty.hidden = true;
  els.dzPreview.hidden = false;
  els.previewFallback.hidden = true;
  els.submitBtn.disabled = false;

  // Validate extension and 20 MB limit client-side.
  if (!EXTENSIONS.includes(ext)) {
    showWarn(`<strong>.${ext || "?"}</strong> files aren't supported. Allowed: ${EXTENSIONS.join(", ")}.`);
    selectedFile = null;
    els.submitBtn.disabled = true;
  } else if (file.size > 20 * 1024 * 1024) {
    showWarn(`File is ${fmtSize(file.size)} — the 20 MB limit is exceeded.`);
    selectedFile = null;
    els.submitBtn.disabled = true;
  }

  // Detect HEIC/HEIF, which neither the browser nor the OCR backend can read.
  const fmt = await sniffFormat(file).catch(() => null);
  if (fmt === "heic") {
    showWarn(`This looks like a <strong>HEIC/HEIF</strong> image (common from iPhones) saved as <code>.${ext}</code>. The OCR engine can't read it — please convert it to <strong>JPG</strong> or <strong>PNG</strong> first.`);
    selectedFile = null;
    els.submitBtn.disabled = true;
    showFallbackPreview("heic");
    return;
  }

  if (file.type.startsWith("image/") || ["jpg", "jpeg", "png", "bmp", "tif", "tiff"].includes(ext)) {
    previewUrl = URL.createObjectURL(file);
    els.previewImg.hidden = false;
    els.previewFallback.hidden = true;
    els.previewImg.onerror = () => showFallbackPreview(ext);
    els.previewImg.onload = () => { els.previewFallback.hidden = true; };
    els.previewImg.src = previewUrl;
  } else {
    showFallbackPreview(ext); // e.g. PDF
  }
}

function showWarn(html) {
  let el = $("formWarn");
  if (!el) {
    el = document.createElement("p");
    el.id = "formWarn";
    el.className = "warn-note";
    els.submitBtn.insertAdjacentElement("beforebegin", el);
  }
  el.innerHTML = `<span>⚠️</span><span>${html}</span>`;
  el.hidden = false;
}
function clearWarn() {
  const el = $("formWarn");
  if (el) el.hidden = true;
}

els.dropzone.addEventListener("click", () => els.fileInput.click());
els.dropzone.addEventListener("keydown", (e) => {
  if (e.key === "Enter" || e.key === " ") { e.preventDefault(); els.fileInput.click(); }
});
els.fileInput.addEventListener("change", (e) => {
  if (e.target.files.length) setFile(e.target.files[0]);
});
els.clearFile.addEventListener("click", (e) => { e.stopPropagation(); setFile(null); });

["dragenter", "dragover"].forEach((ev) =>
  els.dropzone.addEventListener(ev, (e) => { e.preventDefault(); els.dropzone.classList.add("drag"); })
);
["dragleave", "drop"].forEach((ev) =>
  els.dropzone.addEventListener(ev, (e) => { e.preventDefault(); els.dropzone.classList.remove("drag"); })
);
els.dropzone.addEventListener("drop", (e) => {
  if (e.dataTransfer.files.length) setFile(e.dataTransfer.files[0]);
});

/* ---------- Submit & poll ---------- */

els.submitBtn.addEventListener("click", submitJob);
els.retryBtn.addEventListener("click", () => showState("idle"));

async function submitJob() {
  if (!selectedFile) return;
  els.uploadError.hidden = true;
  els.submitBtn.disabled = true;
  els.submitBtn.textContent = "Uploading…";

  const fd = new FormData();
  fd.append("file", selectedFile);
  if (els.documentType.value) fd.append("documentType", els.documentType.value);

  try {
    const res = await fetch(API, { method: "POST", body: fd });
    if (!res.ok) throw await asError(res);
    const job = await res.json();
    showState("processing");
    els.jobIdLabel.textContent = job.jobId;
    setBadge(job.status);
    pollStatus(job.jobId);
  } catch (err) {
    els.uploadError.textContent = err.message || "Upload failed.";
    els.uploadError.hidden = false;
  } finally {
    els.submitBtn.disabled = false;
    els.submitBtn.textContent = "Run OCR";
  }
}

function pollStatus(jobId) {
  clearInterval(pollTimer);
  const tick = async () => {
    try {
      const res = await fetch(`${API}/${jobId}`);
      if (!res.ok) throw await asError(res);
      const s = await res.json();
      setBadge(s.status);
      els.stepLabel.textContent = s.currentStep || "";
      updateProgress(s.progress || 0);

      if (s.status === "DONE") {
        clearInterval(pollTimer);
        loadResult(jobId);
      } else if (s.status === "FAILED" || s.status === "CANCELLED") {
        clearInterval(pollTimer);
        els.failMsg.textContent = s.errorMessage || `Job ${s.status.toLowerCase()}.`;
        showState("failed");
      }
    } catch (err) {
      clearInterval(pollTimer);
      els.failMsg.textContent = err.message || "Lost connection to backend.";
      showState("failed");
    }
  };
  tick();
  pollTimer = setInterval(tick, POLL_MS);
}

async function loadResult(jobId) {
  try {
    const res = await fetch(`${API}/${jobId}/result`);
    if (!res.ok) throw await asError(res);
    renderResult(await res.json());
    showState("result");
  } catch (err) {
    els.failMsg.textContent = err.message || "Could not load result.";
    showState("failed");
  }
}

/* ---------- Rendering ---------- */

function showState(which) {
  els.idleState.classList.toggle("hidden", which !== "idle");
  els.processingState.classList.toggle("hidden", which !== "processing");
  els.failedState.classList.toggle("hidden", which !== "failed");
  els.resultContent.classList.toggle("hidden", which !== "result");
  if (which === "idle") els.statusBadge.classList.add("hidden");
}

function setBadge(status) {
  els.statusBadge.className = "badge " + status;
  els.statusBadge.textContent = status;
}

function updateProgress(pct) {
  pct = Math.max(0, Math.min(100, pct));
  els.progressBar.style.width = pct + "%";
  els.progressPct.textContent = pct + "%";
}

function confColor(c) {
  if (c >= 0.85) return "var(--green)";
  if (c >= 0.6) return "var(--amber)";
  return "var(--red)";
}

function confBar(c) {
  const pct = Math.round((c || 0) * 100);
  return `<div class="conf">
      <div class="conf-track"><div class="conf-fill" style="width:${pct}%;background:${confColor(c)}"></div></div>
      <span class="conf-num">${pct}%</span>
    </div>`;
}

const esc = (s) =>
  String(s ?? "").replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));

const prettyKey = (k) =>
  k.replace(/([A-Z])/g, " $1").replace(/[_-]/g, " ").replace(/\s+/g, " ").trim()
    .replace(/^./, (c) => c.toUpperCase());

// Enum codes like OCR_MODEL_NOT_FOUND are SCREAMING_SNAKE_CASE: split on "_"
// and title-case each word, keeping known acronyms uppercase.
const ACRONYMS = new Set(["OCR", "QR", "ID", "PDF", "CCCD"]);
const formatCode = (code) =>
  String(code).split("_")
    .map((w) => (ACRONYMS.has(w) ? w : w.charAt(0) + w.slice(1).toLowerCase()))
    .join(" ");

function renderResult(r) {
  const blocks = [];

  // Summary metrics
  const overall = r.ocr?.confidence ?? 0;
  blocks.push(`
    <div class="summary-grid">
      <div class="metric"><div class="label">Document</div><div class="value">${esc(r.documentType)}</div></div>
      <div class="metric"><div class="label">Confidence</div><div class="value" style="color:${confColor(overall)}">${Math.round(overall * 100)}%</div></div>
      <div class="metric"><div class="label">Engine</div><div class="value">${esc(r.engine?.primary || "—")}</div></div>
      <div class="metric"><div class="label">Time</div><div class="value">${(r.processingTimeMs / 1000).toFixed(2)}s</div></div>
    </div>`);

  // Warnings
  if (Array.isArray(r.warnings) && r.warnings.length) {
    blocks.push(`<div>
      <div class="section-title">Warnings</div>
      <div class="warnings">${r.warnings.map((w) => `<span class="warn-chip">${esc(formatCode(w))}</span>`).join("")}</div>
    </div>`);
  }

  // Fields
  const fields = r.fields || {};
  const keys = Object.keys(fields);
  if (keys.length) {
    const rows = keys.map((k) => {
      const f = fields[k] || {};
      const raw = f.rawValue && f.rawValue !== f.value
        ? `<div class="muted-note">raw: ${esc(f.rawValue)}</div>` : "";
      return `<tr>
        <td>${esc(prettyKey(k))}</td>
        <td class="fval">${esc(f.value) || "<span class='muted-note'>—</span>"}${raw}</td>
        <td>${confBar(f.confidence)}</td>
        <td>${f.source ? `<span class="src-tag">${esc(f.source)}</span>` : ""}</td>
      </tr>`;
    }).join("");
    blocks.push(`<div>
      <div class="section-title">Extracted fields</div>
      <table class="fields-table">
        <thead><tr><th>Field</th><th>Value</th><th>Confidence</th><th>Source</th></tr></thead>
        <tbody>${rows}</tbody>
      </table>
    </div>`);
  }

  // QR
  const qr = r.qr;
  if (qr && qr.found) {
    const parsed = qr.parsed && Object.keys(qr.parsed).length
      ? `<dl class="kv">${Object.entries(qr.parsed).map(([k, v]) =>
          `<dt>${esc(prettyKey(k))}</dt><dd>${esc(v)}</dd>`).join("")}</dl>`
      : "";
    const rawBlock = qr.raw ? `<details><summary>Raw QR payload</summary><div class="codeblock">${esc(qr.raw)}</div></details>` : "";
    blocks.push(`<div>
      <div class="section-title">QR / Barcode <span class="src-tag">found</span></div>
      ${parsed}${rawBlock}
    </div>`);
  }

  // Full text
  if (r.ocr?.fullText) {
    blocks.push(`<div>
      <div class="section-title">Full OCR text</div>
      <details><summary>Show recognized text</summary><div class="codeblock">${esc(r.ocr.fullText)}</div></details>
    </div>`);
  }

  // Quality (collapsible raw)
  // engine fallback/runtime note
  const eng = r.engine || {};
  const engNote = [eng.fallback ? `fallback: ${eng.fallback}` : null, eng.runtime ? `runtime: ${eng.runtime}` : null]
    .filter(Boolean).join(" · ");
  if (engNote) blocks.push(`<p class="muted-note">${esc(engNote)}</p>`);

  els.resultContent.innerHTML = blocks.join("");
}

/* ---------- Helpers ---------- */

async function asError(res) {
  let msg = `HTTP ${res.status}`;
  try {
    const body = await res.json();
    if (body.message) msg = body.message;
    if (body.code) msg = `${body.code}: ${msg}`;
  } catch (_) { /* non-JSON body */ }
  return new Error(msg);
}

/* ---------- Health check ---------- */

(async function checkHealth() {
  try {
    const res = await fetch("/actuator/health");
    const ok = res.ok && (await res.json()).status === "UP";
    els.health.textContent = ok ? "● backend online" : "● backend degraded";
    els.health.className = "health " + (ok ? "up" : "down");
  } catch (_) {
    els.health.textContent = "● backend offline";
    els.health.className = "health down";
  }
})();
