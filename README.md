# TK Lens — Live AR Virtual Showroom & AI Surface Estimation Portal

**See it on your wall before you buy it.**

TK Lens is a full-stack virtual showroom platform built with **Java 21**, **Spring Boot 3.3.5**, **PostgreSQL**, **Thymeleaf**, **Tailwind CSS**, **WebRTC `getUserMedia`**, **HTML5 2D Canvas compositing**, and **AI Vision Surface Detection** (NVIDIA NIM → Google Gemini Vision → deterministic fallback). It enables homeowners, interior designers, and showroom customers to preview paints, tiles, and wallpapers on their live walls and floors — with realistic lighting/shadow blending, automated material quantity estimation, and an end-to-end showroom checkout flow with printable invoices.

---

## 1. 📌 Problem Statement & Context

When painting a room, tiling a wall, or selecting architectural finishes, buyers face three major friction points:

1. **Swatch-to-Room Perception Gap**: Small physical catalog swatches or static product photos fail to show how a color, texture, or finish (matte vs. glossy) will actually look under a room's real ambient lighting and shadows.
2. **Material Estimation Errors & Wastage**: Manual area calculations frequently miss **coat multipliers** (e.g., 2-coat paint coverage) and **wastage buffers** (e.g., +10% tile/wallpaper cutting allowance), leading to under-ordering or costly surplus.
3. **Disconnected Preview-to-Purchase Flow**: Traditional interior tools separate visualizers, calculators, and e-commerce catalogs into different apps, forcing users to switch contexts before ordering.

---

## 2. 🔍 Existing Solutions & Critical Gaps

| Evaluation Dimension | Physical Catalog Swatches | Static Room Visualizer Apps | Basic Paint Calculator Sites | **TK Lens Platform** |
| :--- | :--- | :--- | :--- | :--- |
| **Finish Preview Fidelity** | ⚠️ Tiny chips, wrong lighting context | ⚠️ Stock room photos only | ❌ None | ✅ **Live AR camera compositing with `multiply` / `color` / `soft-light` blend modes preserving real shadows** |
| **Surface Identification** | ❌ Manual guesswork | ❌ Manual selection | ❌ None | ✅ **AI surface detection (NVIDIA NIM → Gemini Vision → deterministic fallback) + client-side luminance-gradient refinement** |
| **Quantity Accuracy** | ❌ Salesperson guesswork | ❌ None | ⚠️ Often ignores coats/wastage | ✅ **2-coat paint multiplier + 10% tile/wallpaper wastage buffer, server-computed** |
| **Preview-to-Purchase Flow** | ⚠️ Separate showroom visit | ❌ No commerce | ❌ No commerce | ✅ **Unified catalog → AR preview → estimate → cart → checkout → printable invoice** |
| **Hardware / Install Cost** | ✅ Zero | ❌ App install + LiDAR-class devices | ✅ Zero | ✅ **Zero install — browser-only WebRTC + Canvas on any smartphone or laptop** |

---

## 3. 💡 Proposed Solution & Architectural Innovation

TK Lens combines live AR compositing, AI surface detection, deterministic quantity math, and commerce in a single browser session — with **zero proprietary hardware and zero client installs**:

