/* ============================================================
 * TK Lens — Live AR Preview Engine (v2)
 * WebRTC getUserMedia camera + HTML5 2D Canvas compositing.
 * Detected surfaces are overlaid with canvas blend modes
 * (multiply / color / soft-light) so real room lighting and
 * shadows remain visible through the virtual finish.
 *
 * v2 improvements:
 *  - Per-surface visibility chips (toggle regions on/off)
 *  - Auto-detect mode (re-runs detection every few seconds)
 *  - Client-side luminance-gradient refinement of the
 *    deterministic fallback layout using the real frame
 *  - Multi-segment tape measure with calibration presets,
 *    Shift axis-lock, persistent measurement list and
 *    "use in estimator" hand-off
 * ============================================================ */
const AR = {
  stream: null,
  facingMode: "environment",
  product: null,
  surfaces: [],
  surfaceEnabled: {},      // index -> boolean (visibility per detected region)
  provider: null,
  running: false,
  detecting: false,
  autoDetect: false,
  autoTimer: null,

  // Finish -> canvas globalCompositeOperation mapping
  blendMap: {
    MATTE: "multiply",
    SATIN: "soft-light",
    GLOSSY: "soft-light",
    TEXTURED: "color",
    POLISHED: "color"
  },

  surfaceColors: { WALL: "#38bdf8", FLOOR: "#f59e0b", CEILING: "#a78bfa" },

  // Texture image cache: url -> HTMLImageElement | "loading" | "error"
  textureCache: {},

  // Tape measure state (multi-segment)
  tape: {
    active: false,
    pxPerFt: null,
    start: null,
    live: null,
    measurements: [],      // { x1, y1, x2, y2, feet }
    pending: null          // line awaiting calibration
  }
};

/* ---------------- Camera ---------------- */
async function startCamera() {
  stopCamera(false);
  try {
    AR.stream = await navigator.mediaDevices.getUserMedia({
      video: { facingMode: AR.facingMode, width: { ideal: 1280 }, height: { ideal: 720 } },
      audio: false
    });
  } catch (err) {
    arStatus("Camera access denied or unavailable: " + err.message, true);
    return;
  }
  const video = document.getElementById("arVideo");
  video.srcObject = AR.stream;
  await video.play();

  AR.running = true;
  document.getElementById("arPlaceholder").classList.add("hidden");
  document.getElementById("switchCamBtn").disabled = false;
  document.getElementById("detectBtn").disabled = false;
  document.getElementById("tapeBtn").disabled = false;
  arStatus("Camera live — capture a frame and detect surfaces");
  requestAnimationFrame(drawLoop);
}

function stopCamera(hidePlaceholder = true) {
  if (AR.stream) {
    AR.stream.getTracks().forEach(t => t.stop());
    AR.stream = null;
  }
  AR.running = false;
  stopAutoDetect();
  if (hidePlaceholder) {
    document.getElementById("arPlaceholder").classList.remove("hidden");
    document.getElementById("switchCamBtn").disabled = true;
    document.getElementById("detectBtn").disabled = true;
    document.getElementById("tapeBtn").disabled = true;
    const canvas = document.getElementById("arCanvas");
    canvas.getContext("2d").clearRect(0, 0, canvas.width, canvas.height);
    arStatus("");
  }
}

function switchCamera() {
  AR.facingMode = AR.facingMode === "environment" ? "user" : "environment";
  startCamera();
}

/* ---------------- Render loop ---------------- */
function drawLoop() {
  if (!AR.running) return;
  const video = document.getElementById("arVideo");
  const canvas = document.getElementById("arCanvas");

  if (video.videoWidth) {
    if (canvas.width !== video.videoWidth) canvas.width = video.videoWidth;
    if (canvas.height !== video.videoHeight) canvas.height = video.videoHeight;
    const ctx = canvas.getContext("2d");
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
    compositeFinish(ctx, canvas);
    drawSurfaceOutlines(ctx, canvas);
    drawTape(ctx, canvas);
  }
  requestAnimationFrame(drawLoop);
}

