package com.tklens.domain;

/**
 * Surface finish of a product. The AR engine maps each finish to a canvas
 * blend mode so real room lighting and shadows stay visible through the
 * virtual finish overlay.
 */
public enum Finish {
    MATTE,
    SATIN,
    GLOSSY,
    TEXTURED,
    POLISHED
}