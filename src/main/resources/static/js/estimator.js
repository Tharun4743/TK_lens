/* ============================================================
 * TK Lens — Material Estimator panel
 * ============================================================ */
let lastEstimate = null;

function openEstimator(productId) {
  const select = document.getElementById("estProduct");
  if (select.options.length === 0 && TKLens.products.length) {
    select.innerHTML = TKLens.products.map(p =>
      `<option value="${p.id}">${p.name} (${CATEGORY_LABEL[p.category]})</option>`).join("");
  }
  if (productId) select.value = productId;
  document.getElementById("estResult").classList.add("hidden");
  TKLens.openModal("estModal");
}

function updateDim2Label() {
  const surface = document.getElementById("estSurface").value;
  document.getElementById("estDim2Label").textContent =
    surface === "WALL" ? "Height (ft)" : "Width (ft)";
}

async function submitEstimate(event) {
  if (typeof TKLens === "undefined") {
    alert("App scripts are stale — please hard-refresh the page (Ctrl+Shift+R).");
    return;
  }
  event.preventDefault();
  const surface = document.getElementById("estSurface").value;
  const lengthFt = parseFloat(document.getElementById("estLength").value);
  const dim2 = parseFloat(document.getElementById("estDim2").value);

  const payload = {
    productId: Number(document.getElementById("estProduct").value),
    surfaceType: surface,
    lengthFt
  };
  if (surface === "WALL") payload.heightFt = dim2;
  else payload.widthFt = dim2;

  const res = await fetch("/api/estimator/calculate", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    const err = await res.json().catch(() => ({}));
    TKLens.toast(err.message || "Estimation failed.");
    return;
  }
  lastEstimate = await res.json();
  renderEstimate(lastEstimate);
}

function renderEstimate(e) {
  const box = document.getElementById("estResult");
  const logic = e.coatsApplied > 0
    ? `${e.coatsApplied}-coat multiplier applied`
    : `+${e.wastagePercent}% wastage buffer applied`;

  box.innerHTML = `
    <div class="space-y-1 text-sm">
      <div class="flex justify-between"><span class="text-stone-500">Surface area</span>
        <span class="font-semibold">${e.areaSqFt.toFixed(2)} sq.ft</span></div>
      <div class="flex justify-between"><span class="text-stone-500">Effective area</span>
        <span class="font-semibold">${e.effectiveAreaSqFt.toFixed(2)} sq.ft</span></div>
      <div class="flex justify-between"><span class="text-stone-500">${logic}</span>
        <span class="text-[11px] bg-sky-100 text-sky-700 rounded px-2 py-0.5 self-center">auto</span></div>
      <div class="flex justify-between text-base font-bold border-t pt-2 mt-2">
        <span>Required quantity</span>
        <span>${e.requiredQuantity} ${e.unit}${e.requiredQuantity > 1 ? "s" : ""}</span></div>
      <div class="flex justify-between"><span class="text-stone-500">Estimated cost</span>
        <span class="font-bold">₹${Number(e.estimatedCost).toFixed(2)}</span></div>
      <button id="estAddToCart"
        class="w-full mt-3 bg-emerald-600 hover:bg-emerald-500 text-white font-semibold py-2.5 rounded-lg">
        Add to Cart</button>
    </div>`;
  box.classList.remove("hidden");

  document.getElementById("estAddToCart").addEventListener("click", () => {
    const product = TKLens.products.find(p => p.id === e.productId);
    if (product) {
      TKLens.addToCart(product, e.requiredQuantity);
      TKLens.closeModal("estModal");
    }
  });
}

document.addEventListener("DOMContentLoaded", () => {
  document.getElementById("estForm").addEventListener("submit", submitEstimate);
  document.getElementById("estSurface").addEventListener("change", updateDim2Label);
});