/* ---------------- Texture loading ---------------- */
/**
 * Loads (and caches) the product's design texture. Returns the decoded
 * HTMLImageElement once ready, or null while loading / on error — callers
 * fall back to the flat hex color in that case.
 */
function getTextureImage(product) {
  if (!product || !product.textureUrl) return null;
  const cached = AR.textureCache[product.textureUrl];
  if (cached instanceof HTMLImageElement) return cached;
  if (cached === "loading" || cached === "error") return null;
  AR.textureCache[product.textureUrl] = "loading";
  const img = new Image();
  img.onload = () => { AR.textureCache[product.textureUrl] = img; };
  img.onerror = () => { AR.textureCache[product.textureUrl] = "error"; };
  img.src = product.textureUrl;
  return null;
}

/**
 * Builds a repeating canvas pattern for a texture, scaled so one design
 * repeat covers a realistic physical size on the surface (tiles ~1.5 ft,
 * wallpaper motifs ~2 ft across the frame).
 */
function getTexturePattern(ctx, product, regionWidth) {
  const img = getTextureImage(product);
  if (!img || !img.naturalWidth) return null;
  const pattern = ctx.createPattern(img, "repeat");
  if (!pattern) return null;
  const scale = Math.max(24, regionWidth * 0.22) / img.naturalWidth;
  if (typeof pattern.setTransform === "function") {
    pattern.setTransform(new DOMMatrix().scale(scale));
  }
  return pattern;
}

/* ---------------- Finish compositing ---------------- */
function compositeFinish(ctx, canvas) {
  if (!AR.product || AR.surfaces.length === 0) return;
  const opacity = Number(document.getElementById("opacitySlider").value) / 100;

  AR.surfaces.forEach((surface, idx) => {
    if (AR.surfaceEnabled[idx] === false) return; // hidden via chip toggle
    const x = (surface.x / 100) * canvas.width;
    const y = (surface.y / 100) * canvas.height;
    const w = (surface.width / 100) * canvas.width;
    const h = (surface.height / 100) * canvas.height;

    ctx.save();
    ctx.globalAlpha = opacity;
    ctx.globalCompositeOperation = AR.blendMap[AR.product.finish] || "multiply";

    // Real design texture (tiles / wallpapers) when available, else flat color
    const pattern = getTexturePattern(ctx, AR.product, w);
    ctx.fillStyle = pattern || AR.product.hexColor;
    ctx.fillRect(x, y, w, h);

    // Glossy / polished finishes get a specular sheen on top
    if (AR.product.finish === "GLOSSY" || AR.product.finish === "POLISHED") {
      ctx.globalCompositeOperation = "screen";
      ctx.globalAlpha = opacity * 0.25;
      const grad = ctx.createLinearGradient(x, y, x + w, y + h);
      grad.addColorStop(0, "rgba(255,255,255,0.9)");
      grad.addColorStop(0.35, "rgba(255,255,255,0.0)");
      ctx.fillStyle = grad;
      ctx.fillRect(x, y, w, h);
    }

    // Textured finishes get a subtle procedural grain
    if (AR.product.finish === "TEXTURED") {
      ctx.globalCompositeOperation = "overlay";
      ctx.globalAlpha = opacity * 0.18;
      ctx.fillStyle = "#000";
      const step = Math.max(6, Math.floor(canvas.width / 120));
      for (let ty = y; ty < y + h; ty += step * 2) {
        for (let tx = x + ((ty / step) % 2) * step; tx < x + w; tx += step * 2) {
          ctx.fillRect(tx, ty, step, step);
        }
      }
    }
    ctx.restore();
  });
}

