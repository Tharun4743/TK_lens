# 🎨 TK Lens — Virtual Showroom Platform

**See it on your wall before you buy it.**

TK Lens is a full-stack virtual showroom where customers preview paints, tiles, and
wallpapers on their **live walls and floors using AR**, get AI-detected room surfaces,
compute **exact material quantities** (coat multipliers + wastage buffers), and order
directly from the showroom with a printable invoice.

---

## ✨ Features

| Feature | How it works |
|---|---|
| 🛍️ **Official Showroom Catalog** | Browse & filter paints, tiles, wallpapers by category, finish, and free-text search (`GET /api/products`) |
| 📱 **Live AR Camera Preview** | WebRTC `getUserMedia` (front/rear lens) rendered into an HTML5 2D Canvas |
| 🧠 **AI Surface Detection** | `POST /api/vision/detect-surfaces` — **NVIDIA NIM** → **Google Gemini Vision** → deterministic fallback, refined client-side by luminance-gradient analysis of the real frame; per-surface visibility chips + auto-detect mode |
| 🖌️ **Realistic AR Compositing** | Detected regions are overlaid with canvas blend modes (`multiply`, `color`, `soft-light`) so real shadows and lighting stay visible; glossy finishes get a specular sheen, textured finishes get procedural grain |
| 🧱 **Real Tile & Wallpaper Designs** | All 8 tiles and 8 wallpapers ship with handcrafted seamless SVG designs (marble veining, herringbone parquet, terrazzo chips, art-deco fans, botanical prints…) composited as **repeating patterns** in the AR canvas, catalog swatches, and cart |
| 📏 **Tape Measure Tool** | Multi-segment drag-to-measure with calibration presets (credit card, A4, door width, custom), Shift axis-lock, persistent measurement list, and one-click "use in estimator" |
| 📐 **Material Estimator** | `POST /api/estimator/calculate` — **2-coat multiplier** for paint, **+10% wastage buffer** for tiles/wallpaper |
| 🛒 **Cart, Checkout & Invoice** | `POST /api/orders/checkout` persists orders in PostgreSQL; `GET /api/orders/{id}/invoice` powers a printable receipt |

---

## 🏗️ Architecture

```
┌─────────────────────────────────────────────────────────────┐
│  Presentation Layer (Thymeleaf + Tailwind + Vanilla JS)     │
│  Showroom UI · WebRTC camera · 2D Canvas AR engine ·        │
│  Estimator panel · Cart/Checkout · Invoice (printable)      │
└──────────────────────────┬──────────────────────────────────┘
                           │ REST / JSON
┌──────────────────────────▼──────────────────────────────────┐
│  Spring Boot 3.x API Layer (Java 21)                        │
│  ProductController · VisionController ·                     │
│  EstimatorController · OrderController                      │
├─────────────────────────────────────────────────────────────┤
│  AI Integration Layer — VisionAiService (RestClient)        │
│  NVIDIA NIM  →  Gemini Vision  →  Deterministic Fallback    │
├─────────────────────────────────────────────────────────────┤
│  Data Layer — Spring Data JPA / Hibernate                    │
│  PostgreSQL: products · orders · order_items                 │
└─────────────────────────────────────────────────────────────┘
```

---

## 🧰 Tech Stack

- **Java 21**, **Spring Boot 3.3.x**, Maven
- Spring Web, Spring Data JPA, Bean Validation, Thymeleaf
- **PostgreSQL** (`org.postgresql:postgresql`)
- Spring `RestClient` with connect/read timeouts for AI providers
- Tailwind CSS (CDN), Vanilla JS, WebRTC, HTML5 Canvas

---

## 🚀 Getting Started

### 1. Prerequisites

- **JDK 21+**
- **Maven 3.9+**
- **PostgreSQL 14+** running locally

### 2. Create the database

```sql
CREATE DATABASE tklens;
```

Or via psql:

```bash
psql -U postgres -c "CREATE DATABASE tklens;"
```

### 3. Configure environment variables

Copy `.env.example` to `.env` and fill in your keys. Spring Boot reads these from the
environment (the `.env` file is documentation of the required variables):

| Variable | Required | Description |
|---|---|---|
| `DB_URL` | no (default `jdbc:postgresql://localhost:5432/tklens`) | JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | no (default `postgres`/`postgres`) | DB credentials |
| `NVIDIA_API_KEY` | optional | NVIDIA NIM API key (primary vision provider) |
| `NVIDIA_VISION_MODEL` | no | Default `meta/llama-3.2-11b-vision-instruct` |
| `GEMINI_API_KEY` | optional | Google Gemini API key (secondary vision provider) |
| `GEMINI_MODEL` | no | Default `gemini-1.5-flash` |
| `PORT` | no | Server port (default `8080`) |