- **Realistic AR Compositing Engine (client-side, low latency)**: A WebRTC `getUserMedia` camera feed (front/rear lens) is rendered into an HTML5 2D Canvas. Detected surfaces are overlaid with the selected finish using canvas blend modes — `multiply`, `color`, and `soft-light` — so the room's **real shadows and lighting remain visible through the finish**. Glossy finishes receive a procedural specular sheen; textured finishes receive procedural grain. All 8 tiles and 8 wallpapers ship with **handcrafted seamless SVG designs** (marble veining, herringbone parquet, terrazzo chips, art-deco fans, botanical prints…) composited as repeating patterns via `createPattern`.
- **Three-Tier AI Surface Detection with Graceful Degradation**: `POST /api/vision/detect-surfaces` orchestrates **NVIDIA NIM Vision** (primary) → **Google Gemini Vision** (secondary) → **deterministic fallback layout** (always available). When the server falls back, the client refines regions by analyzing the actual captured frame — per-row luminance gradients locate ceiling/floor transition lines, vanishing-point estimation tilts the floor line for camera angle, and vertical brightness splits detect wall corners.
- **Deterministic Quantity Engine (server-side, auditable)**: `POST /api/estimator/calculate` applies a **2-coat multiplier** for paint (litres = effective area × coats ÷ coverage-per-litre) and a **+10% wastage buffer** for tiles and wallpapers (boxes/rolls = ceil(effective area × 1.10 ÷ unit coverage)). Every number shown to the customer is reproducible from the same formula.
- **Calibrated Tape Measure & Multi-Point Tracing**: A canvas tape-measure tool with real-world calibration presets (credit card, A4, US Letter, door width, custom), Shift axis-lock, 15° snapping, and multi-point polygon tracing (shoelace-formula area) — with one-click handoff into the estimator.
- **Transactional Checkout & Printable Invoice**: `POST /api/orders/checkout` persists `Order` + `OrderItem` rows in PostgreSQL inside a single `@Transactional` boundary; `GET /api/orders/{id}/invoice` powers a dedicated print-optimized receipt page with `TK-XXXXXXXX` order numbers.

---

## 4. ⚙️ Technical Approach & System Architecture

The application operates across a **Thymeleaf + Tailwind presentation layer**, a **Spring Boot 3 REST API (Java 21, virtual-thread-ready)**, an **AI integration layer with automatic provider fallback**, and a **PostgreSQL data tier** (with an optional in-memory H2 `demo` profile for zero-setup runs).

```mermaid
flowchart TD
    subgraph Client ["Browser Client (Thymeleaf + Tailwind + Vanilla JS)"]
        CatalogUI["Showroom Catalog (28 products)"]
        ARCanvas["WebRTC getUserMedia + 2D Canvas AR Engine (ar.js)"]
        TapeUI["Tape Measure & Calibration (tapePanel)"]
        CartUI["Cart / Checkout Modal / Invoice View"]
    end

    subgraph API ["Spring Boot 3.3.5 REST API (Java 21)"]
        ProductAPI["ProductController — GET /api/products, /api/products/{id}"]
        VisionAPI["VisionController — POST /api/vision/detect-surfaces"]
        EstimatorAPI["EstimatorController — POST /api/estimator/calculate"]
        OrderAPI["OrderController — POST /api/orders/checkout, GET /api/orders/{id}/invoice"]
    end

    subgraph AI ["AI Integration Layer — VisionAiService (RestClient + timeouts)"]
        NIM["NVIDIA NIM Vision (primary)"]
        Gemini["Google Gemini Vision (secondary)"]
        Fallback["Deterministic Fallback Layout (always-on)"]
    end

    subgraph Data ["Data Layer — Spring Data JPA / Hibernate"]
        PG[("PostgreSQL — products · orders · order_items")]
        H2[("H2 in-memory (demo profile)")]
    end

    CatalogUI --> ProductAPI
    ARCanvas --> VisionAPI
    TapeUI --> EstimatorAPI
    CartUI --> OrderAPI
    VisionAPI --> NIM
    NIM -->|error / no key| Gemini
    Gemini -->|error / no key| Fallback
    ProductAPI --> PG
    OrderAPI --> PG
    PG -.->|demo profile| H2
```

### 📐 High-Level Architectural Flow