function drawSurfaceOutlines(ctx, canvas) {
  if (AR.surfaces.length === 0) return;
  ctx.save();
  ctx.setLineDash([8, 6]);
  ctx.lineWidth = 2;
  ctx.font = "600 13px system-ui";
  AR.surfaces.forEach((s, idx) => {
    const enabled = AR.surfaceEnabled[idx] !== false;
    const x = (s.x / 100) * canvas.width;
    const y = (s.y / 100) * canvas.height;
    const w = (s.width / 100) * canvas.width;
    const h = (s.height / 100) * canvas.height;
    const color = AR.surfaceColors[s.type] || "#fff";
    ctx.strokeStyle = enabled ? color : "rgba(255,255,255,0.25)";
    ctx.strokeRect(x, y, w, h);
    if (enabled) {
      ctx.fillStyle = color;
      ctx.fillText(`${s.type} (${Math.round(s.confidence * 100)}%)`, x + 8, y + 20);
    }
  });
  ctx.restore();
}
/* ---------------- Surface detection ---------------- */
async function detectSurfaces(silent = false) {
  if (AR.detecting || !AR.running) return;
  AR.detecting = true;
  const btn = document.getElementById("detectBtn");
  if (!silent) {
    btn.disabled = true;
    btn.textContent = "🧠 Detecting…";
    arStatus("🧠 Detecting surfaces…");
  }

  const video = document.getElementById("arVideo");
  const canvas = document.createElement("canvas");
  canvas.width = video.videoWidth || 640;
  canvas.height = video.videoHeight || 480;
  canvas.getContext("2d").drawImage(video, 0, 0, canvas.width, canvas.height);
  const image = canvas.toDataURL("image/jpeg", 0.8);

  try {
    const res = await fetch("/api/vision/detect-surfaces", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ image, frameWidth: canvas.width, frameHeight: canvas.height })
    });
    if (!res.ok) throw new Error("Detection request failed");
    const data = await res.json();

    // When the server fell back to the deterministic layout, refine it
    // client-side using the real frame's luminance gradients.
    if (data.provider === "DETERMINISTIC_FALLBACK") {
      const refined = refineFallbackFromFrame(canvas);
      if (refined) data.surfaces = refined;
    }

    AR.surfaces = data.surfaces;
    AR.provider = data.provider;
    AR.surfaceEnabled = {};
    data.surfaces.forEach((_, i) => { AR.surfaceEnabled[i] = true; });

    if (!silent) {
      arStatus(`Surfaces detected via ${prettyProvider(data.provider)} — ${data.surfaces.length} regions`);
    }
    renderSurfaceChips();
    renderLegend();
  } catch (err) {
    if (!silent) arStatus("Detection failed: " + err.message, true);
  } finally {
    AR.detecting = false;
    btn.disabled = false;
    btn.textContent = "🧠 Detect Surfaces";
  }
}

/**
 * Client-side refinement of the deterministic fallback: computes per-row
 * average luminance of the captured frame and locates the strongest
 * bright->dark transitions (ceiling line in the top 40%, floor line in the
 * bottom 55%). Returns refined regions or null if the frame is ambiguous.
 */