**PowerShell:**

```powershell
$env:DB_URL      = "jdbc:postgresql://localhost:5432/tklens"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "yourpassword"
$env:NVIDIA_API_KEY = "nvapi-..."   # optional
$env:GEMINI_API_KEY = "AIza..."     # optional
```

**Linux / macOS:**

```bash
export DB_URL="jdbc:postgresql://localhost:5432/tklens"
export DB_USERNAME=postgres
export DB_PASSWORD=yourpassword
export NVIDIA_API_KEY=nvapi-...   # optional
export GEMINI_API_KEY=AIza...     # optional
```

> 💡 **No AI keys?** The platform still works end-to-end — surface detection
> gracefully degrades to the deterministic fallback layout (ceiling / wall / floor
> bands), so the full AR + estimate + checkout flow remains usable.

### 4. Run

```bash
mvn spring-boot:run
```

Open **http://localhost:8080** — the catalog is auto-seeded with 28 sample paints,
tiles, and wallpapers. The seeder is a **top-up**: new catalog additions appear
automatically on later startups, even in existing databases.

> 💡 **No PostgreSQL installed?** Run the in-memory **demo profile** (H2, zero setup):
>
> ```bash
> mvn spring-boot:run -Dspring-boot.run.profiles=demo
> ```
>
> Everything works identically (catalog, AR, estimator, checkout, invoices) — data is
> just in-memory and resets on restart. H2 console: `http://localhost:8080/h2-console`.

---

## 🔌 API Reference

### Products

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/products?category=PAINT&finish=MATTE&q=teal` | Catalog with filters |
| `GET` | `/api/products/{id}` | Product detail |

### Vision (AI surface detection)

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/vision/detect-surfaces` | Body: `{ "image": "<base64 or data-URI>", "frameWidth": 1280, "frameHeight": 720 }` → `{ "provider": "NVIDIA_NIM" \| "GEMINI_VISION" \| "DETERMINISTIC_FALLBACK", "surfaces": [{ "type": "WALL", "x": 0, "y": 18, "width": 100, "height": 57, "confidence": 0.9 }] }` (coordinates are frame percentages) |

### Estimator

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/estimator/calculate` | Body: `{ "productId": 1, "surfaceType": "WALL", "lengthFt": 12, "heightFt": 10 }` (use `widthFt` for FLOOR/CEILING) → area, coats/wastage applied, required quantity, estimated cost |

**Calculation rules**

- **Paint:** `litres = ceil(area × 2 coats / coveragePerUnit)`
- **Tiles / Wallpaper:** `units = ceil(area × 1.10 / coveragePerUnit)` (+10% wastage)

### Orders

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/orders/checkout` | Body: `{ "customerName", "email", "phone", "address", "items": [{ "productId", "quantity" }] }` → persisted order (201) |
| `GET` | `/api/orders/{id}/invoice` | Invoice / receipt JSON |

---

## 🧪 Testing

```bash
mvn test
```

Includes unit tests for:

- `EstimatorServiceTest` — 2-coat paint math, +10% wastage buffer, round-up behavior, dimension validation
- `VisionAiServiceTest` — provider preference (NIM → Gemini → deterministic fallback), chatty-JSON parsing, confidence clamping, data-URI handling

---

## 📁 Project Structure

```
src/main/java/com/tklens/
├── TkLensApplication.java
├── config/          # TkLensProperties, RestClient config, catalog seeder
├── controller/      # Product / Vision / Estimator / Order / UI controllers
├── domain/          # Product, Order, OrderItem + enums
├── dto/             # Request/response records + global exception handler
├── repository/      # Spring Data JPA repositories
└── service/         # ProductService, EstimatorService, VisionAiService, OrderService

src/main/resources/
├── application.properties
├── templates/       # index.html (showroom), invoice.html
└── static/
    ├── css/app.css
    ├── textures/    # 16 seamless SVG tile & wallpaper designs
    └── js/          # app.js (catalog/cart), ar.js (AR engine), estimator.js, invoice.js
```

## 🖌️ AR Blend-Mode Mapping

| Finish | Canvas blend mode | Extra effect |
|---|---|---|
| MATTE | `multiply` | — |
| SATIN | `soft-light` | — |
| GLOSSY | `soft-light` | specular sheen gradient (`screen`) |
| TEXTURED | `color` | procedural grain (`overlay`) |
| POLISHED | `color` | specular sheen gradient (`screen`) |

Because the finish is blended (not painted opaquely) over the live camera frame,
**real room lighting, shadows, and textures remain visible** through the virtual finish.