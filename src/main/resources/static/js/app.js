/* ============================================================
 * TK Lens — catalog, cart & checkout (shared app state)
 * ============================================================ */
window.TKLens = {
  products: [],
  cart: JSON.parse(localStorage.getItem("tklens_cart") || "[]"),

  saveCart() {
    localStorage.setItem("tklens_cart", JSON.stringify(this.cart));
    this.renderCartBadge();
  },

  addToCart(product, quantity) {
    const existing = this.cart.find(i => i.productId === product.id);
    if (existing) {
      existing.quantity += quantity;
    } else {
      this.cart.push({
        productId: product.id,
        name: product.name,
        unit: product.unit,
        price: Number(product.pricePerUnit),
        hexColor: product.hexColor,
        textureUrl: product.textureUrl || null,
        quantity
      });
    }
    this.saveCart();
    this.toast(`Added ${quantity} ${product.unit}${quantity > 1 ? "s" : ""} of ${product.name}`);
  },

  cartTotal() {
    return this.cart.reduce((sum, i) => sum + i.price * i.quantity, 0);
  },

  renderCartBadge() {
    const count = this.cart.reduce((n, i) => n + i.quantity, 0);
    const badge = document.getElementById("cartBadge");
    badge.textContent = count;
    badge.classList.toggle("hidden", count === 0);
  },

  toast(message) {
    const el = document.getElementById("toast");
    el.textContent = message;
    el.classList.remove("hidden");
    clearTimeout(this._toastTimer);
    this._toastTimer = setTimeout(() => el.classList.add("hidden"), 2600);
  },

  openModal(id) {
    const m = document.getElementById(id);
    m.classList.remove("hidden");
    m.classList.add("flex");
  },

  closeModal(id) {
    const m = document.getElementById(id);
    m.classList.add("hidden");
    m.classList.remove("flex");
  }
};

/* ---------------- Catalog ---------------- */
const CATEGORY_LABEL = { PAINT: "Paint", TILE: "Tile", WALLPAPER: "Wallpaper" };

/** CSS background for a product swatch: real design image when available. */
function swatchStyle(p) {
  if (p.textureUrl) {
    return `background-color:${p.hexColor};background-image:url('${p.textureUrl}');` +
           `background-size:110px 110px;background-repeat:repeat`;
  }
  return `background:${p.hexColor}`;
}

async function loadProducts() {
  const params = new URLSearchParams();
  const q = document.getElementById("searchInput").value.trim();
  const category = document.getElementById("categoryFilter").value;
  const finish = document.getElementById("finishFilter").value;
  if (q) params.set("q", q);
  if (category) params.set("category", category);
  if (finish) params.set("finish", finish);

  const res = await fetch(`/api/products?${params}`);
  TKLens.products = await res.json();
  renderGrid();
}

function renderGrid() {
  const grid = document.getElementById("productGrid");
  const empty = document.getElementById("emptyState");
  document.getElementById("resultCount").textContent =
    `${TKLens.products.length} product${TKLens.products.length === 1 ? "" : "s"}`;
  empty.classList.toggle("hidden", TKLens.products.length > 0);

  grid.innerHTML = TKLens.products.map(p => `
    <div class="bg-white rounded-2xl shadow-sm hover:shadow-md transition overflow-hidden flex flex-col">
      <div class="product-swatch finish-${p.finish.toLowerCase()}" style="${swatchStyle(p)}"></div>
      <div class="p-4 flex flex-col flex-1">
        <div class="flex items-center gap-2 text-[11px] mb-1">
          <span class="bg-stone-100 text-stone-600 rounded px-2 py-0.5 font-medium">${CATEGORY_LABEL[p.category]}</span>
          <span class="bg-amber-100 text-amber-700 rounded px-2 py-0.5 font-medium">${p.finish}</span>
        </div>
        <h3 class="font-bold leading-snug">${p.name}</h3>
        <p class="text-xs text-stone-500 mt-1 flex-1">${p.description || ""}</p>
        <p class="text-sm mt-2">
          <span class="font-bold text-lg">₹${Number(p.pricePerUnit).toFixed(2)}</span>
          <span class="text-stone-500">/ ${p.unit}</span>
          <span class="block text-[11px] text-stone-400">covers ${p.coveragePerUnitSqFt} sq.ft per ${p.unit}</span>
        </p>
        <div class="grid grid-cols-2 gap-2 mt-3">
          <button onclick="openArPreview(${p.id})"
            class="bg-stone-900 hover:bg-stone-700 text-white text-sm font-semibold py-2 rounded-lg">📱 AR Preview</button>
          <button onclick="openEstimator(${p.id})"
            class="bg-amber-500 hover:bg-amber-400 text-stone-900 text-sm font-semibold py-2 rounded-lg">📐 Estimate</button>
        </div>
      </div>
    </div>`).join("");
}