function refineFallbackFromFrame(frameCanvas) {
  let img;
  try {
    const ctx = frameCanvas.getContext("2d", { willReadFrequently: true });
    img = ctx.getImageData(0, 0, frameCanvas.width, frameCanvas.height).data;
  } catch { return null; }

  const { width, height } = frameCanvas;
  const rows = [];
  for (let y = 0; y < height; y += 2) {
    let sum = 0, n = 0;
    for (let x = 0; x < width; x += 4) {
      const i = (y * width + x) * 4;
      sum += 0.299 * img[i] + 0.587 * img[i + 1] + 0.114 * img[i + 2];
      n++;
    }
    rows.push(sum / n);
  }
  // Smooth with a moving average
  const sm = rows.map((_, i) => {
    let s = 0, c = 0;
    for (let k = Math.max(0, i - 4); k <= Math.min(rows.length - 1, i + 4); k++) { s += rows[k]; c++; }
    return s / c;
  });

  let ceilIdx = -1, ceilMax = 0, floorIdx = -1, floorMax = 0;
  const ceilLimit = Math.floor(sm.length * 0.40);
  const floorStart = Math.floor(sm.length * 0.45);
  for (let i = 2; i < ceilLimit; i++) {
    const d = sm[i - 2] - sm[i];
    if (d > ceilMax) { ceilMax = d; ceilIdx = i; }
  }
  for (let i = floorStart; i < sm.length - 2; i++) {
    const d = sm[i - 2] - sm[i];
    if (d > floorMax) { floorMax = d; floorIdx = i; }
  }
  if (ceilIdx < 0 || floorIdx < 0) return null;

  const ceilPct = (ceilIdx / sm.length) * 100;
  const floorPct = (floorIdx / sm.length) * 100;
  // Sanity-check the geometry before trusting it
  if (ceilPct < 4 || ceilPct > 38) return null;
  if (floorPct < 50 || floorPct > 96) return null;
  if (floorPct - ceilPct < 20) return null;

  return [
    { type: "CEILING", x: 0, y: 0, width: 100, height: round1(ceilPct), confidence: 0.62 },
    { type: "WALL", x: 0, y: round1(ceilPct), width: 100, height: round1(floorPct - ceilPct), confidence: 0.66 },
    { type: "FLOOR", x: 0, y: round1(floorPct), width: 100, height: round1(100 - floorPct), confidence: 0.62 }
  ];
}

const round1 = v => Math.round(v * 10) / 10;

function prettyProvider(p) {
  return { NVIDIA_NIM: "NVIDIA NIM", GEMINI_VISION: "Gemini Vision", DETERMINISTIC_FALLBACK: "deterministic fallback layout" }[p] || p;
}

/* ---------------- Surface chips (visibility toggles) ---------------- */
function renderSurfaceChips() {
  const el = document.getElementById("surfaceChips");
  if (!el) return;
  if (AR.surfaces.length === 0) { el.innerHTML = ""; return; }
  el.innerHTML = `<span class="text-[11px] text-stone-500 mr-1">Surfaces:</span>` +
    AR.surfaces.map((s, i) => {
      const on = AR.surfaceEnabled[i] !== false;
      const color = AR.surfaceColors[s.type] || "#fff";
      return `<button data-surface-toggle="${i}"
        class="text-[11px] rounded-full px-2.5 py-1 border transition ${on
          ? "border-stone-600 bg-stone-800 text-white"
          : "border-stone-800 bg-stone-900 text-stone-600 line-through"}">
        <span style="color:${on ? color : "#57534e"}">●</span> ${s.type} ${Math.round(s.confidence * 100)}%
      </button>`;
    }).join("");
  el.querySelectorAll("[data-surface-toggle]").forEach(btn =>
    btn.addEventListener("click", () => {
      const i = Number(btn.dataset.surfaceToggle);
      AR.surfaceEnabled[i] = AR.surfaceEnabled[i] === false;
      renderSurfaceChips();
      renderLegend();
    }));
}

function renderLegend() {
  const el = document.getElementById("arLegend");
  if (!AR.product || AR.surfaces.length === 0) { el.textContent = ""; return; }
  const active = AR.surfaces.filter((_, i) => AR.surfaceEnabled[i] !== false);
  const hasDesign = AR.product.textureUrl &&
    AR.textureCache[AR.product.textureUrl] instanceof HTMLImageElement;
  el.innerHTML = `Finish <b style="color:${AR.product.hexColor}">■</b> ${AR.product.name}
    (${AR.product.finish})${hasDesign ? " — <b class='text-amber-300'>real design pattern</b>" : ""}
    composited with blend mode
    <code class="bg-stone-800 px-1 rounded">${AR.blendMap[AR.product.finish]}</code>
    over ${active.length ? active.map(s => s.type.toLowerCase()).join(", ") : "<i>no surfaces selected</i>"}.`;
}