1. **Browse & Select**: The customer browses the catalog (`GET /api/products` with `category`, `finish`, and `search` filters) and selects a finish — paints (solid colors), tiles and wallpapers (real seamless SVG designs).
2. **Live AR Preview**: The customer opens the camera via WebRTC `getUserMedia`; frames render into an HTML5 2D Canvas at low latency (fully client-side).
3. **AI Surface Detection**: A captured frame is POSTed to `/api/vision/detect-surfaces`. `VisionAiService` tries **NVIDIA NIM** → **Gemini Vision** → **deterministic fallback**, returning wall/floor/ceiling regions with confidence scores. The client then refines regions against the real frame's luminance profile.
4. **Compositing**: The selected finish is composited onto detected regions using `multiply` / `color` / `soft-light` blend modes with per-surface opacity sliders, so real lighting and shadows show through.
5. **Measure & Estimate**: Dimensions are captured via the calibrated tape measure or manual entry; `/api/estimator/calculate` returns effective area, unit quantities (2-coat paint / +10% wastage), and price.
6. **Checkout & Invoice**: The estimate is added to the cart; `/api/orders/checkout` persists the order transactionally in PostgreSQL and returns an order ID; `/api/orders/{id}/invoice` renders a printable receipt.

---

## 5. 📈 Quantifiable Impact & Measurable Benefits

- **Zero Hardware CapEx**: Replaces AR headsets, depth cameras, and showroom kiosks with a browser-only WebRTC + Canvas pipeline running on any existing smartphone or laptop.
- **Correct-First-Order Quantities**: The server-side estimator eliminates the two most common purchasing errors — missing the **2-coat multiplier** for paint and missing the **+10% wastage buffer** for tiles/wallpaper — every quote is reproducible from a documented formula.
- **Resilient AI by Design**: The three-tier vision chain (NIM → Gemini → deterministic fallback) guarantees the AR flow **never breaks**, even with zero API keys configured; the client-side luminance refinement recovers most of the accuracy loss in fallback mode.
- **Unified Funnel**: Browse → preview → measure → estimate → cart → checkout → invoice in a single session, with orders persisted transactionally (`Order` + `OrderItem` in one `@Transactional` boundary).
- **Verified Quality Gate**: 13 automated tests cover estimator math (coat multipliers, wastage rounding, price totals) and the vision provider fallback chain (`mvn test` — all green).

---

## 6. 🚀 Feasibility, Operational Viability & Scalability

- **Zero-Setup Demo Mode**: An optional `demo` Spring profile boots the entire platform on in-memory H2 — reviewers can run the full flow with a single command and no PostgreSQL installation.
- **Self-Healing Catalog Seeding**: `DataSeeder` runs in top-up mode on every startup — new products and texture assignments are backfilled into existing databases (including production PostgreSQL) without wiping data.
- **Stateless REST API**: All endpoints are stateless JSON; horizontal scaling is a matter of running additional instances behind a load balancer against shared PostgreSQL.
- **Provider-Agnostic AI Layer**: `TkLensProperties` externalizes both AI providers (base URLs, model names, API keys, timeouts) — swapping or adding vision providers requires configuration, not code changes.
- **Print-Optimized Commerce**: The invoice page is a dedicated Thymeleaf template with print CSS, ready for browser print or PDF export without extra tooling.

---

## 🧰 Tech Stack

| Layer | Technology |
|---|---|
| Language & Runtime | **Java 21** |
| Framework | **Spring Boot 3.3.5** (Web, Data JPA, Validation, Thymeleaf) |
| Build | Maven |
| Database | **PostgreSQL** (default) · H2 in-memory (`demo` profile) |
| Frontend | Thymeleaf + Tailwind CSS + Vanilla JS |
| AR Engine | WebRTC `getUserMedia` + HTML5 2D Canvas (`multiply` / `color` / `soft-light` blend modes) |
| AI Vision | NVIDIA NIM → Google Gemini Vision → deterministic fallback (Spring `RestClient`, timeouts) |
| Testing | JUnit 5 + Spring Boot Test (13 tests) |

---

## 🚀 Getting Started

### 1. Prerequisites

- **JDK 21+**
- **Maven 3.9+**
- **PostgreSQL 14+** running locally *(or skip with the `demo` profile)*

### 2. Create the database

