package com.carlauncher.home.core;

/** Studio car definition for Meeru's 31-vehicle library. */
public class Vehicle {
    public enum Body { SEDAN, HATCHBACK, SUV, PICKUP, VAN, LIFTBACK, CROSSOVER, COUPE }

    public final String id;
    public final String name;
    public final String years;
    public final String tagline;
    public final Body body;
    public final int defaultColor;
    public final float lengthScale;  // 0.9..1.1
    public final float heightScale;  // 0.9..1.18
    public final float groundClearance; // logical px 10..28
    public final boolean spoiler;
    public final boolean roofRails;
    public final boolean rearSpare;
    public final boolean sporty;

    public Vehicle(String id, String name, String years, String tagline, Body body, int defaultColor,
                   float lengthScale, float heightScale, float groundClearance,
                   boolean spoiler, boolean roofRails, boolean rearSpare, boolean sporty) {
        this.id = id;
        this.name = name;
        this.years = years;
        this.tagline = tagline;
        this.body = body;
        this.defaultColor = defaultColor;
        this.lengthScale = lengthScale;
        this.heightScale = heightScale;
        this.groundClearance = groundClearance;
        this.spoiler = spoiler;
        this.roofRails = roofRails;
        this.rearSpare = rearSpare;
        this.sporty = sporty;
    }
}