/* ---------------- Auto-detect mode ---------------- */
function toggleAutoDetect(on) {
  AR.autoDetect = on;
  stopAutoDetect();
  if (on && AR.running) {
    detectSurfaces(true);
    AR.autoTimer = setInterval(() => detectSurfaces(true), 3000);
    arStatus("🔁 Auto-detect on — re-scanning every 3s");
  }
}

function stopAutoDetect() {
  if (AR.autoTimer) { clearInterval(AR.autoTimer); AR.autoTimer = null; }
  AR.autoDetect = false;
  const chk = document.getElementById("autoDetectChk");
  if (chk) chk.checked = false;
}

/* ---------------- Tape measure (multi-segment) ---------------- */
function toggleTape() {
  AR.tape.active = !AR.tape.active;
  AR.tape.start = AR.tape.live = null;
  document.getElementById("tapeBtn").classList.toggle("bg-sky-600", AR.tape.active);
  document.getElementById("tapeBtn").classList.toggle("bg-stone-700", !AR.tape.active);
  document.getElementById("tapePanel").classList.toggle("hidden", !AR.tape.active);
  renderTapePanel();
  arStatus(AR.tape.active
    ? (AR.tape.pxPerFt
      ? "📏 Tape measure: drag to measure (hold Shift to lock horizontal/vertical)"
      : "📏 Tape measure: drag across a known distance to calibrate")
    : "Tape measure off");
}

function canvasPoint(evt) {
  const canvas = document.getElementById("arCanvas");
  const rect = canvas.getBoundingClientRect();
  return {
    x: (evt.clientX - rect.left) * (canvas.width / rect.width),
    y: (evt.clientY - rect.top) * (canvas.height / rect.height)
  };
}

function drawTape(ctx, canvas) {
  const t = AR.tape;
  if (!t.active) return;

  // Persistent completed measurements
  ctx.save();
  ctx.font = "700 15px system-ui";
  for (const m of t.measurements) {
    ctx.strokeStyle = "#22d3ee";
    ctx.lineWidth = 3;
    ctx.setLineDash([]);
    ctx.beginPath();
    ctx.moveTo(m.x1, m.y1);
    ctx.lineTo(m.x2, m.y2);
    ctx.stroke();
    // End ticks perpendicular to the line
    const ang = Math.atan2(m.y2 - m.y1, m.x2 - m.x1) + Math.PI / 2;
    const tick = 10;
    for (const [px, py] of [[m.x1, m.y1], [m.x2, m.y2]]) {
      ctx.beginPath();
      ctx.moveTo(px - Math.cos(ang) * tick, py - Math.sin(ang) * tick);
      ctx.lineTo(px + Math.cos(ang) * tick, py + Math.sin(ang) * tick);
      ctx.stroke();
    }
    const label = `${m.feet.toFixed(2)} ft`;
    const lx = (m.x1 + m.x2) / 2, ly = (m.y1 + m.y2) / 2;
    ctx.fillStyle = "rgba(0,0,0,0.65)";
    const tw = ctx.measureText(label).width;
    ctx.fillRect(lx - tw / 2 - 6, ly - 30, tw + 12, 22);
    ctx.fillStyle = "#22d3ee";
    ctx.fillText(label, lx - tw / 2, ly - 13);
  }

  // Live drag preview (dashed)
  if (t.start && t.live) {
    ctx.strokeStyle = "#67e8f9";
    ctx.lineWidth = 2;
    ctx.setLineDash([10, 8]);
    ctx.beginPath();
    ctx.moveTo(t.start.x, t.start.y);
    ctx.lineTo(t.live.x, t.live.y);
    ctx.stroke();
    const px = Math.hypot(t.live.x - t.start.x, t.live.y - t.start.y);
    const label = t.pxPerFt ? `${(px / t.pxPerFt).toFixed(2)} ft` : `${Math.round(px)} px`;
    ctx.setLineDash([]);
    ctx.fillStyle = "#67e8f9";
    ctx.fillText(label, (t.start.x + t.live.x) / 2 + 10, (t.start.y + t.live.y) / 2 - 10);
  }
  ctx.restore();
}