```sql
CREATE DATABASE tklens;
```

### 3. Configure environment

```bash
copy .env.example .env    # Windows
# or: cp .env.example .env
```

| Variable | Purpose |
|---|---|
| `DB_URL` | JDBC URL (default `jdbc:postgresql://localhost:5432/tklens`) |
| `DB_USERNAME` / `DB_PASSWORD` | PostgreSQL credentials |
| `NVIDIA_API_KEY` | NVIDIA NIM Vision key (optional — falls back to Gemini, then deterministic layout) |
| `GEMINI_API_KEY` | Google Gemini Vision key (optional) |

### 4. Run

```bash
# With PostgreSQL (default profile)
mvn spring-boot:run

# Zero-setup demo (in-memory H2, no PostgreSQL needed)
mvn spring-boot:run -Dspring-boot.run.profiles=demo
```

Open **http://localhost:8080** — the catalog seeds itself automatically on first startup.

---

## 📡 API Reference

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/products` | Catalog with `category`, `finish`, `search` filters |
| `GET` | `/api/products/{id}` | Single product detail |
| `POST` | `/api/vision/detect-surfaces` | AI surface detection (NIM → Gemini → fallback) |
| `POST` | `/api/estimator/calculate` | Area, coat multiplier, wastage buffer, pricing |
| `POST` | `/api/orders/checkout` | Transactional order persistence |
| `GET` | `/api/orders/{id}/invoice` | Invoice JSON for the printable receipt |

### Estimator math

```
Paint:      effectiveArea = length × width
            litres        = ceil(effectiveArea × 2 coats ÷ coveragePerLitre)

Tile/Wall:  effectiveArea = length × width × 1.10   (+10% wastage)
            units         = ceil(effectiveArea ÷ coveragePerUnit)
