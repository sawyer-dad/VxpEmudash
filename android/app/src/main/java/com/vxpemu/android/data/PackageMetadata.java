package com.vxpemu.android.data;

/** Immutable metadata returned by the read-only Rust package inspector. */
public final class PackageMetadata {
    public final String name;
    public final String kind;
    public final int width;
    public final int height;
    public final byte[] iconPng;
    public final String error;

    public PackageMetadata(
            String name,
            String kind,
            int width,
            int height,
            byte[] iconPng,
            String error) {
        this.name = name;
        this.kind = kind;
        this.width = width;
        this.height = height;
        this.iconPng = iconPng;
        this.error = error;
    }
}