function initTapeEvents() {
  const canvas = document.getElementById("arCanvas");
  canvas.addEventListener("pointerdown", e => {
    if (!AR.tape.active) return;
    AR.tape.start = canvasPoint(e);
    AR.tape.live = null;
  });
  canvas.addEventListener("pointermove", e => {
    if (!AR.tape.active || !AR.tape.start) return;
    const p = canvasPoint(e);
    // Shift = axis lock (horizontal or vertical)
    if (e.shiftKey) {
      const dx = Math.abs(p.x - AR.tape.start.x);
      const dy = Math.abs(p.y - AR.tape.start.y);
      p.x = dx >= dy ? p.x : AR.tape.start.x;
      p.y = dy > dx ? p.y : AR.tape.start.y;
    }
    AR.tape.live = p;
  });
  canvas.addEventListener("pointerup", e => {
    if (!AR.tape.active || !AR.tape.start) return;
    const start = AR.tape.start;
    let end = canvasPoint(e);
    if (e.shiftKey) {
      const dx = Math.abs(end.x - start.x);
      const dy = Math.abs(end.y - start.y);
      end = { x: dx >= dy ? end.x : start.x, y: dy > dx ? end.y : start.y };
    }
    const px = Math.hypot(end.x - start.x, end.y - start.y);
    AR.tape.start = AR.tape.live = null;
    if (px < 10) return;

    if (!AR.tape.pxPerFt) {
      // First drag calibrates the scale
      AR.tape.pending = { x1: start.x, y1: start.y, x2: end.x, y2: end.y, px };
      openCalibration();
      return;
    }
    AR.tape.measurements.push({
      x1: start.x, y1: start.y, x2: end.x, y2: end.y,
      feet: px / AR.tape.pxPerFt
    });
    renderTapePanel();
  });
}
/* ---------------- Tape calibration ---------------- */
const TAPE_PRESETS = [
  { label: "💳 Credit / ID card (long edge)", feet: 0.281 },
  { label: "📄 A4 sheet (short edge)", feet: 0.689 },
  { label: "📃 US Letter (long edge)", feet: 0.917 },
  { label: "🚪 Standard door width", feet: 3.0 },
  { label: "🧱 Single brick / tile edge", feet: 0.667 }
];

function openCalibration() {
  const list = document.getElementById("tapePresetList");
  list.innerHTML = TAPE_PRESETS.map((p, i) =>
    `<button data-preset="${i}" class="w-full text-left text-sm border border-stone-300 hover:border-amber-400 hover:bg-amber-50 rounded-lg px-3 py-2 transition">
       ${p.label} <span class="text-stone-400 text-xs">— ${(p.feet * 12).toFixed(1)} in</span>
     </button>`).join("");
  list.querySelectorAll("[data-preset]").forEach(btn =>
    btn.addEventListener("click", () => applyCalibration(TAPE_PRESETS[Number(btn.dataset.preset)].feet)));
  document.getElementById("tapeCustomFeet").value = "";
  TKLens.openModal("tapeCalibModal");
}

function applyCalibration(feet) {
  if (!(feet > 0) || !AR.tape.pending) return;
  AR.tape.pxPerFt = AR.tape.pending.px / feet;
  const p = AR.tape.pending;
  AR.tape.measurements.push({ x1: p.x1, y1: p.y1, x2: p.x2, y2: p.y2, feet });
  AR.tape.pending = null;
  TKLens.closeModal("tapeCalibModal");
  renderTapePanel();
  arStatus(`📏 Calibrated: ${AR.tape.pxPerFt.toFixed(1)} px = 1 ft. Drag to measure (Shift = axis lock).`);
}

function submitCustomCalibration(event) {
  event.preventDefault();
  const feet = parseFloat(document.getElementById("tapeCustomFeet").value);
  if (feet > 0) applyCalibration(feet);
}