```

---

## 🧪 Testing

```bash
mvn test
```

Covers: estimator coat/wastage math, price totals, vision provider fallback chain, and DTO validation — **13 tests, all passing**.

---

## 📂 Project Structure

```
src/main/java/com/tklens/
├── TkLensApplication.java
├── config/          AppConfig · TkLensProperties · DataSeeder
├── controller/      Product · Vision · Estimator · Order · Ui
├── domain/          Product · Order · OrderItem + enums
├── dto/             Request/response records
├── repository/      Spring Data JPA repositories
├── service/         Product · VisionAi · Estimator · Order services
└── web/             ApiExceptionHandler (@RestControllerAdvice)
```

---

## Author & Engineering Credentials

<table border="0" itemscope itemtype="https://schema.org/Person">
  <tr>
    <td width="130" align="center" valign="middle">
      <img src="https://github.com/Tharun4743.png" width="105" style="border-radius: 6px;" alt="Tharunkumar K — Full Stack Developer & AI Systems Engineer at V.S.B. Engineering College" title="Tharunkumar K — V.S.B. Engineering College (VSBEC)" itemprop="image" />
    </td>
    <td>
      <h3 itemprop="name">Tharunkumar K</h3>
      <p>
        <b itemprop="jobTitle">Full-Stack Systems Engineer &amp; AI/ML Developer</b> | <b>V.S.B. Engineering College (VSBEC)</b><br/>
        🎓 <b>B.Tech in Information Technology</b> — <b>V.S.B. Engineering College, Karur</b> (Batch 2024–2028)<br/>
        💼 <b>Full-Stack Engineering Intern</b> — <b>Neura Global</b> (Certificate ID: <code>NG/SIP/2026/015</code>) · <b>Software Intern</b> — <b>Infosys Springboard</b><br/>
        🏆 <b>1st Place Winner</b> — <b>Code Thugs 2K26</b> | 🥉 <b>3rd Prize</b> — <b>Neural Minds AI/ML Hackathon</b><br/>
        🇮🇳 <b>National Finalist</b> — <b>Odoo × NMIT 2026 &amp; India Innovates 2026</b> | 🚀 <b>SIH 2025 &amp; 2026 Top 50 Nominee</b>
      </p>
      <p>
        🚀 <b>Flagship Engineering Systems:</b><br/>
        • ⚡ <b>GOAT Code Editor (GOAT-CE)</b> — Real-Time Collaborative Web IDE, WebRTC Voice Mesh &amp; AI &nbsp;<a href="https://github.com/Tharun4743/GOAT-CE"><img src="https://img.shields.io/badge/Code-181717?style=flat-square&logo=github&logoColor=white" alt="Code" /></a>&nbsp;<a href="https://goatcode-editor.onrender.com"><img src="https://img.shields.io/badge/Live_Demo-10B981?style=flat-square&logo=vercel&logoColor=white" alt="Live Demo" /></a><br/>
        • 🏛️ <b>VSBEC IT Vault (TaskManager)</b> — Institutional Task Governance, Coding Sandbox &amp; LeetCode/GitHub Sync &nbsp;<a href="https://github.com/Tharun4743/taskmanager"><img src="https://img.shields.io/badge/Code-181717?style=flat-square&logo=github&logoColor=white" alt="Code" /></a>&nbsp;<a href="https://taskmanagervsbec.vercel.app/"><img src="https://img.shields.io/badge/Live_Demo-10B981?style=flat-square&logo=vercel&logoColor=white" alt="Live Demo" /></a><br/>
        • 🔍 <b>FINDORA AI</b> — 6-Signal Campus Lost &amp; Found Intelligence Network &amp; Telegram Bot &nbsp;<a href="https://github.com/Tharun4743/findora-ai"><img src="https://img.shields.io/badge/Code-181717?style=flat-square&logo=github&logoColor=white" alt="Code" /></a>&nbsp;<a href="https://findoravsbec.vercel.app"><img src="https://img.shields.io/badge/Live_Demo-10B981?style=flat-square&logo=vercel&logoColor=white" alt="Live Demo" /></a><br/>
        • 🧠 <b>TK-Vault (AURA)</b> — Sovereign Document Intelligence &amp; Air-Gapped Local RAG Engine &nbsp;<a href="https://github.com/Tharun4743/TK-Vault"><img src="https://img.shields.io/badge/Code-181717?style=flat-square&logo=github&logoColor=white" alt="Code" /></a><br/>
        • 🛡️ <b>SecureMailScope</b> — AI-Assisted Cryptographic Email Security Posture Engine &amp; MV3 Extension &nbsp;<a href="https://github.com/Tharun4743/SecureMailScope"><img src="https://img.shields.io/badge/Code-181717?style=flat-square&logo=github&logoColor=white" alt="Code" /></a>
      </p>
      <p>
        <a href="https://tharunkumark4743.netlify.app/"><img src="https://img.shields.io/badge/Portfolio-0284c7?style=flat-square&logo=googlechrome&logoColor=white" alt="Portfolio" /></a>&nbsp;
        <a href="https://github.com/Tharun4743"><img src="https://img.shields.io/badge/GitHub-181717?style=flat-square&logo=github&logoColor=white" alt="GitHub" /></a>&nbsp;
        <a href="https://www.linkedin.com/in/tharunkumark4743"><img src="https://img.shields.io/badge/LinkedIn-0A66C2?style=flat-square&logo=linkedin&logoColor=white" alt="LinkedIn" /></a>&nbsp;
        <a href="https://leetcode.com/u/Tharunkumar__K/"><img src="https://img.shields.io/badge/LeetCode-FFA116?style=flat-square&logo=leetcode&logoColor=white" alt="LeetCode" /></a>&nbsp;
        <a href="mailto:tharunkumark42007@gmail.com"><img src="https://img.shields.io/badge/Email-EA4335?style=flat-square&logo=gmail&logoColor=white" alt="Email" /></a>
      </p>
    </td>
  </tr>
</table>

---

<p align="center"><i>Built with ❤️ by Tharunkumar K · TK Lens</i></p>