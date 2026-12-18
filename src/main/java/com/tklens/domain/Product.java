package com.tklens.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProductCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Finish finish;

    @Column(nullable = false)
    private String colorName;

    /** Hex color used by the AR canvas compositing engine. */
    @Column(nullable = false, length = 9)
    private String hexColor;

    /** Optional swatch / texture image URL. */
    private String textureUrl;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal pricePerUnit;

    /** Selling unit, e.g. "litre", "box", "roll". */
    @Column(nullable = false, length = 30)
    private String unit;

    /** How many square feet one selling unit covers (per coat). */
    @Column(nullable = false)
    private double coveragePerUnitSqFt;

    @Column(length = 500)
    private String description;

    public Product() {
    }

    public Product(String name, ProductCategory category, Finish finish, String colorName,
                   String hexColor, String textureUrl, BigDecimal pricePerUnit, String unit,
                   double coveragePerUnitSqFt, String description) {
        this.name = name;
        this.category = category;
        this.finish = finish;
        this.colorName = colorName;
        this.hexColor = hexColor;
        this.textureUrl = textureUrl;
        this.pricePerUnit = pricePerUnit;
        this.unit = unit;
        this.coveragePerUnitSqFt = coveragePerUnitSqFt;
        this.description = description;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ProductCategory getCategory() {
        return category;
    }

    public void setCategory(ProductCategory category) {
        this.category = category;
    }

    public Finish getFinish() {
        return finish;
    }

    public void setFinish(Finish finish) {
        this.finish = finish;
    }

    public String getColorName() {
        return colorName;
    }

    public void setColorName(String colorName) {
        this.colorName = colorName;
    }

    public String getHexColor() {
        return hexColor;
    }

    public void setHexColor(String hexColor) {
        this.hexColor = hexColor;
    }

    public String getTextureUrl() {
        return textureUrl;
    }

    public void setTextureUrl(String textureUrl) {
        this.textureUrl = textureUrl;
    }

    public BigDecimal getPricePerUnit() {
        return pricePerUnit;
    }

    public void setPricePerUnit(BigDecimal pricePerUnit) {
        this.pricePerUnit = pricePerUnit;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public double getCoveragePerUnitSqFt() {
        return coveragePerUnitSqFt;
    }

    public void setCoveragePerUnitSqFt(double coveragePerUnitSqFt) {
        this.coveragePerUnitSqFt = coveragePerUnitSqFt;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}