/* ---------------- Cart drawer ---------------- */
function renderCart() {
  const wrap = document.getElementById("cartItems");
  const totalEl = document.getElementById("cartTotal");
  const checkoutBtn = document.getElementById("checkoutBtn");

  if (TKLens.cart.length === 0) {
    wrap.innerHTML = `<p class="text-center text-stone-400 py-10">Your cart is empty.<br>Estimate a project to add materials.</p>`;
    totalEl.textContent = "₹0.00";
    checkoutBtn.disabled = true;
    return;
  }
  checkoutBtn.disabled = false;

  wrap.innerHTML = TKLens.cart.map((item, idx) => `
    <div class="flex items-center gap-3 border border-stone-200 rounded-xl p-3">
      <div class="w-10 h-10 rounded-lg shrink-0 border border-stone-200"
        style="${item.textureUrl
          ? `background-color:${item.hexColor};background-image:url('${item.textureUrl}');background-size:44px 44px;background-repeat:repeat`
          : `background:${item.hexColor}`}"></div>
      <div class="flex-1 min-w-0">
        <p class="text-sm font-semibold truncate">${item.name}</p>
        <p class="text-xs text-stone-500">₹${item.price.toFixed(2)} / ${item.unit}</p>
      </div>
      <div class="flex items-center gap-1">
        <button onclick="changeQty(${idx}, -1)" class="w-7 h-7 rounded bg-stone-100 hover:bg-stone-200">−</button>
        <span class="w-8 text-center text-sm font-semibold">${item.quantity}</span>
        <button onclick="changeQty(${idx}, 1)" class="w-7 h-7 rounded bg-stone-100 hover:bg-stone-200">+</button>
      </div>
      <button onclick="removeItem(${idx})" class="text-stone-400 hover:text-rose-500 ml-1">✕</button>
    </div>`).join("");

  totalEl.textContent = `₹${TKLens.cartTotal().toFixed(2)}`;
}

function changeQty(idx, delta) {
  TKLens.cart[idx].quantity += delta;
  if (TKLens.cart[idx].quantity <= 0) TKLens.cart.splice(idx, 1);
  TKLens.saveCart();
  renderCart();
}

function removeItem(idx) {
  TKLens.cart.splice(idx, 1);
  TKLens.saveCart();
  renderCart();
}

/* ---------------- Checkout ---------------- */
async function submitCheckout(event) {
  event.preventDefault();
  const payload = {
    customerName: document.getElementById("coName").value.trim(),
    email: document.getElementById("coEmail").value.trim(),
    phone: document.getElementById("coPhone").value.trim(),
    address: document.getElementById("coAddress").value.trim(),
    items: TKLens.cart.map(i => ({ productId: i.productId, quantity: i.quantity }))
  };

  const res = await fetch("/api/orders/checkout", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    const err = await res.json().catch(() => ({}));
    TKLens.toast(err.message || "Checkout failed — please review your details.");
    return;
  }
  const order = await res.json();
  TKLens.cart = [];
  TKLens.saveCart();
  TKLens.closeModal("checkoutModal");
  TKLens.closeModal("cartDrawer");
  window.location.href = `/invoice/${order.id}`;
}

/* ---------------- Wiring ---------------- */
document.addEventListener("DOMContentLoaded", () => {
  loadProducts();
  TKLens.renderCartBadge();

  let debounce;
  document.getElementById("searchInput").addEventListener("input", () => {
    clearTimeout(debounce);
    debounce = setTimeout(loadProducts, 250);
  });
  document.getElementById("categoryFilter").addEventListener("change", loadProducts);
  document.getElementById("finishFilter").addEventListener("change", loadProducts);

  document.getElementById("cartBtn").addEventListener("click", () => {
    renderCart();
    TKLens.openModal("cartDrawer");
  });
  document.getElementById("checkoutBtn").addEventListener("click", () => {
    TKLens.closeModal("cartDrawer");
    TKLens.openModal("checkoutModal");
  });
  document.getElementById("checkoutForm").addEventListener("submit", submitCheckout);

  document.querySelectorAll("[data-close]").forEach(btn =>
    btn.addEventListener("click", () => TKLens.closeModal(btn.dataset.close)));
});