/* ---------------- Tape measurement panel ---------------- */
function renderTapePanel() {
  const list = document.getElementById("tapeList");
  const scaleEl = document.getElementById("tapeScale");
  const useBtn = document.getElementById("tapeUseBtn");
  const clearBtn = document.getElementById("tapeClearBtn");

  scaleEl.textContent = AR.tape.pxPerFt
    ? `Scale: ${AR.tape.pxPerFt.toFixed(1)} px = 1 ft`
    : "Not calibrated — drag a line first";

  if (AR.tape.measurements.length === 0) {
    list.innerHTML = `<p class="text-stone-500 text-xs">No measurements yet.</p>`;
  } else {
    list.innerHTML = AR.tape.measurements.map((m, i) =>
      `<div class="flex items-center justify-between text-xs bg-stone-800 rounded px-2 py-1.5">
         <span>M${i + 1}: <b class="text-cyan-300">${m.feet.toFixed(2)} ft</b></span>
         <button data-tape-del="${i}" class="text-stone-500 hover:text-rose-400">✕</button>
       </div>`).join("");
    list.querySelectorAll("[data-tape-del]").forEach(btn =>
      btn.addEventListener("click", () => {
        AR.tape.measurements.splice(Number(btn.dataset.tapeDel), 1);
        renderTapePanel();
      }));
  }

  const last = AR.tape.measurements[AR.tape.measurements.length - 1];
  useBtn.disabled = !last;
  clearBtn.disabled = AR.tape.measurements.length === 0;
}

function useLastMeasurement() {
  const last = AR.tape.measurements[AR.tape.measurements.length - 1];
  if (!last) return;
  document.getElementById("estLength").value = last.feet.toFixed(2);
  TKLens.toast(`Length ${last.feet.toFixed(2)} ft copied to the estimator`);
  TKLens.openModal("estModal");
}

function clearMeasurements() {
  AR.tape.measurements = [];
  renderTapePanel();
}

function recalibrate() {
  AR.tape.pxPerFt = null;
  AR.tape.measurements = [];
  renderTapePanel();
  arStatus("📏 Scale reset — drag across a known distance to recalibrate");
}

/* ---------------- Helpers ---------------- */
function arStatus(message, isError = false) {
  const el = document.getElementById("arStatus");
  el.textContent = message;
  el.classList.toggle("hidden", !message);
  el.classList.toggle("text-rose-400", isError);
}

function openArPreview(productId) {
  AR.product = TKLens.products.find(p => p.id === productId) || null;
  AR.surfaces = [];
  AR.surfaceEnabled = {};
  AR.provider = null;
  document.getElementById("arProductName").textContent = AR.product ? AR.product.name : "";
  document.getElementById("surfaceChips").innerHTML = "";
  document.getElementById("arLegend").textContent = "";
  TKLens.openModal("arModal");
  startCamera();
}

document.addEventListener("DOMContentLoaded", () => {
  document.getElementById("startCamBtn").addEventListener("click", startCamera);
  document.getElementById("switchCamBtn").addEventListener("click", switchCamera);
  document.getElementById("detectBtn").addEventListener("click", () => detectSurfaces(false));
  document.getElementById("tapeBtn").addEventListener("click", toggleTape);
  document.getElementById("autoDetectChk").addEventListener("change", e => toggleAutoDetect(e.target.checked));
  document.getElementById("tapeUseBtn").addEventListener("click", useLastMeasurement);
  document.getElementById("tapeClearBtn").addEventListener("click", clearMeasurements);
  document.getElementById("tapeRecalBtn").addEventListener("click", recalibrate);
  document.getElementById("tapeCalibForm").addEventListener("submit", submitCustomCalibration);
  initTapeEvents();

  // Stop camera + auto-detect when the AR modal is closed
  const observer = new MutationObserver(() => {
    const modal = document.getElementById("arModal");
    if (modal.classList.contains("hidden") && AR.running) stopCamera();
  });
  observer.observe(document.getElementById("arModal"), { attributes: true, attributeFilter: ["class"] });
});