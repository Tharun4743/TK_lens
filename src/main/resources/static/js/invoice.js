/* ============================================================
 * TK Lens — Invoice / Receipt renderer
 * ============================================================ */
document.addEventListener("DOMContentLoaded", async () => {
  const orderId = window.TKLENS_ORDER_ID;
  try {
    const res = await fetch(`/api/orders/${orderId}/invoice`);
    if (!res.ok) throw new Error();
    const order = await res.json();

    document.getElementById("invNumber").textContent = order.orderNumber;
    document.getElementById("invDate").textContent =
      new Date(order.createdAt).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" });
    document.getElementById("invStatus").textContent = order.status;
    document.getElementById("invCustomer").textContent = order.customerName;
    document.getElementById("invEmail").textContent = order.email;
    document.getElementById("invPhone").textContent = order.phone || "";
    document.getElementById("invAddress").textContent = order.address;

    document.getElementById("invItems").innerHTML = order.items.map(item => `
      <tr class="border-b border-stone-100">
        <td class="py-2.5">${item.productName}</td>
        <td class="py-2.5 text-right">₹${Number(item.unitPrice).toFixed(2)} / ${item.unit}</td>
        <td class="py-2.5 text-center">${item.quantity}</td>
        <td class="py-2.5 text-right font-semibold">₹${Number(item.lineTotal).toFixed(2)}</td>
      </tr>`).join("");

    document.getElementById("invSubtotal").textContent = `₹${Number(order.totalAmount).toFixed(2)}`;
    document.getElementById("invTotal").textContent = `₹${Number(order.totalAmount).toFixed(2)}`;
  } catch {
    document.getElementById("invoiceCard").classList.add("hidden");
    document.getElementById("invError").classList.remove("hidden");
  }
});