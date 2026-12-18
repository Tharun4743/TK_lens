package com.tklens.config;

import com.tklens.domain.Finish;
import com.tklens.domain.Product;
import com.tklens.domain.ProductCategory;
import com.tklens.repository.ProductRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Seeds the TK Lens Official Showroom catalog.
 *
 * <p>Runs as a <b>top-up</b> seeder: on first startup it inserts the full
 * catalog; on later startups it only inserts products whose names are missing,
 * so new catalog additions appear automatically in existing databases.</p>
 */
@Configuration
public class DataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Bean
    CommandLineRunner seedProducts(ProductRepository products) {
        return args -> {
            Set<String> existing = products.findAll().stream()
                    .map(Product::getName)
                    .collect(Collectors.toSet());

            List<Product> catalog = catalog();

            List<Product> missing = catalog.stream()
                    .filter(p -> !existing.contains(p.getName()))
                    .toList();

            // Backfill textureUrl on products that predate the texture catalog
            // (e.g. databases seeded before real tile/wallpaper designs shipped).
            List<Product> backfill = products.findAll().stream()
                    .filter(p -> p.getTextureUrl() == null || p.getTextureUrl().isBlank())
                    .map(p -> catalog.stream()
                            .filter(c -> c.getName().equals(p.getName()))
                            .findFirst()
                            .filter(c -> c.getTextureUrl() != null)
                            .map(c -> { p.setTextureUrl(c.getTextureUrl()); return p; })
                            .orElse(null))
                    .filter(java.util.Objects::nonNull)
                    .toList();

            if (missing.isEmpty() && backfill.isEmpty()) {
                log.info("Catalog already up to date ({} products).", products.count());
                return;
            }
            if (!missing.isEmpty()) products.saveAll(missing);
            if (!backfill.isEmpty()) products.saveAll(backfill);
            log.info("Seeded {} new product(s), backfilled textures on {} product(s). Catalog now has {} products.",
                    missing.size(), backfill.size(), products.count());
        };
    }

    private List<Product> catalog() {
        List<Product> list = new ArrayList<>();

        // ---------------- Paints ----------------
        list.add(new Product("Serene Teal Matt Emulsion", ProductCategory.PAINT, Finish.MATTE,
                "Serene Teal", "#2E6E65", null, new BigDecimal("340.00"), "litre", 110,
                "Premium low-VOC matt emulsion with a velvety, light-absorbing finish."));
        list.add(new Product("Azure Mist Interior Paint", ProductCategory.PAINT, Finish.SATIN,
                "Azure Mist", "#7FA8C9", null, new BigDecimal("380.00"), "litre", 130,
                "Soft-sheen satin paint, washable and ideal for living rooms."));
        list.add(new Product("Ivory Silk Emulsion", ProductCategory.PAINT, Finish.MATTE,
                "Ivory Silk", "#F2EAD8", null, new BigDecimal("360.00"), "litre", 120,
                "Warm ivory matt emulsion that brightens compact spaces."));
        list.add(new Product("Onyx Gloss Enamel", ProductCategory.PAINT, Finish.GLOSSY,
                "Onyx Black", "#2B2B2E", null, new BigDecimal("420.00"), "litre", 150,
                "High-gloss enamel for doors, panels and accent walls."));
        list.add(new Product("Terracotta Clay Paint", ProductCategory.PAINT, Finish.TEXTURED,
                "Terracotta", "#B4552D", null, new BigDecimal("450.00"), "litre", 95,
                "Mineral-textured clay paint with an earthy, handcrafted look."));
        list.add(new Product("Rose Blush Matte Emulsion", ProductCategory.PAINT, Finish.MATTE,
                "Rose Blush", "#E3AFA6", null, new BigDecimal("355.00"), "litre", 115,
                "Soft dusty-pink matt emulsion for bedrooms and nurseries."));
        list.add(new Product("Sage Garden Matt Paint", ProductCategory.PAINT, Finish.MATTE,
                "Sage Garden", "#9CAF88", null, new BigDecimal("365.00"), "litre", 112,
                "Calming sage-green matt paint inspired by herb gardens."));
        list.add(new Product("Midnight Navy Gloss", ProductCategory.PAINT, Finish.GLOSSY,
                "Midnight Navy", "#1F2A44", null, new BigDecimal("430.00"), "litre", 145,
                "Deep navy high-gloss enamel for study walls and panelling."));
        list.add(new Product("Mustard Pulse Satin", ProductCategory.PAINT, Finish.SATIN,
                "Mustard Pulse", "#D9A62E", null, new BigDecimal("390.00"), "litre", 125,
                "Warm mustard satin paint that pops in low-light rooms."));
        list.add(new Product("Lavender Haze Emulsion", ProductCategory.PAINT, Finish.MATTE,
                "Lavender Haze", "#B9A7D0", null, new BigDecimal("360.00"), "litre", 118,
                "Powdery lavender matt emulsion for creative and calm spaces."));
        list.add(new Product("Concrete Lux Microcement", ProductCategory.PAINT, Finish.TEXTURED,
                "Concrete Lux", "#8F8D89", null, new BigDecimal("520.00"), "litre", 80,
                "Industrial microcement with a smooth concrete texture, for feature walls."));
        list.add(new Product("Coral Reef Satin Paint", ProductCategory.PAINT, Finish.SATIN,
                "Coral Reef", "#E8836B", null, new BigDecimal("395.00"), "litre", 122,
                "Vibrant coral satin paint for playful accent walls."));

        // ---------------- Tiles ----------------
        list.add(new Product("Carrara White Ceramic Tile", ProductCategory.TILE, Finish.POLISHED,
                "Carrara White", "#EDEDEA", "/textures/carrara-white.svg", new BigDecimal("1450.00"), "box", 10,
                "Marble-look polished ceramic tile. Box covers 10 sq. ft."));
        list.add(new Product("Terracotta Rustic Tile", ProductCategory.TILE, Finish.TEXTURED,
                "Rustic Clay", "#B4552D", "/textures/terracotta-rustic.svg", new BigDecimal("1250.00"), "box", 10,
                "Anti-skid rustic tile for balconies and kitchens. Box covers 10 sq. ft."));
        list.add(new Product("Slate Grey Porcelain Tile", ProductCategory.TILE, Finish.POLISHED,
                "Slate Grey", "#6E7377", "/textures/slate-grey.svg", new BigDecimal("1890.00"), "box", 12,
                "Full-body porcelain with a honed-slate surface. Box covers 12 sq. ft."));
        list.add(new Product("Botanical Green Mosaic Tile", ProductCategory.TILE, Finish.GLOSSY,
                "Botanical Green", "#3F6B4F", "/textures/botanical-green-mosaic.svg", new BigDecimal("2100.00"), "box", 8,
                "Glossy mosaic sheet for kitchen splashes. Box covers 8 sq. ft."));
        list.add(new Product("Oakwood Parquet Tile", ProductCategory.TILE, Finish.TEXTURED,
                "Oakwood", "#A9805B", "/textures/oakwood-parquet.svg", new BigDecimal("1980.00"), "box", 11,
                "Wood-look textured parquet tile for warm living spaces. Box covers 11 sq. ft."));
        list.add(new Product("Monochrome Checker Tile", ProductCategory.TILE, Finish.GLOSSY,
                "Checker Noir", "#D8D5CF", "/textures/monochrome-checker.svg", new BigDecimal("1650.00"), "box", 9,
                "Retro black-and-white checker ceramic for kitchens and cafes. Box covers 9 sq. ft."));
        list.add(new Product("Calacatta Gold Marble Tile", ProductCategory.TILE, Finish.POLISHED,
                "Calacatta Gold", "#E9E2D4", "/textures/calacatta-gold.svg", new BigDecimal("3200.00"), "box", 8,
                "Luxury polished marble-look tile with gold veining. Box covers 8 sq. ft."));
        list.add(new Product("Terrazzo Confetti Tile", ProductCategory.TILE, Finish.POLISHED,
                "Terrazzo", "#DDD6CB", "/textures/terrazzo-confetti.svg", new BigDecimal("1750.00"), "box", 10,
                "Classic terrazzo chip tile for floors and entryways. Box covers 10 sq. ft."));

        // ---------------- Wallpapers ----------------
        list.add(new Product("Botanical Leaf Wallpaper", ProductCategory.WALLPAPER, Finish.TEXTURED,
                "Forest Leaf", "#4C6B4F", "/textures/botanical-leaf.svg", new BigDecimal("2200.00"), "roll", 56,
                "Non-woven textured wallpaper with a botanical print. Roll covers 56 sq. ft."));
        list.add(new Product("Geometric Charcoal Wallpaper", ProductCategory.WALLPAPER, Finish.MATTE,
                "Charcoal Geo", "#3A3D44", "/textures/geometric-charcoal.svg", new BigDecimal("1950.00"), "roll", 56,
                "Matte geometric wallpaper for feature walls. Roll covers 56 sq. ft."));
        list.add(new Product("Beige Linen Wallpaper", ProductCategory.WALLPAPER, Finish.TEXTURED,
                "Beige Linen", "#D8CBB3", "/textures/beige-linen.svg", new BigDecimal("1700.00"), "roll", 56,
                "Woven-look linen texture wallpaper. Roll covers 56 sq. ft."));
        list.add(new Product("Sunset Gradient Wallpaper", ProductCategory.WALLPAPER, Finish.SATIN,
                "Sunset Dusk", "#E8956D", "/textures/sunset-gradient.svg", new BigDecimal("2400.00"), "roll", 56,
                "Satin-finish gradient mural wallpaper. Roll covers 56 sq. ft."));
        list.add(new Product("Art Deco Gold Wallpaper", ProductCategory.WALLPAPER, Finish.SATIN,
                "Deco Gold", "#C9A24B", "/textures/art-deco-gold.svg", new BigDecimal("2600.00"), "roll", 52,
                "Glamorous art-deco fan pattern with satin gold accents. Roll covers 52 sq. ft."));
        list.add(new Product("World Atlas Wallpaper", ProductCategory.WALLPAPER, Finish.MATTE,
                "Atlas Blue", "#7E96A8", "/textures/world-atlas.svg", new BigDecimal("2100.00"), "roll", 56,
                "Vintage world-map matte wallpaper for study rooms. Roll covers 56 sq. ft."));
        list.add(new Product("Kids Space Adventure Wallpaper", ProductCategory.WALLPAPER, Finish.MATTE,
                "Sky Explorers", "#6FB7C9", "/textures/kids-space.svg", new BigDecimal("1850.00"), "roll", 54,
                "Playful rockets-and-clouds matte wallpaper for kids' rooms. Roll covers 54 sq. ft."));
        list.add(new Product("Urban Concrete Wallpaper", ProductCategory.WALLPAPER, Finish.TEXTURED,
                "Urban Grey", "#9A9A98", "/textures/urban-concrete.svg", new BigDecimal("1600.00"), "roll", 56,
                "Loft-style concrete texture wallpaper. Roll covers 56 sq. ft."));

        return list;
    }
}